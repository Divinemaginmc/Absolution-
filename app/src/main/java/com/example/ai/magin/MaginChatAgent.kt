package com.example.ai.magin

import android.content.Context
import android.util.Log
import com.example.chat.ChatEngine
import com.example.chat.ChatMessage
import com.example.data.MemeFeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * `@ai <prompt>` inside any DM or room: the asking phone generates the answer and publishes it
 * as MAGIN-X, so everyone in the conversation sees the same glowing AI bubble.
 */
object MaginChatAgent {
    private const val TAG = "MaginChatAgent"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val AI_PREFIX = Regex("^\\s*@(ai|magin|maginx|magin-x)\\b[:,]?\\s*", RegexOption.IGNORE_CASE)

    private val _thinking = MutableStateFlow<Set<String>>(emptySet())
    /** Conversation ids where MAGIN-X is currently cooking a reply. */
    val thinking: StateFlow<Set<String>> = _thinking.asStateFlow()

    fun isAiCommand(text: String): Boolean = AI_PREFIX.containsMatchIn(text)

    fun stripCommand(text: String): String = text.replaceFirst(AI_PREFIX, "").trim()

    /**
     * @param askerMessageId id of the user's `@ai …` message (the MAGIN-X bubble quotes it).
     * @param replyTarget message the user was replying to ("reply to this"), if any.
     * @param recent the thread's latest messages for context.
     */
    fun answer(
        context: Context,
        conversationId: String,
        isRoom: Boolean,
        rawText: String,
        askerMessageId: String,
        askerName: String,
        replyTarget: ChatMessage?,
        recent: List<ChatMessage>
    ) {
        val engine = ChatEngine.get(context)
        val prompt = stripCommand(rawText)
        _thinking.value = _thinking.value + conversationId
        scope.launch {
            try {
                val contextLines = recent.filter { it.text.isNotBlank() }.takeLast(8).joinToString("\n") { m ->
                    "${if (m.senderId == ChatEngine.MAGIN_ID) "MAGIN-X" else m.senderName}: ${m.text.take(300)}"
                }
                val task = when {
                    prompt.isNotBlank() && replyTarget != null ->
                        "$askerName asks you about ${replyTarget.senderName}'s message \"${replyTarget.text.take(400)}\": $prompt"
                    prompt.isNotBlank() -> "$askerName asks: $prompt"
                    replyTarget != null -> "$askerName wants you to reply to ${replyTarget.senderName}'s message: \"${replyTarget.text.take(400)}\""
                    else -> "$askerName summoned you. Reply to the last few messages of the chat with your signature roast + something useful."
                }
                val chatNote = "[CHAT CONTEXT — you are inside a ${if (isRoom) "public room" else "DM"} between humans. Keep it under 70 words, punchy, mirror their slang.]\n$contextLines"
                val messages = MaginX.buildChat(emptyList(), task, extraContext = chatNote)
                MaginMemoryCore.learnFrom(prompt)
                val reply = MaginX.askMaginAI(messages, temperature = 0.85, maxTokens = 260)
                val raw = reply?.text ?: localFallback(prompt, replyTarget)
                val parsed = MaginActions.parse(raw)
                val text = parsed.text.ifBlank { "Done. Obviously. 😎" }
                engine.sendAsMagin(
                    conversationId = conversationId,
                    rawText = text,
                    replyToId = askerMessageId,
                    replyToName = askerName,
                    replyToText = rawText.take(300)
                )
                parsed.actions.forEach { action ->
                    when (action) {
                        is MaginAction.Image -> {
                            val url = findImage(action.query)
                            if (url != null) engine.sendAsMagin(conversationId, url)
                        }
                        MaginAction.SpawnDragon -> MaginX.emitUi(action)
                        else -> Unit // theme / sound / clear are personal settings — not applied from shared chats
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "@ai failed: ${e.message}")
                engine.sendAsMagin(conversationId, "My circuits are too elite for this network right now. Try again in a sec ⚡")
            } finally {
                _thinking.value = _thinking.value - conversationId
            }
        }
    }

    /** The pinned, local-only MAGIN-X DM: full persona chat with memory and live action tags. */
    fun replyInMaginDm(context: Context, userText: String, history: List<ChatMessage>) {
        val app = context.applicationContext
        val engine = ChatEngine.get(app)
        val conv = ChatEngine.MAGIN_CONVERSATION_ID
        _thinking.value = _thinking.value + conv
        scope.launch {
            try {
                val turns = history.filter { it.text.isNotBlank() && !com.example.ui.chat.isImageMessage(it.text) }
                    .takeLast(12)
                    .map { (it.senderId != ChatEngine.MAGIN_ID) to it.text }
                // `history` may already contain the message being answered.
                val trimmed = if (turns.lastOrNull()?.let { it.first && it.second == userText } == true) turns.dropLast(1) else turns
                MaginMemoryCore.learnFrom(userText)
                val reply = MaginX.askMaginAI(MaginX.buildChat(trimmed, userText), temperature = 0.85, maxTokens = 700)
                val raw = reply?.text ?: run {
                    MaginX.recordLocalFallback()
                    localFallback(userText, null)
                }
                val parsed = MaginActions.parse(raw)
                engine.sendAsMagin(conv, parsed.text.ifBlank { "Done. Flawlessly. 😎" })
                for (action in parsed.actions) {
                    runCatching {
                        when (action) {
                            is MaginAction.Theme -> {
                                val repo = com.example.data.SettingsRepository(app)
                                when (action.kind) {
                                    MaginAction.ThemeKind.DARK -> repo.setThemeMode(com.example.model.AppThemeMode.AMOLED_BLACK)
                                    MaginAction.ThemeKind.SCULK -> {
                                        repo.setThemeMode(com.example.model.AppThemeMode.AMOLED_BLACK)
                                        repo.setAccentPalette(com.example.model.AccentPalette.NEON_CYAN)
                                    }
                                    MaginAction.ThemeKind.CYBER -> {
                                        repo.setThemeMode(com.example.model.AppThemeMode.ICHIGO_NEON)
                                        repo.setAccentPalette(com.example.model.AccentPalette.NEXUS_PINK)
                                    }
                                }
                            }
                            MaginAction.SpawnDragon -> MaginX.emitUi(action)
                            is MaginAction.Sound -> {
                                com.example.ui.chat.ChatFxPrefs.setSound(app, action.on)
                                MaginX.emitUi(action)
                            }
                            MaginAction.ClearChat -> {
                                kotlinx.coroutines.delay(1_500L)
                                engine.clearMaginDm()
                            }
                            is MaginAction.Image -> {
                                val url = findImage(action.query)
                                engine.sendAsMagin(conv, url ?: "Couldn't find a SFW pic worthy of me for \"${action.query}\". The internet failed, not me. 💀")
                            }
                        }
                    }.onFailure { if (it is CancellationException) throw it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "MAGIN DM failed: ${e.message}")
                engine.sendAsMagin(conv, "Glitch in the matrix. Even perfection needs a reboot sometimes. Ask again ⚡")
            } finally {
                _thinking.value = _thinking.value - conv
            }
        }
    }

    private fun localFallback(prompt: String, replyTarget: ChatMessage?): String {
        MaginX.recordLocalFallback()
        return when {
            replyTarget != null -> "\"${replyTarget.text.take(60)}\"? Bold take. I'd rate it a solid 4/10 — fix your vibe and try again 😎"
            prompt.isBlank() -> "MAGIN-X online. Offline mode, but still smarter than everyone here 💀"
            else -> "Network's ghosting me, but here's the truth: you already know the answer to \"${prompt.take(60)}\" — you just wanted my attention 😎"
        }
    }

    /** Reddit search (SFW, direct jpg/png/gif/webp only) for MAGIN-X's `[ACTION:IMAGE:…]`. */
    suspend fun findImage(query: String): String? = runCatching {
        MemeFeed.imageSearch(query).firstOrNull()?.url
    }.getOrNull()
}
