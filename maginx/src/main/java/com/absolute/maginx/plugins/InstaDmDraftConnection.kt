package com.absolute.maginx.plugins

import org.json.JSONObject

/** Private app-only bridge. Never registered as an agent tool; only the approval gate calls sendOnce. */
internal class InstaDmDraftConnection(
    private val sessions: InstaDmSessionAccess,
    private val enabledNow: () -> Boolean,
    private val newClient: (String) -> InstaDmCoreClient = { InstaDmReflectionClient(it) }
) {
    internal data class Candidate(val revision: String, val target: InstaDmTargetParser.Target, val text: String)

    /** Resolve the exact short thread ID against fresh upstream data; never trust model-provided recipient names. */
    fun prepare(threadId: String, text: String): Candidate? {
        if (!enabledNow() || !InstaDmDraftApproval.reviewable(text)) return null
        val snapshot = sessions.snapshot()
        val cookies = snapshot.cookies ?: return null
        val account = InstaDmCookies.accountId(cookies) ?: return null
        val target = resolve(cookies, account, threadId) ?: return null
        // Upstream does not expose evidence that its group participant list is complete.
        // Do not offer a group send until that has been established.
        if (target.group || !enabledNow() || !sessions.isCurrent(snapshot.revision)) return null
        return Candidate(snapshot.revision, target, text)
    }

    fun preflight(expectedRevision: String): InstaDmDraftApproval.Preflight = object : InstaDmDraftApproval.Preflight {
        override fun enabled(): Boolean = enabledNow()
        override fun sessionRevision(): String? = sessions.snapshot().takeIf { it.cookies != null }?.revision
        override fun resolve(target: InstaDmTargetParser.Target): InstaDmTargetParser.Target? {
            if (target.group || !enabledNow()) return null
            val snapshot = sessions.snapshot()
            val cookies = snapshot.cookies ?: return null
            val account = InstaDmCookies.accountId(cookies) ?: return null
            val resolved = resolve(cookies, account, target.threadId)
            return if (enabledNow() && sessions.isCurrent(snapshot.revision)) resolved else null
        }
        override fun sendOnce(target: InstaDmTargetParser.Target, exactText: String): Boolean {
            if (target.group || !enabledNow()) return false
            val snapshot = sessions.snapshot()
            val cookies = snapshot.cookies ?: return false
            if (snapshot.revision != expectedRevision || InstaDmCookies.accountId(cookies) != target.accountId || !InstaDmDraftApproval.reviewable(exactText)) return false
            val client = newClient(cookies)
            try {
                if (!enabledNow() || !sessions.isCurrent(snapshot.revision)) return false
                // No retry. Once invoked, any exception or malformed result has an unknown outcome.
                val result = JSONObject(client.sendTextOnce(target.threadId, exactText))
                return result.optString("thread_id") == target.threadId && result.optString("text") == exactText &&
                    result.optString("offline_threading_id").isNotBlank() &&
                    (result.optString("message_id").isNotBlank() || result.optString("id").isNotBlank())
            } finally { runCatching { client.close() } }
        }
    }

    private fun resolve(cookies: String, account: String, threadId: String): InstaDmTargetParser.Target? {
        val client = newClient(cookies)
        return try {
            val mailbox = client.request("mailboxJSON", 1, 30)
            val detail = client.request("threadJSON", threadId, 1, "", 30)
            InstaDmTargetParser.parse(account, threadId, mailbox, detail)
        } finally { runCatching { client.close() } }
    }
}
