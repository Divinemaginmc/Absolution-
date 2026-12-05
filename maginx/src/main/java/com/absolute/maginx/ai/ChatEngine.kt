package com.absolute.maginx.ai

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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
    val maxTokens: Int? = null,
    /** Extra values the gateway needs besides [keyName]; each may appear in [url] as {NAME} (e.g. an account id). */
    val needs: List<String> = emptyList()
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
        // Cloudflare Workers AI (free daily allowance), OpenAI-compatible endpoint under the owner's account.
        Gateway(
            id = "cloudflare", label = "Cloudflare AI",
            url = "https://api.cloudflare.com/client/v4/accounts/{CLOUDFLARE_ACCOUNT_ID}/ai/v1/chat/completions",
            keyName = "CLOUDFLARE_API_TOKEN",
            needs = listOf("CLOUDFLARE_ACCOUNT_ID"),
            models = listOf("@cf/openai/gpt-oss-120b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast"),
            deepModels = listOf("@cf/openai/gpt-oss-120b", "@cf/qwen/qwq-32b"),
            vision = listOf("@cf/meta/llama-4-scout-17b-16e-instruct"),
            maxTokens = 2048
        ),
        // Hugging Face Inference Providers router (free monthly credits), OpenAI-compatible.
        Gateway(
            id = "huggingface", label = "Hugging Face",
            url = "https://router.huggingface.co/v1/chat/completions",
            keyName = "HF_TOKEN",
            models = listOf("openai/gpt-oss-120b", "meta-llama/Llama-3.3-70B-Instruct"),
            deepModels = listOf("openai/gpt-oss-120b", "deepseek-ai/DeepSeek-R1"),
            vision = listOf("meta-llama/Llama-4-Scout-17B-16E-Instruct"),
            maxTokens = 2048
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
        // Kilo's newer free-pool gateway (no key, no card). Same free models as above; a second door
        // in case the OpenRouter-style path above is busy or retired (Pollinations stays the final fallback).
        Gateway(
            id = "kilogw", label = "Kilo Gateway",
            url = "https://api.kilo.ai/api/gateway/chat/completions",
            keyName = null,
            models = listOf("kilo-auto/free"),
            deepModels = listOf("kilo-auto/free"),
            headers = mapOf("HTTP-Referer" to "https://kilocode.ai", "X-Title" to "Kilo Code"),
            openRouterStyle = true
        ),
        // The owner's own 9Router (github.com/decolua/9router): an OpenAI-compatible router running on the phone
        // (Termux, 127.0.0.1:20128) or on a PC reached over Tailscale. Address, key and model are set in Connect.
        Gateway(
            id = "ninerouter", label = "9Router",
            url = "{NINEROUTER_URL}/chat/completions",
            keyName = "NINEROUTER_API_KEY",
            needs = listOf("NINEROUTER_URL", "NINEROUTER_MODEL"),
            models = listOf("{NINEROUTER_MODEL}"),
            vision = listOf("{NINEROUTER_MODEL}")
        ),
        Gateway(
            id = "pollinations", label = "Pollinations",
            url = "https://text.pollinations.ai/openai/chat/completions",
            keyName = null,
            models = listOf("openai-fast", "openai")
        )
    )

    fun byId(id: String): Gateway? = all.firstOrNull { it.id == id }

    /** Your own router (9Router) answers first in Auto once it is set up. */
    const val OWN_ROUTER = "ninerouter"

    /**
     * Turns whatever the user pasted ("127.0.0.1:20128", "http://localhost:20128/v1/", ".../v1/chat/completions")
     * into an OpenAI base URL ending in /v1. Pure (unit-tested).
     */
    fun routerBase(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (u.isEmpty()) return ""
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "http://$u"
        u = u.removeSuffix("/chat/completions").removeSuffix("/models").trimEnd('/')
        if (!u.endsWith("/v1")) u += "/v1"
        return u
    }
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

    fun ready(g: Gateway): Boolean =
        (g.keyName == null || keyOf(g.keyName).isNotBlank()) && g.needs.all { keyOf(it).isNotBlank() }

    private fun urlOf(g: Gateway): String = g.needs.fold(g.url) { u, n ->
        u.replace("{$n}", if (n.endsWith("_URL")) Gateways.routerBase(keyOf(n)) else keyOf(n))
    }

    /** Model ids with {NAME} placeholders filled from settings (the router's model is the user's choice). */
    private fun resolve(models: List<String>): List<String> = models.map { m ->
        Regex("""\{([A-Z0-9_]+)}""").replace(m) { r -> keyOf(r.groupValues[1]).trim() }
    }.filter { it.isNotBlank() && !it.contains('{') }

    /** The (gateway, model) pairs to try, first model of every gateway before any second model. */
    fun candidates(pinned: String, deep: Boolean, vision: Boolean): List<Pair<Gateway, String>> {
        val ready = Gateways.all.filter { ready(it) && (pinned == "auto" || it.id == pinned) }
            .sortedBy { if (it.id == Gateways.OWN_ROUTER) 0 else 1 }
        val now = System.currentTimeMillis()
        val fresh = ready.filter { (benchedUntil[it.id] ?: 0L) < now }
        val order = fresh + ready.filter { it !in fresh }
        val lists = order.map { g ->
            g to resolve(
                when {
                    vision -> g.vision
                    deep -> g.deepModels.ifEmpty { g.models }
                    else -> g.models
                }
            )
        }.filter { it.second.isNotEmpty() }
        val out = mutableListOf<Pair<Gateway, String>>()
        val depth = lists.maxOfOrNull { it.second.size } ?: 0
        for (i in 0 until depth) lists.forEach { (g, ms) -> if (i < ms.size) out += g to ms[i] }
        return out
    }

    /**
     * Races the engines: starts the first one, and if it hasn't produced a token after [HEDGE_MS] (or fails),
     * starts the next one too. The first engine to stream a token wins; the others are cancelled.
     * Each attempt must produce its first token within [FIRST_TOKEN_MS]. [onDelta] gets (answer, thinking) so far.
     */
    suspend fun complete(
        messages: List<Msg>,
        temperature: Double,
        pinned: String,
        deep: Boolean,
        onDelta: (String, String) -> Unit
    ): Result? {
        val vision = messages.any { it.imagesB64.isNotEmpty() }
        val cands = candidates(pinned, deep, vision).take(14)
        if (cands.isEmpty()) return null
        return withTimeoutOrNull(TOTAL_MS) { race(cands, messages, temperature, deep, onDelta) }
    }

    private suspend fun race(
        cands: List<Pair<Gateway, String>>,
        messages: List<Msg>,
        temperature: Double,
        deep: Boolean,
        onDelta: (String, String) -> Unit
    ): Result? = coroutineScope {
        val winner = AtomicInteger(-1)
        val events = Channel<Int>(Channel.UNLIMITED)
        val outcome = CompletableDeferred<Result?>()
        val attempts = ArrayList<Job>()
        val firstTokenMs = if (deep) FIRST_TOKEN_DEEP_MS else FIRST_TOKEN_MS
        val driver = launch {
            for ((i, c) in cands.withIndex()) {
                // If an earlier candidate already streamed a token (winner >= 0), wait until it either
                // completes `outcome` (which cancels driver) or fails and resets `winner` back to -1.
                while (winner.get() >= 0 && !outcome.isCompleted) {
                    events.receive()
                }
                if (outcome.isCompleted) break
                val (g, model) = c
                attempts += launch {
                    val started = System.currentTimeMillis()
                    val signal = CompletableDeferred<Unit>()
                    val work = async {
                        try {
                            stream(g, model, messages, temperature, deep) { a, t ->
                                if (a.isNotEmpty() || t.isNotEmpty()) {
                                    winner.compareAndSet(-1, i)
                                    signal.complete(Unit)
                                }
                                val w = winner.get()
                                if (w == i) onDelta(a, t)
                                else if (w >= 0) throw CancellationException("another engine answered first")
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.d(TAG, "${g.id}/$model failed: ${e.message}")
                            null
                        } finally {
                            signal.complete(Unit)
                        }
                    }
                    val inTime = withTimeoutOrNull(firstTokenMs) { signal.await(); true } ?: false
                    if (!inTime) work.cancel()
                    val out = if (inTime) work.await() else null
                    if (out != null && out.first.isNotBlank() && winner.get() == i) {
                        outcome.complete(Result(out.first, out.second, "${g.label} · $model", System.currentTimeMillis() - started))
                        events.trySend(i)
                    } else {
                        winner.compareAndSet(i, -1)
                        benchedUntil[g.id] = System.currentTimeMillis() + 45_000L
                        events.trySend(i)
                    }
                }
                withTimeoutOrNull(HEDGE_MS) { events.receive() }
            }
            attempts.joinAll()
            outcome.complete(null)
        }
        val r = outcome.await()
        driver.cancel()
        attempts.forEach { it.cancel() }
        r
    }

    /** Quick health check for the Engine Status screen: (ok, milliseconds). */
    suspend fun ping(g: Gateway): Pair<Boolean, Long> {
        val model = resolve(g.models).firstOrNull() ?: return false to 0L
        val started = System.currentTimeMillis()
        val out = withTimeoutOrNull(25_000L) {
            runCatching {
                stream(g, model, listOf(Msg("system", "Reply with the single word OK."), Msg("user", "ping")), 0.0, false) { _, _ -> }
            }.getOrNull()
        }
        val ok = out != null && (out.first.isNotBlank() || out.second.isNotBlank())
        return ok to (System.currentTimeMillis() - started)
    }

    /** Model ids a router offers (GET /v1/models), or an error message. For the 9Router setup dialog. */
    suspend fun listModels(rawUrl: String, key: String): Pair<List<String>, String?> = withContext(Dispatchers.IO) {
        val base = Gateways.routerBase(rawUrl)
        if (base.isEmpty()) return@withContext emptyList<String>() to "Enter the router address first."
        runCatching {
            val rb = Request.Builder().url("$base/models").header("User-Agent", "MAGIN-X/1.3 (Android)")
            if (key.isNotBlank()) rb.header("Authorization", "Bearer ${key.trim()}")
            client.newCall(rb.build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                when {
                    r.code == 401 || r.code == 403 -> emptyList<String>() to "The router rejected the API key (HTTP ${r.code})."
                    !r.isSuccessful -> emptyList<String>() to "The router answered HTTP ${r.code}."
                    else -> {
                        val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                        val ids = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } }
                        ids to (if (ids.isEmpty()) "Connected, but the router lists no models. Connect a provider in its dashboard." else null)
                    }
                }
            }
        }.getOrElse { e ->
            emptyList<String>() to when (e) {
                is java.net.ConnectException -> "Can't reach $base. Is 9Router running? (On the phone: start it in Termux.)"
                is java.net.UnknownHostException -> "Unknown host in $base."
                else -> "Couldn't connect: ${e.message ?: e.javaClass.simpleName}"
            }
        }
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
            .url(urlOf(g))
            .header("User-Agent", "MAGIN-X/1.3 (Android)")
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
                if (!type.contains("event-stream", ignoreCase = true)) {
                    val raw = source.readUtf8()
                    // Some OpenAI-compatible proxies stream SSE lines with text/plain or omitted Content-Type.
                    if (raw.trimStart().startsWith("data:")) {
                        val sseAns = StringBuilder()
                        val sseThink = StringBuilder()
                        raw.lineSequence().forEach { ln ->
                            val t = ln.trim()
                            if (!t.startsWith("data:")) return@forEach
                            val data = t.removePrefix("data:").trim()
                            if (data == "[DONE]" || data.isEmpty()) return@forEach
                            val delta = runCatching {
                                JSONObject(data).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                            }.getOrNull() ?: return@forEach
                            delta.optString("content").takeIf { it.isNotEmpty() && it != "null" }?.let { sseAns.append(it) }
                            (delta.optString("reasoning_content").takeIf { it.isNotEmpty() && it != "null" }
                                ?: delta.optString("reasoning").takeIf { it.isNotEmpty() && it != "null" })
                                ?.let { sseThink.append(it) }
                        }
                        val split = PromptBuilder.splitThink(sseAns.toString())
                        val th = (sseThink.toString() + split.second).trim()
                        if (split.first.isNotEmpty() || th.isNotEmpty()) {
                            withContext(Dispatchers.Main) { onDelta(split.first, th) }
                        }
                        return@withContext split.first to th
                    }
                    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext null
                    if (root.has("error") && !root.has("choices")) return@withContext null
                    val msg = root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    val content = msg?.optString("content")?.takeIf { it != "null" }.orEmpty()
                    val reasoning = (msg?.optString("reasoning_content")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: msg?.optString("reasoning")?.takeIf { it.isNotBlank() && it != "null" }).orEmpty()
                    val split = PromptBuilder.splitThink(content)
                    val thinking = listOf(reasoning, split.second).filter { it.isNotBlank() }.joinToString("\n")
                    if (split.first.isNotEmpty() || thinking.isNotEmpty()) {
                        withContext(Dispatchers.Main) { onDelta(split.first, thinking) }
                    }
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

    private companion object {
        const val TAG = "MaginX"
        const val HEDGE_MS = 6_000L
        const val FIRST_TOKEN_MS = 25_000L
        const val FIRST_TOKEN_DEEP_MS = 60_000L
        const val TOTAL_MS = 150_000L
    }
}
