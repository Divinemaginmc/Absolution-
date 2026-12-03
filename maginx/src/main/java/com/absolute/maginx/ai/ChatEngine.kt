package com.absolute.maginx.ai

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** One OpenAI-compatible chat endpoint. [keyName] = BuildConfig / Settings key it needs (null = keyless). */
data class Gateway(
    val id: String,
    val label: String,
    val url: String,
    val keyName: String?,
    val models: List<String>,
    val deepModels: List<String> = emptyList(),
    val vision: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    /** Keyless gateways that still want *some* bearer. */
    val anonymousBearer: String? = null,
    /** OpenRouter-style `reasoning: {enabled:false}` for thinking models in fast mode. */
    val openRouterStyle: Boolean = false,
    val maxTokens: Int? = null
)

/** The free fallback chain, in the owner's order (3 Dec spec): Gemini → GrexLabs → … → Pollinations. */
object Gateways {
    val all: List<Gateway> = listOf(
        Gateway(
            id = "gemini", label = "Gemini",
            url = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            keyName = "GEMINI_API_KEY",
            // Free-tier models only (Pro / Gemini 4 Argon & Carbon need billing).
            models = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-4-hydrogen"),
            deepModels = listOf("gemini-4-hydrogen", "gemini-3.8-flash"),
            vision = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
        ),
        Gateway(
            id = "grexlabs", label = "GrexLabs",
            url = "https://api.grexlabs.in/v1/chat/completions",
            keyName = null, anonymousBearer = "anonymous",
            models = listOf("auto:free"),
            deepModels = listOf("nvidia/nemotron-3-ultra-550b-a55b:free", "auto:free")
        ),
        Gateway(
            id = "runcrate", label = "Runcrate",
            url = "https://api.runcrate.ai/v1/chat/completions",
            keyName = "RUNCRATE_API_KEY",
            models = listOf("deepseek-ai/DeepSeek-V4.1-Flash", "zai-org/GLM-5.3-Flash"),
            deepModels = listOf("zai-org/GLM-5.3", "Qwen/Qwen3.8-Flash", "openai/gpt-oss-120b"),
            vision = listOf("deepseek-ai/DeepSeek-V4.1-Flash", "zai-org/GLM-5.3-Flash")
        ),
        Gateway(
            id = "groq", label = "Groq",
            url = "https://api.groq.com/openai/v1/chat/completions",
            keyName = "GROQ_API_KEY",
            models = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b")
        ),
        Gateway(
            id = "openrouter", label = "OpenRouter",
            url = "https://openrouter.ai/api/v1/chat/completions",
            keyName = "OPENROUTER_API_KEY",
            models = listOf("google/gemma-4-31b-it:free", "nvidia/nemotron-3-ultra-550b-a55b:free"),
            openRouterStyle = true
        ),
        Gateway(
            id = "kilo", label = "Kilo",
            url = "https://api.kilo.ai/api/openrouter/chat/completions",
            keyName = null,
            models = listOf("kilo-auto/free", "nvidia/nemotron-3.5-lightning:free"),
            deepModels = listOf("nvidia/nemotron-3-ultra-550b-a55b:free", "kilo-auto/free"),
            vision = listOf("nvidia/nemotron-3.5-super-vl:free", "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free"),
            headers = mapOf("HTTP-Referer" to "https://kilocode.ai", "X-Title" to "Kilo Code"),
            openRouterStyle = true
        ),
        Gateway(
            id = "llm7", label = "LLM7",
            url = "https://api.llm7.io/v1/chat/completions",
            keyName = null, anonymousBearer = "unused",
            models = listOf("fast", "default"),
            vision = listOf("default")
        ),
        Gateway(
            id = "plugsky", label = "Plugsky",
            url = "https://api.plugsky.com/v1/chat/completions",
            keyName = "PLUGSKY_API_KEY",
            models = listOf("plugsky-lite", "plugsky-micro"),
            vision = listOf("plugsky-lite"),
            maxTokens = 2000
        ),
        Gateway(
            id = "pollinations", label = "Pollinations",
            url = "https://text.pollinations.ai/openai/chat/completions",
            keyName = null,
            models = listOf("openai-fast", "openai")
        )
    )

    fun byId(id: String): Gateway? = all.firstOrNull { it.id == id }
}

class ChatEngine(private val keyOf: (String) -> String) {

    data class Msg(val role: String, val content: String, val imagesB64: List<String> = emptyList())
    data class Result(val text: String, val reasoning: String, val via: String, val ms: Long)

    private val json = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val benchedUntil = ConcurrentHashMap<String, Long>()

    fun ready(g: Gateway): Boolean = g.keyName == null || keyOf(g.keyName).isNotBlank()

    /**
     * Tries each ready gateway in order (or only [pinned]) and streams the first one that answers.
     * [onDelta] receives the accumulated (answer, thinking) so far, on the main thread.
     */
    suspend fun complete(
        messages: List<Msg>,
        temperature: Double,
        pinned: String,
        deep: Boolean,
        onDelta: (String, String) -> Unit
    ): Result? {
        val vision = messages.any { it.imagesB64.isNotEmpty() }
        val ready = Gateways.all.filter { ready(it) && (pinned == "auto" || it.id == pinned) }
        val now = System.currentTimeMillis()
        val order = ready.filter { (benchedUntil[it.id] ?: 0L) < now }.ifEmpty { ready }
        for (g in order) {
            val models = when {
                vision -> g.vision
                deep -> g.deepModels.ifEmpty { g.models }
                else -> g.models
            }
            if (models.isEmpty()) continue
            for (model in models) {
                val started = System.currentTimeMillis()
                val out = try {
                    stream(g, model, messages, temperature, deep, onDelta)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.d(TAG, "${g.id}/$model failed: ${e.message}")
                    null
                }
                if (out != null && out.first.isNotBlank()) {
                    return Result(out.first, out.second, "${g.label} · $model", System.currentTimeMillis() - started)
                }
            }
            benchedUntil[g.id] = System.currentTimeMillis() + 45_000L
        }
        return null
    }

    private fun payload(model: String, messages: List<Msg>, temperature: Double, g: Gateway, deep: Boolean): String =
        JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    val o = JSONObject().put("role", m.role)
                    if (m.imagesB64.isEmpty()) {
                        o.put("content", m.content)
                    } else {
                        o.put("content", JSONArray().apply {
                            put(JSONObject().put("type", "text").put("text", m.content))
                            m.imagesB64.forEach { b64 ->
                                put(
                                    JSONObject().put("type", "image_url")
                                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                                )
                            }
                        })
                    }
                    put(o)
                }
            })
            put("temperature", temperature)
            put("stream", true)
            g.maxTokens?.let { put("max_tokens", it) }
            if (g.openRouterStyle && !deep) put("reasoning", JSONObject().put("enabled", false))
        }.toString()

    private suspend fun stream(
        g: Gateway,
        model: String,
        messages: List<Msg>,
        temperature: Double,
        deep: Boolean,
        onDelta: (String, String) -> Unit
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val body = payload(model, messages, temperature, g, deep)
        val key = g.keyName?.let { keyOf(it) }.orEmpty()
        val rb = Request.Builder()
            .url(g.url)
            .header("User-Agent", "MAGIN-X/1.0 (Android)")
            .header("Accept", "text/event-stream, application/json")
            .post(body.toRequestBody(json))
        g.headers.forEach { (k, v) -> rb.header(k, v) }
        when {
            key.isNotBlank() -> rb.header("Authorization", "Bearer $key")
            g.anonymousBearer != null -> rb.header("Authorization", "Bearer ${g.anonymousBearer}")
        }
        val call = client.newCall(rb.build())
        val handle = currentCoroutineContext().job.invokeOnCompletion { runCatching { call.cancel() } }
        try {
            call.execute().use { r ->
                if (!r.isSuccessful) {
                    Log.d(TAG, "${g.id}/$model HTTP ${r.code}")
                    return@withContext null
                }
                val source = r.body?.source() ?: return@withContext null
                val type = r.header("Content-Type").orEmpty()
                if (!type.contains("event-stream")) {
                    val raw = source.readUtf8()
                    val msg = runCatching {
                        JSONObject(raw).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    }.getOrNull()
                    val content = msg?.optString("content")?.takeIf { it != "null" }.orEmpty()
                    val reasoning = msg?.optString("reasoning_content")?.takeIf { it != "null" }.orEmpty()
                    val split = PromptBuilder.splitThink(content)
                    val thinking = listOf(reasoning, split.second).filter { it.isNotBlank() }.joinToString("\n")
                    withContext(Dispatchers.Main) { onDelta(split.first, thinking) }
                    return@withContext split.first to thinking
                }
                val answer = StringBuilder()
                val thinking = StringBuilder()
                var lastEmit = 0L
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    val t = line.trim()
                    if (!t.startsWith("data:")) continue
                    val data = t.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue
                    val delta = runCatching {
                        JSONObject(data).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                    }.getOrNull() ?: continue
                    delta.optString("content").takeIf { it.isNotEmpty() && it != "null" }?.let { answer.append(it) }
                    (delta.optString("reasoning_content").takeIf { it.isNotEmpty() && it != "null" }
                        ?: delta.optString("reasoning").takeIf { it.isNotEmpty() && it != "null" })
                        ?.let { thinking.append(it) }
                    val now = System.currentTimeMillis()
                    if (now - lastEmit > 45) {
                        lastEmit = now
                        val split = PromptBuilder.splitThink(answer.toString())
                        val th = (thinking.toString() + split.second).trim()
                        withContext(Dispatchers.Main) { onDelta(split.first, th) }
                    }
                }
                val split = PromptBuilder.splitThink(answer.toString())
                val th = (thinking.toString() + split.second).trim()
                withContext(Dispatchers.Main) { onDelta(split.first, th) }
                split.first to th
            }
        } finally {
            handle.dispose()
        }
    }

    private companion object { const val TAG = "MaginX" }
}
