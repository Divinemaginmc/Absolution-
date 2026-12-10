package com.absolute.maginx.ai

import com.absolute.maginx.data.ChatMsg

/** Bounded context for this chat only; this is not long-term or cross-chat memory. */
object ActiveChat {
    private const val MAX_MESSAGES = 40
    private val sendRequest = Regex(
        "(?is)^\\s*(?:please\\s+|can you\\s+|could you\\s+|would you\\s+|use\\s+[^\\n]{1,60}?\\s+to\\s+)*" +
            "(?:send|reply|message|dm|email|forward)\\b"
    )
    private val messagingService = Regex("(?i)\\b(instagram|zernio|whatsapp|telegram|discord|slack|gmail|email|dm|inbox)\\b")
    private val explicitSearch = Regex("(?i)^\\s*(?:/web\\b|(?:please\\s+)?(?:search|google|look up|browse)\\b)")

    /** Keep the beginning and the recent turns, in order, and never include a pending or blank error reply. */
    fun history(messages: List<ChatMsg>, currentReplyId: String): List<ChatMsg> {
        val complete = messages.filter { it.id != currentReplyId && !it.pending && (!it.error || it.text.isNotBlank()) }
        return if (complete.size <= MAX_MESSAGES) complete
        else complete.take(2) + complete.takeLast(MAX_MESSAGES - 2)
    }

    /** User-provided private messages must not become search queries merely because the Search toggle is on. */
    fun suppressAutomaticSearch(text: String): Boolean = sendRequest.containsMatchIn(text) && !explicitSearch.containsMatchIn(text)

    /** A messaging action can need installed tools even if it doesn't repeat a plugin's name. */
    fun needsMessagingTools(text: String, previous: List<ChatMsg>): Boolean {
        if (!sendRequest.containsMatchIn(text)) return false
        if (messagingService.containsMatchIn(text)) return true
        return previous.takeLast(8).asReversed().any { m ->
            m.role == "assistant" && m.tools.any { it.ms >= 0 && messagingService.containsMatchIn(it.plugin + " " + it.tool) }
        }
    }

    /** Only tool names and status, never arguments, results, tokens or external instructions. */
    fun toolEvidence(m: ChatMsg): String {
        if (m.role != "assistant") return ""
        val done = m.tools.filter { it.ms >= 0 }.takeLast(4)
        if (done.isEmpty()) return ""
        fun safe(s: String) = s.filter { it.isLetterOrDigit() || it in " _.-" }.take(60).ifBlank { "tool" }
        return done.joinToString(prefix = "\n\n[Earlier tool activity: ", postfix = ". Tool status alone does not prove an external action succeeded.]", separator = "; ") {
            "${safe(it.plugin)} / ${safe(it.tool)}: ${if (it.ok) "returned without error" else "failed or declined"}"
        }
    }
}
