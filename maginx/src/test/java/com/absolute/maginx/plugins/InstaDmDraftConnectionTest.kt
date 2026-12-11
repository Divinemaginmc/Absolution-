package com.absolute.maginx.plugins

import org.junit.Assert.*
import org.junit.Test

/** App-side bridge with a fake session and fake core; no network or real messages. */
class InstaDmDraftConnectionTest {
    private val cookie = """{"sessionid":"fake","csrftoken":"fake","ds_user_id":"1"}"""
    private val viewer = """{"viewer":{"ig_id":"1","username":"owner"}}"""
    private val direct = """{"thread":{"id":"thread.9","is_group":false,"participants":[{"ig_id":"2","username":"friend"}]}}"""
    private val group = """{"thread":{"id":"thread.9","is_group":true,"participants":[{"ig_id":"2","username":"friend"},{"ig_id":"3","username":"other"}]}}"""
    private class Session(private val cookie: String) : InstaDmSessionAccess {
        var rev = "rev"
        override fun snapshot() = InstaDmSessionSnapshot(rev, cookie)
        override fun isCurrent(revision: String) = revision == rev
        override fun replaceIfCurrent(revision: String, cookies: String) = false
    }
    private class FakeCore(var mailbox: String, var thread: String) : InstaDmCoreClient {
        var calls = 0; var closes = 0; var sends = 0
        var result = """{"thread_id":"thread.9","text":"hello","offline_threading_id":"123","message_id":"456"}"""
        var fails = false
        override fun request(method: String, vararg args: Any): String { calls++; return if (method == "mailboxJSON") mailbox else thread }
        override fun exportCookies(): String = error("unused")
        override fun close() { closes++ }
        override fun sendTextOnce(threadId: String, text: String): String { sends++; if (fails) error("unknown fake failure"); return result }
    }
    @Test fun directDraftThenApprovedSendOnceThroughPrivateBridge() {
        val sessions = Session(cookie); val fake = FakeCore(viewer, direct)
        val connection = InstaDmDraftConnection(sessions, { true }) { fake }
        val candidate = connection.prepare("thread.9", "hello")!!
        val gate = InstaDmDraftApproval({ 0 })
        val review = gate.stage("chat", "review", candidate.revision, candidate.target, candidate.text)!!
        assertEquals(0, fake.sends)
        assertEquals(InstaDmDraftApproval.Result.Accepted, gate.approve("chat", "review", review.id, InstaDmDraftApproval.display(review), "OK", false, connection.preflight(review.sessionRevision)))
        assertEquals(1, fake.sends)
        assertEquals(InstaDmDraftApproval.Result.NoDraft, gate.approve("chat", "review", review.id, InstaDmDraftApproval.display(review), "OK", false, connection.preflight(review.sessionRevision)))
        assertEquals(1, fake.sends)
    }
    @Test fun cannotDraftUnverifiedGroupOrUnrelatedAccount() {
        val session = Session(cookie); val fake = FakeCore(viewer, group)
        val connection = InstaDmDraftConnection(session, { true }) { fake }
        assertNull(connection.prepare("thread.9", "hello"))
        fake.thread = direct; fake.mailbox = viewer.replace("\"1\"", "\"99\"")
        assertNull(connection.prepare("thread.9", "hello")); assertEquals(0, fake.sends)
    }
    @Test fun recipientOrSessionChangesAfterPreviewFailBeforeSending() {
        val sessions = Session(cookie); val fake = FakeCore(viewer, direct)
        val connection = InstaDmDraftConnection(sessions, { true }) { fake }
        val gate = InstaDmDraftApproval({ 0 })
        val candidate = connection.prepare("thread.9", "hello")!!
        val draft = gate.stage("chat", "review", candidate.revision, candidate.target, candidate.text)!!
        fake.thread = direct.replace("friend", "stranger")
        assertEquals(InstaDmDraftApproval.Result.NotSent, gate.approve("chat", "review", draft.id, InstaDmDraftApproval.display(draft), "OK", false, connection.preflight(draft.sessionRevision)))
        assertEquals(0, fake.sends)
        fake.thread = direct
        val draft2 = gate.stage("chat", "review2", candidate.revision, candidate.target, candidate.text)!!
        sessions.rev = "changed"
        assertEquals(InstaDmDraftApproval.Result.NotSent, gate.approve("chat", "review2", draft2.id, InstaDmDraftApproval.display(draft2), "OK", false, connection.preflight(draft2.sessionRevision)))
        assertEquals(0, fake.sends)
    }
    @Test fun malformedOrFailedSendIsUnknownAndNotRetried() {
        for (fail in listOf(true, false)) {
            val sessions = Session(cookie); val fake = FakeCore(viewer, direct).apply { fails = fail; if (!fail) result = "{}" }
            val connection = InstaDmDraftConnection(sessions, { true }) { fake }
            val candidate = connection.prepare("thread.9", "hello")!!
            val gate = InstaDmDraftApproval({ 0 })
            val draft = gate.stage("chat", "review", candidate.revision, candidate.target, candidate.text)!!
            assertEquals(InstaDmDraftApproval.Result.Unknown, gate.approve("chat", "review", draft.id, InstaDmDraftApproval.display(draft), "OK", false, connection.preflight(draft.sessionRevision)))
            assertEquals(InstaDmDraftApproval.Result.NoDraft, gate.approve("chat", "review", draft.id, InstaDmDraftApproval.display(draft), "OK", false, connection.preflight(draft.sessionRevision)))
            assertEquals(1, fake.sends)
        }
    }
}
