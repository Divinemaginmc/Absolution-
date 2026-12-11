package com.absolute.maginx.ai

import com.absolute.maginx.data.ChatMsg

/** Bounded context for this chat only; this is not long-term or cross-chat memory. */
object ActiveChat {
    private const val MAX_MESSAGES = 40
    private val sendRequest = Regex(
        "(?is)^\\s*(?:please\\s+|can you\\s+|could you\\s+|would you\\s+|use\\s+[^\\n]{1,60}?\\s+to\\s+)*" +
            "(?:send|reply|message|dm|email|forward)\\b"
    )
    private val messagingService = Regex("(?i)\\b(instagram|instadm|insta|zernio|whatsapp|telegram|discord|slack|gmail|email|dm|dms|inbox)\\b")
    private val inboxRead = Regex("(?i)\\b(read|check|find|list|summari[sz]e|describe|remember|know|messages?|conversations?|chat|inbox)\\b")
    private val inboxFollowUp = Regex("(?i)\\b(him|her|them|their|his|hers|conversation|messages?|chat|reply)\\b")
    private val howToSend = Regex("(?i)^\\s*how\\s+(?:can|do)\\s+(?:i|you)\\s+(?:send|reply|dm)\\b")
    private val briefApproval = Regex("(?i)^\\s*(?:ok|okay|yes|send it|go ahead)[.!\\s]*$")
    private val approvalQuestion = Regex("(?i)\\b(ok|okay|confirm|approve|want me to|shall i|should i|ready to|send it)\\b")
    private val draftRequest = Regex("(?i)\\b(draft|compose|prepare|write)\\b[\\s\\S]{0,120}\\b(reply|message|dm)\\b")
    private val phoneControl = Regex("(?i)\\b(open|launch|tap|swipe|click|screen|my phone|this phone|on my phone|use (?:the |my )?phone)\\b")
    fun explicitlyRequestsPhoneControl(text: String): Boolean = phoneControl.containsMatchIn(text)
    private val explicitSearch = Regex("(?i)^\\s*(?:/web\\b|(?:please\\s+)?(?:search|google|look up|browse)\\b)")

    /** Keep the beginning and the recent turns, in order, and never include a pending or blank error reply. */
    fun history(messages: List<ChatMsg>, currentReplyId: String): List<ChatMsg> {
        val complete = messages.filter { it.id != currentReplyId && !it.pending && (!it.error || it.text.isNotBlank()) }
        return if (complete.size <= MAX_MESSAGES) complete
        else complete.take(2) + complete.takeLast(MAX_MESSAGES - 2)
    }

    /** User-provided private messages must not become search queries merely because the Search toggle is on. */
    fun suppressAutomaticSearch(text: String, previous: List<ChatMsg> = emptyList()): Boolean =
        !explicitSearch.containsMatchIn(text) && (sendRequest.containsMatchIn(text) || needsMessagingTools(text, previous))

    /** A messaging action can need installed tools even if it doesn't repeat a plugin's name. */
    fun needsMessagingTools(text: String, previous: List<ChatMsg>): Boolean {
        if (howToSend.containsMatchIn(text) || explicitSearch.containsMatchIn(text)) return false
        val recentMessaging = previous.takeLast(8).asReversed().any { m ->
            m.role == "assistant" && m.tools.any { it.ms >= 0 && messagingService.containsMatchIn(it.plugin + " " + it.tool) }
        }
        val last = previous.lastOrNull()
        if (draftRequest.containsMatchIn(text) && (messagingService.containsMatchIn(text) || recentMessaging)) return true
        if (briefApproval.matches(text) && recentMessaging && last?.role == "assistant" &&
            inboxFollowUp.containsMatchIn(last.text) && approvalQuestion.containsMatchIn(last.text)) return true
        if (sendRequest.containsMatchIn(text)) return messagingService.containsMatchIn(text) || recentMessaging
        if (messagingService.containsMatchIn(text) && inboxRead.containsMatchIn(text)) return true
        return recentMessaging && inboxRead.containsMatchIn(text) && inboxFollowUp.containsMatchIn(text)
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
