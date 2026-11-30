package com.example.ai.magin

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One OpenAI-compatible chat message. */
data class MaginMsg(val role: String, val content: String)

/** A keyless OpenAI-compatible endpoint. */
data class OnlineProvider(
    val id: String,
    val label: String,
    val url: String,
    val models: List<String>,
    val headers: Map<String, String> = emptyMap(),
    /** Sent only if the endpoint answers 401 without auth (some gateways want any non-empty key). */
    val retryAuthHeader: String? = null
)

/**
 * Keyless cloud cores, tried in order: g4f.space (Groq · Llama 3.3 70B) → Kilo Gateway
 * (kilo-auto/free) → LLM7 (gpt-4o-mini). Each is a plain POST of `{model, messages, temperature}`
 * with no API key. A provider that fails is benched for a short cooldown so the next request
 * goes straight to one that works.
 */
object MaginOnlineCore {
    private const val TAG = "MaginOnlineCore"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AbsolutionMaginX/1.0"
    private val JSON = "application/json; charset=utf-8".toMediaType()

    val providers: List<OnlineProvider> = listOf(
        OnlineProvider(
            id = "g4f",
            label = "G4F · Llama 3.3 70B",
            url = "https://g4f.space/api/groq/chat/completions",
            models = listOf("llama-3.3-70b-versatile")
        ),
        OnlineProvider(
            id = "kilo",
            label = "Kilo · Auto Free",
            // Kilo Gateway answers its free models without an Authorization header.
            url = "https://api.kilo.ai/api/openrouter/chat/completions",
            models = listOf("kilo-auto/free"),
            headers = mapOf("HTTP-Referer" to "https://kilocode.ai", "X-Title" to "Kilo Code")
        ),
        OnlineProvider(
            id = "llm7",
            label = "LLM7 · GPT-4o mini",
            url = "https://api.llm7.io/v1/chat/completions",
            models = listOf("gpt-4o-mini", "gemini-3.1-flash-lite", "default"),
            retryAuthHeader = "Bearer unused"
        )
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(55, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val benchedUntil = ConcurrentHashMap<String, Long>()
    /** Remembers which model of a provider answered last (llm7 rotates its catalog). */
    private val workingModel = ConcurrentHashMap<String, String>()

    data class OnlineResult(val provider: OnlineProvider, val model: String, val text: String)

    /**
     * Tries every provider in order and returns the first good answer (null if all failed).
     * [timeoutMs] bounds each provider attempt.
     */
    suspend fun complete(
        messages: List<MaginMsg>,
        temperature: Double = 0.85,
        maxTokens: Int? = null,
        timeoutMs: Long = 30_000L,
        only: List<String>? = null
    ): OnlineResult? {
        val now = System.currentTimeMillis()
        val ordered = providers.filter { only == null || it.id in only }
        val ready = ordered.filter { (benchedUntil[it.id] ?: 0L) < now }.ifEmpty { ordered }
        for (provider in ready) {
            val result = runCatching { completeWith(provider, messages, temperature, maxTokens, timeoutMs) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            if (result != null) {
                benchedUntil.remove(provider.id)
                return result
            }
            benchedUntil[provider.id] = System.currentTimeMillis() + 45_000L
        }
        return null
    }

    suspend fun completeWith(
        provider: OnlineProvider,
        messages: List<MaginMsg>,
        temperature: Double,
        maxTokens: Int?,
        timeoutMs: Long
    ): OnlineResult? {
        val models = buildList {
            workingModel[provider.id]?.let { add(it) }
            addAll(provider.models)
        }.distinct()
        for (model in models.take(3)) {
            val text = withTimeoutOrNull(timeoutMs) { post(provider, model, messages, temperature, maxTokens) }
            if (!text.isNullOrBlank()) {
                workingModel[provider.id] = model
                return OnlineResult(provider, model, text)
            }
        }
        return null
    }

    private suspend fun post(
        provider: OnlineProvider,
        model: String,
        messages: List<MaginMsg>,
        temperature: Double,
        maxTokens: Int?
    ): String? = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                messages.forEach { m -> put(JSONObject().put("role", m.role).put("content", m.content)) }
            })
            put("temperature", temperature)
            maxTokens?.let { put("max_tokens", it) }
            put("stream", false)
        }.toString()

        suspend fun attempt(auth: String?): Pair<Int, String?> {
            val builder = Request.Builder()
                .url(provider.url)
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .post(payload.toRequestBody(JSON))
            provider.headers.forEach { (k, v) -> builder.header(k, v) }
            if (auth != null) builder.header("Authorization", auth)
            val response = client.newCall(builder.build()).await()
            response.use { r ->
                val body = r.body?.string()
                return r.code to body
            }
        }

        var (code, body) = attempt(null)
        if ((code == 401 || code == 403) && provider.retryAuthHeader != null) {
            val retry = attempt(provider.retryAuthHeader)
            code = retry.first
            body = retry.second
        }
        if (code !in 200..299 || body.isNullOrBlank()) {
            Log.d(TAG, "${provider.id}/$model → HTTP $code ${body?.take(160)}")
            return@withContext null
        }
        extractText(body)
    }

    /** OpenAI-style `choices[0].message.content`, minus any `<think>` reasoning block. */
    fun extractText(body: String): String? = runCatching {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) {
            // Some gateways reply SSE even when stream=false.
            if (trimmed.startsWith("data:")) return@runCatching parseSse(trimmed)
            return@runCatching null
        }
        val root = JSONObject(trimmed)
        val choice = root.optJSONArray("choices")?.optJSONObject(0) ?: return@runCatching null
        val content = choice.optJSONObject("message")?.optString("content")?.takeIf { it.isNotBlank() && it != "null" }
            ?: choice.optString("text").takeIf { it.isNotBlank() && it != "null" }
            ?: return@runCatching null
        cleanReasoning(content)
    }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun parseSse(raw: String): String? {
        val sb = StringBuilder()
        raw.lineSequence().forEach { line ->
            val data = line.trim().removePrefix("data:").trim()
            if (data.isEmpty() || data == "[DONE]") return@forEach
            val choice = runCatching { JSONObject(data).optJSONArray("choices")?.optJSONObject(0) }.getOrNull() ?: return@forEach
            val piece = choice.optJSONObject("delta")?.optString("content").orEmpty()
                .ifEmpty { choice.optJSONObject("message")?.optString("content").orEmpty() }
            if (piece != "null") sb.append(piece)
        }
        return cleanReasoning(sb.toString()).takeIf { it.isNotBlank() }
    }

    fun cleanReasoning(text: String): String =
        text.replace(Regex("(?s)<think>.*?</think>"), "").replace(Regex("(?s)^.*?</think>"), "").trim()

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                cont.resume(response)
            }
        })
        cont.invokeOnCancellation { runCatching { cancel() } }
    }
}
