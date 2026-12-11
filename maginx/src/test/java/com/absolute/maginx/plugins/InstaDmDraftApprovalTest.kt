package com.absolute.maginx.plugins

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** No network, credentials, Instagram account, or real sends. */
class InstaDmDraftApprovalTest {
    private val mailbox = """{"viewer":{"ig_id":"1","username":"owner"}}"""
    private val direct = """{"thread":{"id":"thread.9","is_group":false,"participants":[{"ig_id":"1","username":"owner","is_viewer":true},{"ig_id":"2","username":"friend"}]}}"""
    private val group = """{"thread":{"id":"thread.9","is_group":true,"participants":[{"ig_id":"1","username":"owner","is_viewer":true},{"ig_id":"2","username":"friend"},{"ig_id":"3","username":"other"}]}}"""
    private fun target() = InstaDmTargetParser.parse("1", "thread.9", mailbox, direct)!!
    private class Backend(var target: InstaDmTargetParser.Target, var revision: String = "rev", var on: Boolean = true) : InstaDmDraftApproval.Preflight {
        var sends = 0
        var message: String? = null
        var crash = false
        var accepted = true
        var beforeResolve: () -> Unit = {}
        override fun enabled() = on
        override fun sessionRevision() = revision
        override fun resolve(target: InstaDmTargetParser.Target): InstaDmTargetParser.Target { beforeResolve(); return this.target }
        override fun sendOnce(target: InstaDmTargetParser.Target, exactText: String): Boolean {
            sends++; message = exactText
            if (crash) error("fake timeout, uncertain outcome")
            return accepted
        }
    }

    @Test fun parserRequiresRealAccountExactThreadAndUnambiguousRecipients() {
        val t = target()
        assertEquals("owner", t.accountUsername); assertEquals("friend", t.recipients.single().username)
        assertNull(InstaDmTargetParser.parse("99", "thread.9", mailbox, direct))
        assertNull(InstaDmTargetParser.parse("1", "thread.10", mailbox, direct))
        assertNull(InstaDmTargetParser.parse("1", "thread.9", mailbox, direct.replace("\"username\":\"friend\"", "\"username\":\"\"")))
        assertNull(InstaDmTargetParser.parse("1", "thread.9", mailbox, direct.replace("\"is_group\":false,", "")))
        assertNull(InstaDmTargetParser.parse("1", "thread.9", mailbox, direct.replace("\"is_group\":false", "\"is_group\":true")))
        assertNull(InstaDmTargetParser.parse("1", "thread.9", mailbox, group.replace("\"ig_id\":\"3\"", "\"ig_id\":\"2\"")))
        assertEquals(listOf("friend", "other"), InstaDmTargetParser.parse("1", "thread.9", mailbox, group)!!.recipients.map { it.username })
    }
    @Test fun exactSingleUseApprovalWithNoAdditionalDialog() {
        val gate = InstaDmDraftApproval({ 1000 })
        val backend = Backend(target())
        val draft = gate.stage("chat-a", "preview-1", "rev", target(), "Hello friend!\nHow are you?")!!
        assertEquals(InstaDmDraftApproval.Result.Accepted, gate.approve("chat-a", "preview-1", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend))
        assertEquals("Hello friend!\nHow are you?", backend.message)
        assertEquals(InstaDmDraftApproval.Result.NoDraft, gate.approve("chat-a", "preview-1", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend))
        assertEquals(1, backend.sends)
    }
    @Test fun chatPreviewAttachmentTextAndTimeMismatchesFailClosed() {
        var now = 0L
        val gate = InstaDmDraftApproval({ now }, 500)
        val backend = Backend(target())
        fun make() = gate.stage("chat-a", "preview-1", "rev", target(), "hello")!!
        var d = make()
        assertEquals(InstaDmDraftApproval.Result.NoDraft, gate.approve("chat-b", "preview-1", d.id, InstaDmDraftApproval.display(d), "OK", false, backend))
        assertEquals(InstaDmDraftApproval.Result.Rejected, gate.approve("chat-a", "changed", d.id, InstaDmDraftApproval.display(d), "OK", false, backend))
        d = make(); assertEquals(InstaDmDraftApproval.Result.Rejected, gate.approve("chat-a", "preview-1", d.id, InstaDmDraftApproval.display(d), "OK but change it", false, backend))
        d = make(); assertEquals(InstaDmDraftApproval.Result.Rejected, gate.approve("chat-a", "preview-1", d.id, InstaDmDraftApproval.display(d), "OK", true, backend))
        d = make(); assertEquals(InstaDmDraftApproval.Result.Rejected, gate.approve("chat-a", "preview-1", "other", InstaDmDraftApproval.display(d), "OK", false, backend))
        d = make(); assertEquals(InstaDmDraftApproval.Result.Rejected, gate.approve("chat-a", "preview-1", d.id, "edited preview", "OK", false, backend))
        d = make(); now = 500; assertEquals(InstaDmDraftApproval.Result.Rejected, gate.approve("chat-a", "preview-1", d.id, InstaDmDraftApproval.display(d), "OK", false, backend))
        assertEquals(0, backend.sends)
    }
    @Test fun replacementAccountRecipientOrDisabledPluginPreventSending() {
        for (mutation in listOf<(Backend) -> Unit>(
            { it.on = false }, { it.revision = "new-account" },
            { it.target = it.target.copy(threadId = "different") },
            { it.target = it.target.copy(recipients = listOf(InstaDmTargetParser.Person("3", "other"))) },
            { it.beforeResolve = { it.on = false } },
            { it.beforeResolve = { it.revision = "rotated" } }
        )) {
            val gate = InstaDmDraftApproval({ 0 })
            val backend = Backend(target()); mutation(backend)
            val draft = gate.stage("chat", "preview", "rev", target(), "hi")!!
            assertEquals(InstaDmDraftApproval.Result.NotSent, gate.approve("chat", "preview", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend))
            assertEquals(0, backend.sends)
        }
    }
    @Test fun uncertainOutcomeNeverRetriesEvenIfApprovedAgain() {
        val gate = InstaDmDraftApproval({ 0 })
        val backend = Backend(target()).apply { crash = true }
        val draft = gate.stage("chat", "preview", "rev", target(), "hi")!!
        assertEquals(InstaDmDraftApproval.Result.Unknown, gate.approve("chat", "preview", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend))
        assertEquals(InstaDmDraftApproval.Result.NoDraft, gate.approve("chat", "preview", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend))
        assertEquals(1, backend.sends)
    }
    @Test fun expiryDuringPreflightAndIndeterminateResponseNeverSendAgain() {
        var now = 0L
        val gate = InstaDmDraftApproval({ now }, 100)
        val backend = Backend(target()).apply { beforeResolve = { now = 100 } }
        val d = gate.stage("chat", "preview", "rev", target(), "hi")!!
        assertEquals(InstaDmDraftApproval.Result.NotSent, gate.approve("chat", "preview", d.id, InstaDmDraftApproval.display(d), "OK", false, backend))
        assertEquals(0, backend.sends)
        now = 0; backend.beforeResolve = {}; backend.accepted = false
        val next = gate.stage("chat", "preview-2", "rev", target(), "hi")!!
        assertEquals(InstaDmDraftApproval.Result.Unknown, gate.approve("chat", "preview-2", next.id, InstaDmDraftApproval.display(next), "OK", false, backend))
        assertEquals(InstaDmDraftApproval.Result.NoDraft, gate.approve("chat", "preview-2", next.id, InstaDmDraftApproval.display(next), "OK", false, backend))
        assertEquals(1, backend.sends)
    }
    @Test fun recipientListIsCopiedBeforeApproval() {
        val people = mutableListOf(InstaDmTargetParser.Person("2", "friend"))
        val mutableTarget = target().copy(recipients = people)
        val gate = InstaDmDraftApproval({ 0 })
        val draft = gate.stage("chat", "preview", "rev", mutableTarget, "hi")!!
        people[0] = InstaDmTargetParser.Person("3", "other")
        assertEquals("friend", draft.target.recipients.single().username)
        val backend = Backend(mutableTarget)
        assertEquals(InstaDmDraftApproval.Result.NotSent, gate.approve("chat", "preview", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend))
        assertEquals(0, backend.sends)
    }

    @Test fun concurrentApprovalsCanConsumeOnlyOnce() {
        val gate = InstaDmDraftApproval({ 0 })
        val calls = AtomicInteger()
        val backend = object : InstaDmDraftApproval.Preflight {
            override fun enabled() = true
            override fun sessionRevision() = "rev"
            override fun resolve(target: InstaDmTargetParser.Target) = target
            override fun sendOnce(target: InstaDmTargetParser.Target, exactText: String): Boolean { calls.incrementAndGet(); return true }
        }
        val draft = gate.stage("chat", "preview", "rev", target(), "hi")!!
        val start = CountDownLatch(1); val done = CountDownLatch(20)
        repeat(20) { thread { try { start.await(); gate.approve("chat", "preview", draft.id, InstaDmDraftApproval.display(draft), "OK", false, backend) } finally { done.countDown() } } }
        start.countDown(); assertTrue(done.await(10, TimeUnit.SECONDS)); assertEquals(1, calls.get())
    }
    @Test fun cannotSilentlyReplaceDraftOrReviewInvisibleControls() {
        val gate = InstaDmDraftApproval({ 0 })
        assertNotNull(gate.stage("chat", "preview", "rev", target(), "first"))
        assertNull(gate.stage("chat", "preview-2", "rev", target(), "second"))
        gate.cancel("chat")
        for (bad in listOf("", " whitespace ", "x\u202ey", "x\u0000y", "x".repeat(1001)))
            assertNull(gate.stage("chat", "preview", "rev", target(), bad))
        assertNotNull(gate.stage("chat", "preview", "rev", target(), "plain text"))
    }
}
