package com.absolute.maginx.plugins

import org.json.JSONObject
import java.util.UUID

/** Only normalized, complete upstream thread details may become an approval target. */
internal object InstaDmTargetParser {
    private val numericId = Regex("[0-9]{1,64}")
    private val username = Regex("[A-Za-z0-9._]{1,30}")
    private val threadId = Regex("[A-Za-z0-9._:-]{1,256}")

    fun valid(target: Target): Boolean = numericId.matches(target.accountId) && username.matches(target.accountUsername) &&
        threadId.matches(target.threadId) && target.recipients.size in 1..100 &&
        (if (target.group) target.recipients.size >= 2 else target.recipients.size == 1) &&
        target.recipients.all { numericId.matches(it.id) && it.id != target.accountId && username.matches(it.username) } &&
        target.recipients.map { it.id }.distinct().size == target.recipients.size &&
        target.recipients.map { it.username.lowercase() }.distinct().size == target.recipients.size

    internal data class Person(val id: String, val username: String)
    internal data class Target(val accountId: String, val accountUsername: String, val threadId: String,
                               val group: Boolean, val recipients: List<Person>)

    /** Fail closed on missing metadata: group lists can be incomplete upstream, so live behavior requires verification. */
    fun parse(sessionAccount: String, exactThread: String, mailboxJson: String, detailJson: String): Target? = runCatching {
        require(numericId.matches(sessionAccount) && threadId.matches(exactThread))
        val viewer = JSONObject(mailboxJson).getJSONObject("viewer")
        val viewerId = viewer.getString("ig_id")
        val viewerName = viewer.getString("username")
        require(viewerId == sessionAccount && username.matches(viewerName))
        val thread = JSONObject(detailJson).getJSONObject("thread")
        require(thread.getString("id") == exactThread)
        val group = thread.get("is_group") as? Boolean ?: error("missing group flag")
        val people = thread.getJSONArray("participants")
        require(people.length() in 1..100)
        val recipients = mutableListOf<Person>()
        val seen = mutableSetOf<String>()
        var viewerCount = 0
        for (i in 0 until people.length()) {
            val person = people.getJSONObject(i)
            val id = person.getString("ig_id")
            val name = person.getString("username")
            require(numericId.matches(id) && username.matches(name) && seen.add(id))
            val isViewer = person.optBoolean("is_viewer", false)
            if (id == viewerId) {
                require(name.equals(viewerName, ignoreCase = true))
                viewerCount++
            } else {
                require(!isViewer)
                recipients += Person(id, name)
            }
        }
        require(viewerCount <= 1)
        require(if (group) recipients.size >= 2 else recipients.size == 1)
        require(recipients.map { it.username.lowercase() }.distinct().size == recipients.size)
        Target(viewerId, viewerName, exactThread, group, recipients.sortedBy { it.id })
    }.getOrNull()
}

/** In-memory only. The model never receives a sending capability or an approval token. */
internal class InstaDmDraftApproval(private val clockMs: () -> Long, private val ttlMs: Long = 180_000L) {
    internal data class Review(val id: String, val chatId: String, val previewId: String, val sessionRevision: String,
                               val target: InstaDmTargetParser.Target, val text: String, val expiresAt: Long)
    internal sealed class Result {
        data object NoDraft : Result()
        data object Rejected : Result()
        data object NotSent : Result()
        data object Unknown : Result()
        data object Accepted : Result()
    }
    /** Read-only preflight must independently fetch the current account + exact conversation. */
    internal interface Preflight {
        fun enabled(): Boolean
        fun sessionRevision(): String?
        fun resolve(target: InstaDmTargetParser.Target): InstaDmTargetParser.Target?
        /** One call only. Returning true means accepted, not delivered. Throwing means outcome unknown. */
        fun sendOnce(target: InstaDmTargetParser.Target, exactText: String): Boolean
    }

    private val drafts = HashMap<String, Review>()

    /** Called only after the application has bound a concrete, complete review UI to previewId. */
    @Synchronized fun stage(chatId: String, previewId: String, revision: String, target: InstaDmTargetParser.Target, text: String): Review? {
        if (chatId.isBlank() || previewId.isBlank() || revision.isBlank() || !InstaDmTargetParser.valid(target) || !reviewable(text) || ttlMs <= 0) return null
        if (drafts.containsKey(chatId)) return null // never silently replace a pending draft
        val now = clockMs()
        if (now > Long.MAX_VALUE - ttlMs) return null
        val frozen = target.copy(recipients = java.util.Collections.unmodifiableList(target.recipients.map { it.copy() }))
        return Review(UUID.randomUUID().toString(), chatId, previewId, revision, frozen, text, now + ttlMs)
            .also { drafts[chatId] = it }
    }

    @Synchronized fun cancel(chatId: String) { drafts.remove(chatId) }
    @Synchronized fun peek(chatId: String): Review? = drafts[chatId]

    /**
     * User text must be exactly OK, with no attachment, immediately after the unchanged app-owned review.
     * Consume before any checks or side effects. A failed/uncertain attempt is never retried by this gate.
     */
    fun approve(chatId: String, previewId: String, visibleReviewId: String, visibleReviewText: String, input: String, hasAttachment: Boolean,
                preflight: Preflight): Result {
        val draft = synchronized(this) { drafts.remove(chatId) } ?: return Result.NoDraft
        if (input.trim().lowercase() != "ok" || hasAttachment || previewId != draft.previewId || visibleReviewId != draft.id ||
            visibleReviewText != display(draft) ||
            clockMs() >= draft.expiresAt) return Result.Rejected
        val valid = try {
            preflight.enabled() && preflight.sessionRevision() == draft.sessionRevision &&
                preflight.resolve(draft.target) == draft.target &&
                preflight.enabled() && preflight.sessionRevision() == draft.sessionRevision && clockMs() < draft.expiresAt
        } catch (_: Exception) { false }
        if (!valid) return Result.NotSent
        return try {
            if (preflight.sendOnce(draft.target, draft.text)) Result.Accepted else Result.Unknown
        } catch (_: Exception) { Result.Unknown }
    }

    companion object {
        /** Plain-text review must be rendered verbatim, never through Markdown or a model. */
        fun display(review: Review): String = buildString {
            append("Instagram draft — NOT sent\n")
            append("From: @").append(review.target.accountUsername).append(" (ID ").append(review.target.accountId).append(")\n")
            append(if (review.target.group) "Group" else "Direct").append(" thread: ").append(review.target.threadId).append("\n")
            append("Recipients:\n")
            review.target.recipients.forEach { append("@").append(it.username).append(" (ID ").append(it.id).append(")\n") }
            append("\nFull message follows:\n").append(review.text)
            append("\n\nReply exactly OK to send once, or anything else to cancel. Approval expires.")
        }

        /** Preserve exact bytes/text; reject invisible controls and boundary whitespace that review could obscure. */
        fun reviewable(text: String): Boolean {
            if (text.isBlank() || text != text.trim() || text.codePointCount(0, text.length) > 1000) return false
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                if ((Character.isISOControl(cp) && cp != '\n'.code) || Character.getType(cp) == Character.FORMAT.toInt() ||
                    Character.getType(cp) == Character.SURROGATE.toInt()) return false
                i += Character.charCount(cp)
            }
            return true
        }
    }
}
