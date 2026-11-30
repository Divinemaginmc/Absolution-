package com.example.ai.magin

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import com.example.ai.NvidiaChatMessage
import com.example.ai.NvidiaNimClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Which brain answered: a cloud core or an on-device one. */
enum class MaginCore(val tag: String) { ONLINE("⚡ ONLINE CORE"), LOCAL("📴 LOCAL CORE") }

data class MaginReply(val text: String, val core: MaginCore, val engine: String)

/**
 * MAGIN-X — "a combination of lots and lots of AI". Routes every request by live connectivity:
 *
 *  Online : g4f.space (Llama 3.3 70B) → Kilo (kilo-auto/free) → LLM7 (gpt-4o-mini) → NVIDIA NIM
 *           (only models that pass a probe first).
 *  Offline: Gemini Nano (ML Kit GenAI) → Transformers.js in a hidden WebView (SmolLM2 / Qwen2.5)
 *           → null, so the caller's local engine answers silently.
 */
object MaginX {
    private const val TAG = "MaginX"

    @Volatile private var app: Context? = null
    val nvidia: NvidiaNimClient by lazy { NvidiaNimClient() }

    private val _lastCore = MutableStateFlow<MaginCore?>(null)
    val lastCore: StateFlow<MaginCore?> = _lastCore.asStateFlow()

    private val _lastEngine = MutableStateFlow("MAGIN-X")
    val lastEngine: StateFlow<String> = _lastEngine.asStateFlow()

    /** UI side-effects requested from anywhere (e.g. a dragon flyby triggered by an action tag). */
    private val _uiEvents = MutableSharedFlow<MaginAction>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<MaginAction> = _uiEvents.asSharedFlow()

    fun emitUi(action: MaginAction) {
        _uiEvents.tryEmit(action)
    }

    fun init(context: Context) {
        val a = context.applicationContext
        app = a
        MaginConnectivity.init(a)
        MaginMemoryCore.init(a)
        TransformersJsCore.init(a)
    }

    fun attachHost(host: ViewGroup) = TransformersJsCore.attachHost(host)

    fun context(): Context? = app

    // ------------------------------------------------------------------ prompts

    /** OpenAI-style messages: persona + memory, recent turns (isUser, text), then the new user turn. */
    fun buildChat(history: List<Pair<Boolean, String>>, userText: String, extraContext: String? = null, turns: Int = 10): List<MaginMsg> = buildList {
        add(MaginMsg("system", MaginPersona.systemPrompt(MaginMemoryCore.promptBlock())))
        history.filter { it.second.isNotBlank() }.takeLast(turns).forEach { (isUser, text) ->
            add(MaginMsg(if (isUser) "user" else "assistant", text.take(2000)))
        }
        val content = if (extraContext.isNullOrBlank()) userText else "$extraContext\n\n$userText"
        add(MaginMsg("user", content))
    }

    // ------------------------------------------------------------------ main entry

    /**
     * `askMaginAI(messages)`: picks the core by connectivity and falls through until one answers.
     * Returns null when every core failed (the caller then uses the local engine).
     */
    suspend fun askMaginAI(
        messages: List<MaginMsg>,
        temperature: Double = 0.85,
        maxTokens: Int? = null,
        onPartial: (String) -> Unit = {},
        imageBase64Jpeg: String? = null,
        allowLocalCores: Boolean = true
    ): MaginReply? {
        val online = MaginConnectivity.refresh()
        if (online) {
            // Vision: only NVIDIA's verified vision models can see images.
            if (imageBase64Jpeg != null) {
                nvidiaReply(messages, temperature, maxTokens ?: 1024, imageBase64Jpeg, onPartial)?.let { return it }
            }
            val r = runCatching { MaginOnlineCore.complete(messages, temperature, maxTokens) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            if (r != null) return record(MaginReply(r.text, MaginCore.ONLINE, r.provider.label))
            nvidiaReply(messages, temperature, maxTokens ?: 1024, null, onPartial)?.let { return it }
        }
        if (!allowLocalCores) return null
        return localReply(messages, temperature, onPartial)
    }

    private suspend fun nvidiaReply(
        messages: List<MaginMsg>,
        temperature: Double,
        maxTokens: Int,
        imageBase64Jpeg: String?,
        onPartial: (String) -> Unit
    ): MaginReply? {
        if (!nvidia.hasConfiguredKey()) return null
        val lastUserIndex = messages.indexOfLast { it.role == "user" }
        val nv = messages.mapIndexed { i, m ->
            NvidiaChatMessage(role = m.role, text = m.content, imageBase64Jpeg = if (i == lastUserIndex) imageBase64Jpeg else null)
        }
        val result = runCatching {
            nvidia.streamChatCompletion(
                messages = nv,
                requiresVision = imageBase64Jpeg != null,
                temperature = temperature,
                maxTokens = maxTokens,
                onPartialText = { partial -> onPartial(partial) }
            )
        }.onFailure { if (it is CancellationException) throw it; Log.w(TAG, "NVIDIA failed: ${it.message}") }.getOrNull()
            ?: return null
        return record(MaginReply(MaginOnlineCore.cleanReasoning(result.content), MaginCore.ONLINE, "NVIDIA · ${NvidiaNimClient.formatModelLabel(result.modelId)}"))
    }

    private suspend fun localReply(messages: List<MaginMsg>, temperature: Double, onPartial: (String) -> Unit): MaginReply? {
        val ctx = app ?: return null
        // 1) Gemini Nano (AICore)
        val nanoPrompt = flatten(messages, compact = false)
        GeminiNanoCore.generate(nanoPrompt) { onPartial(it) }?.let {
            return record(MaginReply(it, MaginCore.LOCAL, "Gemini Nano"))
        }
        // 2) Transformers.js (only once its model is on disk — never a surprise 250 MB download)
        if (TransformersJsCore.isModelCached(ctx)) {
            val system = MaginPersona.compactSystemPrompt(MaginMemoryCore.promptBlock(12))
            val small = buildList {
                add(MaginMsg("system", system))
                messages.filter { it.role != "system" }.takeLast(5).forEach { add(MaginMsg(it.role, it.content.take(700))) }
            }
            val model = TransformersJsCore.selectedModel(ctx)
            runCatching { TransformersJsCore.generate(ctx, small, maxNewTokens = 220, temperature = temperature, onPartial = onPartial) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
                ?.let { return record(MaginReply(it, MaginCore.LOCAL, "Transformers.js · ${model.label}")) }
        }
        return null
    }

    /** Fast, tiny, online-only completion (referee, quick replies). Null when offline or slow. */
    suspend fun askFast(messages: List<MaginMsg>, maxTokens: Int = 160, temperature: Double = 0.6, timeoutMs: Long = 4_000L): String? {
        if (!MaginConnectivity.isOnline) return null
        val r = runCatching { MaginOnlineCore.complete(messages, temperature, maxTokens, timeoutMs) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()
        if (r != null) return r.text
        if (!nvidia.hasConfiguredKey()) return null
        return runCatching {
            nvidia.streamChatCompletion(
                messages = messages.map { NvidiaChatMessage(it.role, it.content) },
                temperature = temperature,
                maxTokens = maxTokens,
                onPartialText = {}
            )?.content
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    fun recordLocalFallback() {
        _lastCore.value = MaginCore.LOCAL
        _lastEngine.value = "Local Recall Engine"
    }

    private fun record(reply: MaginReply): MaginReply {
        _lastCore.value = reply.core
        _lastEngine.value = reply.engine
        return reply
    }

    /** Single prompt string for engines without chat roles (Gemini Nano). */
    fun flatten(messages: List<MaginMsg>, compact: Boolean): String = buildString {
        val system = messages.firstOrNull { it.role == "system" }?.content
            ?: MaginPersona.systemPrompt(MaginMemoryCore.promptBlock())
        append(if (compact) MaginPersona.compactSystemPrompt(MaginMemoryCore.promptBlock(12)) else system)
        append("\n\n[CHAT]\n")
        messages.filter { it.role != "system" }.takeLast(8).forEach { m ->
            append(if (m.role == "user") "User: " else "MAGIN-X: ")
            append(m.content.take(900))
            append('\n')
        }
        append("MAGIN-X:")
    }

    // ------------------------------------------------------------------ helpers for chat features

    /** Pulls the first JSON object out of a model reply (code fences, chatter around it…). */
    fun extractJsonObject(raw: String?): JSONObject? {
        if (raw.isNullOrBlank()) return null
        val s = raw.indexOf('{')
        val e = raw.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return runCatching { JSONObject(raw.substring(s, e + 1)) }.getOrNull()
    }

    fun extractJsonArray(raw: String?): JSONArray? {
        if (raw.isNullOrBlank()) return null
        val s = raw.indexOf('[')
        val e = raw.lastIndexOf(']')
        if (s < 0 || e <= s) return null
        return runCatching { JSONArray(raw.substring(s, e + 1)) }.getOrNull()
    }

    /** Three witty reply suggestions for the last message of a chat. */
    suspend fun quickReplies(lastSender: String, lastText: String, contextLines: List<String>): List<String> {
        val messages = listOf(
            MaginMsg(
                "system",
                "You are MAGIN-X, a savage, witty texting wingman. Suggest exactly 3 short, clever replies (max 12 words each) " +
                    "the user could send back. Match the chat's slang and emoji vibe. Output ONLY a JSON array of 3 strings."
            ),
            MaginMsg(
                "user",
                buildString {
                    if (contextLines.isNotEmpty()) {
                        appendLine("Recent chat:")
                        contextLines.takeLast(6).forEach { appendLine(it) }
                    }
                    append("Reply to $lastSender: \"${lastText.take(400)}\"")
                }
            )
        )
        val raw = askFast(messages, maxTokens = 140, temperature = 0.9, timeoutMs = 6_000L)
            ?: askMaginAI(messages, temperature = 0.9, maxTokens = 140)?.text
        val arr = extractJsonArray(raw)
        val list = if (arr != null) {
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotBlank() } }
        } else {
            raw.orEmpty().lines().map { it.trim().trimStart('-', '*', '•', '1', '2', '3', '.', ')', ' ').trim('"') }.filter { it.length in 2..90 }
        }
        return list.map { it.take(120) }.distinct().take(3).ifEmpty { fallbackReplies(lastText) }
    }

    private fun fallbackReplies(lastText: String): List<String> {
        val q = lastText.trim().endsWith("?")
        return if (q) listOf("Obviously yes 😎", "Ask me again after you level up 💀", "Hmm… define \"${lastText.take(14).trim()}\" 🧢")
        else listOf("Certified W 🔥", "That's cap and you know it 🧢", "Say less 😎")
    }
}
