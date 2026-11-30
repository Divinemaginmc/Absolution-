package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private const val NVIDIA_TAG = "NvidiaNimClient"
private const val DEFAULT_NVIDIA_BASE_URL = "https://integrate.api.nvidia.com/v1"
private const val MODEL_CACHE_TTL_MS = 10 * 60_000L
private const val FAILED_MODEL_COOLDOWN_MS = 2 * 60_000L
private const val MAX_MODEL_ATTEMPTS = 6
private const val VERIFIED_TTL_MS = 15 * 60_000L

data class NvidiaChatMessage(
    val role: String,
    val text: String,
    val imageBase64Jpeg: String? = null
)

data class NvidiaChatResult(
    val modelId: String,
    val content: String
)

/**
 * OpenAI-compatible NVIDIA NIM client (`https://integrate.api.nvidia.com/v1`).
 *
 * Dynamically discovers available models from `GET /models`, prioritizes strong
 * instruct/vision models, remembers the last working model, and transparently
 * switches to the next available model on errors without throwing to the UI.
 */
class NvidiaNimClient(
    private val baseUrl: String = DEFAULT_NVIDIA_BASE_URL,
    private val apiKeyProvider: () -> String = { AiKeyStore.effectiveNvidiaKey(BuildConfig.NVIDIA_API_KEY) }
) {
    @Volatile
    var activeModelId: String? = null
        private set

    @Volatile
    private var cachedModels: List<String> = emptyList()

    @Volatile
    private var cachedModelsFetchedAtMs: Long = 0L

    private val failedModels = ConcurrentHashMap<String, Long>()

    /** modelId → time it last passed the tiny probe ("always confirm a model works before using the key"). */
    private val verifiedModels = ConcurrentHashMap<String, Long>()

    private enum class Probe { OK, FAILED, UNAUTHORIZED }

    /**
     * Confirms [modelId] really answers before the real request is spent on it: a 1-token
     * "ping" completion. Results are remembered for [VERIFIED_TTL_MS].
     */
    private suspend fun ensureVerified(apiKey: String, modelId: String): Probe {
        val at = verifiedModels[modelId]
        if (at != null && System.currentTimeMillis() - at < VERIFIED_TTL_MS) return Probe.OK
        val outcome = singleHttpRequest(
            apiKey = apiKey,
            modelId = modelId,
            messages = listOf(NvidiaChatMessage(role = "user", text = "ping")),
            includeImages = false,
            temperature = 0.0,
            maxTokens = 4,
            stream = false,
            onPartialText = {}
        )
        return when {
            outcome.unauthorized -> Probe.UNAUTHORIZED
            outcome.content != null || outcome.errorSummary.startsWith("Empty") -> {
                verifiedModels[modelId] = System.currentTimeMillis()
                Probe.OK
            }
            else -> {
                verifiedModels.remove(modelId)
                Log.w(NVIDIA_TAG, "NVIDIA probe failed for '$modelId' (${outcome.errorSummary}); switching model")
                Probe.FAILED
            }
        }
    }

    /** Finds (and remembers) the first NVIDIA model that passes the probe. Null when none work. */
    suspend fun findWorkingModel(requiresVision: Boolean = false): String? = withContext(Dispatchers.IO) {
        if (!hasConfiguredKey()) return@withContext null
        val key = apiKeyProvider().trim()
        for (modelId in resolveCandidateModels(requiresVision).take(MAX_MODEL_ATTEMPTS)) {
            when (ensureVerified(key, modelId)) {
                Probe.OK -> { activeModelId = modelId; return@withContext modelId }
                Probe.UNAUTHORIZED -> return@withContext null
                Probe.FAILED -> markModelFailed(modelId)
            }
        }
        null
    }

    fun hasConfiguredKey(): Boolean {
        val key = apiKeyProvider().trim()
        return key.isNotBlank() &&
            !key.equals("NVIDIA_API_KEY_DEFAULT_VALUE", ignoreCase = true) &&
            !key.startsWith("YOUR_", ignoreCase = true)
    }

    suspend fun fetchAvailableModels(forceRefresh: Boolean = false): List<String> =
        withContext(Dispatchers.IO) {
            if (!hasConfiguredKey()) return@withContext emptyList()
            val now = System.currentTimeMillis()
            if (!forceRefresh && cachedModels.isNotEmpty() && (now - cachedModelsFetchedAtMs) < MODEL_CACHE_TTL_MS) {
                return@withContext cachedModels
            }

            val key = apiKeyProvider().trim()
            val discovered = runCatching {
                val url = URL("${baseUrl.trimEnd('/')}/models")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    setRequestProperty("Authorization", "Bearer $key")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "AbsoluteMaginAndroid/1.0")
                }
                try {
                    if (conn.responseCode !in 200..299) {
                        return@runCatching emptyList<String>()
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    buildList {
                        for (i in 0 until data.length()) {
                            val id = data.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                            if (id.isNotBlank()) add(id)
                        }
                    }.distinct()
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { emptyList() }

            if (discovered.isNotEmpty()) {
                cachedModels = discovered
                cachedModelsFetchedAtMs = now
            }
            cachedModels
        }

    suspend fun streamChatCompletion(
        messages: List<NvidiaChatMessage>,
        requiresVision: Boolean = false,
        temperature: Double = 0.6,
        maxTokens: Int = 1024,
        onPartialText: suspend (String) -> Unit
    ): NvidiaChatResult? = withContext(Dispatchers.IO) {
        if (!hasConfiguredKey()) return@withContext null

        val key = apiKeyProvider().trim()
        val candidates = resolveCandidateModels(requiresVision = requiresVision)
        var attempts = 0

        for (modelId in candidates) {
            currentCoroutineContext().ensureActive()
            if (attempts >= MAX_MODEL_ATTEMPTS) break
            attempts++

            when (ensureVerified(key, modelId)) {
                Probe.UNAUTHORIZED -> {
                    Log.w(NVIDIA_TAG, "NVIDIA API key rejected during probe")
                    return@withContext null
                }
                Probe.FAILED -> {
                    markModelFailed(modelId)
                    continue
                }
                Probe.OK -> Unit
            }

            val attempt = executeChatAttempt(
                apiKey = key,
                modelId = modelId,
                messages = messages,
                allowImagePayload = requiresVision,
                temperature = temperature,
                maxTokens = maxTokens,
                preferStreaming = true,
                onPartialText = onPartialText
            )

            when {
                attempt.unauthorized -> {
                    Log.w(NVIDIA_TAG, "NVIDIA API key rejected (HTTP 401/403)")
                    return@withContext null
                }
                attempt.content != null -> {
                    failedModels.remove(modelId)
                    activeModelId = modelId
                    return@withContext NvidiaChatResult(modelId = modelId, content = attempt.content)
                }
                else -> {
                    markModelFailed(modelId)
                    Log.w(NVIDIA_TAG, "NVIDIA model '$modelId' unavailable (${attempt.errorSummary}), switching...")
                }
            }
        }
        null
    }

    suspend fun completeJson(
        systemPrompt: String,
        userPrompt: String
    ): NvidiaChatResult? = withContext(Dispatchers.IO) {
        if (!hasConfiguredKey()) return@withContext null

        val key = apiKeyProvider().trim()
        val candidates = resolveCandidateModels(requiresVision = false)
        val messages = listOf(
            NvidiaChatMessage(role = "system", text = systemPrompt),
            NvidiaChatMessage(role = "user", text = userPrompt)
        )
        var attempts = 0

        for (modelId in candidates) {
            currentCoroutineContext().ensureActive()
            if (attempts >= MAX_MODEL_ATTEMPTS) break
            attempts++

            when (ensureVerified(key, modelId)) {
                Probe.UNAUTHORIZED -> return@withContext null
                Probe.FAILED -> {
                    markModelFailed(modelId)
                    continue
                }
                Probe.OK -> Unit
            }

            val attempt = executeChatAttempt(
                apiKey = key,
                modelId = modelId,
                messages = messages,
                allowImagePayload = false,
                temperature = 0.25,
                maxTokens = 512,
                preferStreaming = false,
                onPartialText = {}
            )

            when {
                attempt.unauthorized -> return@withContext null
                attempt.content != null -> {
                    failedModels.remove(modelId)
                    activeModelId = modelId
                    return@withContext NvidiaChatResult(modelId = modelId, content = attempt.content)
                }
                else -> markModelFailed(modelId)
            }
        }
        null
    }

    private suspend fun resolveCandidateModels(requiresVision: Boolean): List<String> {
        val now = System.currentTimeMillis()
        val liveAll = fetchAvailableModels()
        val liveChat = liveAll.filter { isChatCapableModel(it) }
        val pool = if (liveChat.isNotEmpty()) {
            liveChat
        } else if (requiresVision) {
            PREFERRED_VISION_MODELS + PREFERRED_CHAT_MODELS
        } else {
            PREFERRED_CHAT_MODELS
        }

        val ordered = linkedSetOf<String>()

        // 1. Sticky verified working model first (if suitable for vision requirement)
        val sticky = activeModelId
        if (!sticky.isNullOrBlank() &&
            (!requiresVision || isLikelyVisionModel(sticky)) &&
            (liveAll.isEmpty() || liveAll.contains(sticky))
        ) {
            ordered.add(sticky)
        }

        // 2. Prioritized vision or instruct models present in live catalog (or built-in priority list)
        val priority = if (requiresVision) PREFERRED_VISION_MODELS + PREFERRED_CHAT_MODELS else PREFERRED_CHAT_MODELS
        for (preferred in priority) {
            if (liveChat.isEmpty() || liveChat.contains(preferred)) {
                ordered.add(preferred)
            }
        }

        // 3. Any other vision models from live catalog when vision is requested
        if (requiresVision) {
            pool.filter { isLikelyVisionModel(it) }.forEach { ordered.add(it) }
        }

        // 4. Remaining available models from live catalog
        pool.forEach { ordered.add(it) }

        val nonFailed = ordered.filter { id ->
            val failedAt = failedModels[id]
            failedAt == null || (now - failedAt) > FAILED_MODEL_COOLDOWN_MS
        }

        return if (nonFailed.isNotEmpty()) {
            nonFailed
        } else {
            // Reset cooldown if all candidates were previously marked failed
            failedModels.clear()
            ordered.toList()
        }
    }

    private data class AttemptOutcome(
        val content: String? = null,
        val unauthorized: Boolean = false,
        val errorSummary: String = ""
    )

    private suspend fun executeChatAttempt(
        apiKey: String,
        modelId: String,
        messages: List<NvidiaChatMessage>,
        allowImagePayload: Boolean,
        temperature: Double,
        maxTokens: Int,
        preferStreaming: Boolean,
        onPartialText: suspend (String) -> Unit
    ): AttemptOutcome {
        val firstTry = singleHttpRequest(
            apiKey = apiKey,
            modelId = modelId,
            messages = messages,
            includeImages = allowImagePayload && isLikelyVisionModel(modelId),
            temperature = temperature,
            maxTokens = maxTokens,
            stream = preferStreaming,
            onPartialText = onPartialText
        )
        if (firstTry.content != null || firstTry.unauthorized) return firstTry

        // Some NIM models disallow `stream = true`; retry once non-streaming before switching model
        if (preferStreaming && firstTry.errorSummary.startsWith("HTTP 400")) {
            return singleHttpRequest(
                apiKey = apiKey,
                modelId = modelId,
                messages = messages,
                includeImages = allowImagePayload && isLikelyVisionModel(modelId),
                temperature = temperature,
                maxTokens = maxTokens,
                stream = false,
                onPartialText = onPartialText
            )
        }
        return firstTry
    }

    private suspend fun singleHttpRequest(
        apiKey: String,
        modelId: String,
        messages: List<NvidiaChatMessage>,
        includeImages: Boolean,
        temperature: Double,
        maxTokens: Int,
        stream: Boolean,
        onPartialText: suspend (String) -> Unit
    ): AttemptOutcome {
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject().apply {
                put("model", modelId)
                put("temperature", temperature)
                put("max_tokens", maxTokens)
                put("stream", stream)
                put("messages", JSONArray().apply {
                    messages.forEach { msg ->
                        put(JSONObject().apply {
                            put("role", msg.role)
                            if (includeImages && !msg.imageBase64Jpeg.isNullOrBlank()) {
                                put("content", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("type", "text")
                                        put("text", msg.text)
                                    })
                                    put(JSONObject().apply {
                                        put("type", "image_url")
                                        put("image_url", JSONObject().apply {
                                            put("url", "data:image/jpeg;base64,${msg.imageBase64Jpeg}")
                                        })
                                    })
                                })
                            } else {
                                put("content", msg.text)
                            }
                        })
                    }
                })
            }

            val url = URL("${baseUrl.trimEnd('/')}/chat/completions")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 25_000
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty(
                    "Accept",
                    if (stream) "text/event-stream, application/json" else "application/json"
                )
                setRequestProperty("User-Agent", "AbsoluteMaginAndroid/1.0")
            }

            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            if (code == 401 || code == 403) {
                return AttemptOutcome(unauthorized = true, errorSummary = "HTTP $code")
            }
            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }
                }.getOrNull().orEmpty().take(180)
                return AttemptOutcome(errorSummary = "HTTP $code $errBody".trim())
            }

            val contentType = conn.contentType.orEmpty().lowercase(Locale.US)
            if (stream && (contentType.contains("event-stream") || contentType.isBlank())) {
                val accumulated = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (trimmed.isEmpty() || !trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break

                        val json = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val choices = json.optJSONArray("choices") ?: continue
                        val first = choices.optJSONObject(0) ?: continue
                        val deltaText = first.optJSONObject("delta")?.optString("content").orEmpty()
                        val msgText = first.optJSONObject("message")?.optString("content").orEmpty()
                        val piece = deltaText.ifEmpty { msgText }
                        if (piece.isNotEmpty()) {
                            accumulated.append(piece)
                            onPartialText(accumulated.toString())
                        }
                    }
                }
                val final = accumulated.toString().trim()
                if (final.isNotBlank()) {
                    AttemptOutcome(content = final)
                } else {
                    AttemptOutcome(errorSummary = "Empty stream response")
                }
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val text = extractCompletionText(body)
                if (!text.isNullOrBlank()) {
                    onPartialText(text)
                    AttemptOutcome(content = text)
                } else {
                    AttemptOutcome(errorSummary = "Empty JSON completion")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AttemptOutcome(errorSummary = e.javaClass.simpleName + ": " + (e.message ?: "error"))
        } finally {
            conn?.disconnect()
        }
    }

    private fun markModelFailed(modelId: String) {
        failedModels[modelId] = System.currentTimeMillis()
        verifiedModels.remove(modelId)
        if (activeModelId == modelId) {
            activeModelId = null
        }
    }

    companion object {
        private val PREFERRED_CHAT_MODELS = listOf(
            "meta/llama-3.3-70b-instruct",
            "nvidia/llama-3.1-nemotron-70b-instruct",
            "meta/llama-3.1-70b-instruct",
            "meta/llama-3.1-8b-instruct",
            "qwen/qwen2.5-72b-instruct",
            "mistralai/mixtral-8x7b-instruct-v0.1",
            "google/gemma-2-27b-it",
            "google/gemma-2-9b-it",
            "microsoft/phi-3.5-mini-instruct"
        )

        private val PREFERRED_VISION_MODELS = listOf(
            "meta/llama-3.2-90b-vision-instruct",
            "meta/llama-3.2-11b-vision-instruct",
            "nvidia/neva-22b",
            "microsoft/phi-3.5-vision-instruct"
        )

        private val EXCLUDED_MODEL_KEYWORDS = listOf(
            "embed", "rerank", "reward", "guard", "shield", "whisper", "tts", "asr",
            "riva", "bge-", "e5-", "deplot", "kosmos", "usdcode", "genmol",
            "corrdiff", "fourcastnet", "alphafold", "esmfold", "diffdock", "nemoretriever",
            "parse", "ocr", "streampetr", "grounding-dino", "clip", "siglip"
        )

        fun isChatCapableModel(modelId: String): Boolean {
            val lower = modelId.lowercase(Locale.US)
            return EXCLUDED_MODEL_KEYWORDS.none { lower.contains(it) }
        }

        fun isLikelyVisionModel(modelId: String): Boolean {
            val lower = modelId.lowercase(Locale.US)
            return lower.contains("vision") ||
                lower.contains("vlm") ||
                lower.contains("neva") ||
                lower.contains("vila") ||
                lower.contains("paligemma")
        }

        fun extractCompletionText(rawJson: String): String? {
            return runCatching {
                val root = JSONObject(rawJson)
                val choices = root.optJSONArray("choices") ?: return null
                val first = choices.optJSONObject(0) ?: return null
                first.optJSONObject("message")?.optString("content")?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: first.optString("text").trim().takeIf { it.isNotBlank() }
            }.getOrNull()
        }

        fun encodeBitmapToBase64Jpeg(bitmap: Bitmap, quality: Int = 80): String? {
            return runCatching {
                ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
            }.getOrNull()
        }

        fun formatModelLabel(modelId: String): String {
            val short = modelId.substringAfterLast('/').ifBlank { modelId }
            return short
                .replace("-instruct", "", ignoreCase = true)
                .replace('-', ' ')
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                    }
                }
                .take(32)
        }
    }
}
