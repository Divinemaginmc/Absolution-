package com.absolute.maginx

import com.absolute.maginx.ai.ActiveChat
import com.absolute.maginx.data.ChatMsg
import com.absolute.maginx.data.ToolUse
import org.junit.Assert.*
import org.junit.Test

class ActiveChatTest {
    private fun msg(id: String, role: String = "user", text: String = id, tools: List<ToolUse> = emptyList(),
                    pending: Boolean = false, error: Boolean = false) =
        ChatMsg(id = id, role = role, text = text, time = 0L, tools = tools, pending = pending, error = error)
    private fun use(plugin: String = "Zernio", tool: String = "inbox_list", ok: Boolean = true, ms: Long = 10) =
        ToolUse(plugin, "", tool, "private args", "private token or message", ok, ms)

    @Test fun activeChatKeepsBeginningAndRecentTurnsInOrder() {
        val messages = (0..50).map { msg("$it") } + msg("pending", "assistant", pending = true)
        val kept = ActiveChat.history(messages, "pending")
        assertEquals(40, kept.size)
        assertEquals(listOf("0", "1", "13"), kept.take(3).map { it.id })
        assertEquals("50", kept.last().id)
        assertFalse(kept.any { it.id == "pending" })
    }

    @Test fun historyKeepsMeaningfulErrorsButNotBlankErrorsOrPending() {
        val messages = listOf(msg("a"), msg("failure", "assistant", "Could not send", error = true),
            msg("blank", "assistant", "", error = true), msg("pending", "assistant", "partial", pending = true))
        assertEquals(listOf("a", "failure"), ActiveChat.history(messages, "other").map { it.id })
    }

    @Test fun currentMessagingIntentOrRecentPluginEnablesTools() {
        val previous = listOf(msg("result", "assistant", tools = listOf(use())))
        assertTrue(ActiveChat.needsMessagingTools("Send this message to person: hello", previous))
        assertTrue(ActiveChat.needsMessagingTools("send an Instagram DM to person", emptyList()))
        assertTrue(ActiveChat.needsMessagingTools("DM this to fragsspeed: hello", emptyList()))
        assertTrue(ActiveChat.needsMessagingTools("On Instagram, how do I know fragsspeed? Describe him", emptyList()))
        assertTrue(ActiveChat.needsMessagingTools("describe him based on our messages", previous))
        assertTrue(ActiveChat.needsMessagingTools("Draft a reply", previous))
        assertTrue(ActiveChat.needsMessagingTools("Draft an Instagram message to friend", emptyList()))
        assertTrue(ActiveChat.needsMessagingTools("Draft a reply using InstaDM", emptyList()))
        assertFalse(ActiveChat.needsMessagingTools("Draft a reply", emptyList()))
        assertFalse(ActiveChat.needsMessagingTools("describe him based on our messages", emptyList()))
        assertFalse(ActiveChat.needsMessagingTools("hello", previous))
        assertFalse(ActiveChat.needsMessagingTools("send this message to person", emptyList()))
        assertFalse(ActiveChat.needsMessagingTools("send this message to person", listOf(msg("x", "assistant", tools = listOf(use(ms = -1))))))
    }

    @Test fun shortApprovalOnlyRoutesWhenRecentInboxAndPriorReplyQuestionMatch() {
        val prior = listOf(msg("read", "assistant", tools = listOf(use())), msg("draft", "assistant", "Reply: Hello! Should I send it?"))
        assertTrue(ActiveChat.needsMessagingTools("OK", prior))
        assertTrue(ActiveChat.suppressAutomaticSearch("OK", prior))
        assertFalse(ActiveChat.needsMessagingTools("OK", listOf(msg("draft", "assistant", "Reply: Hello! Should I send it?"))))
        assertFalse(ActiveChat.needsMessagingTools("OK", prior + msg("other", "assistant", "Want me to show another recipe?")))
    }

    @Test fun inboxReadsDoNotImplyPhoneTapping() {
        assertFalse(ActiveChat.explicitlyRequestsPhoneControl("Check my Instagram DMs"))
        assertTrue(ActiveChat.explicitlyRequestsPhoneControl("Open Instagram and check my DMs"))
        assertTrue(ActiveChat.explicitlyRequestsPhoneControl("Read my phone screen"))
    }

    @Test fun privateSendingDoesNotBecomeAutomaticWebSearch() {
        assertTrue(ActiveChat.suppressAutomaticSearch("Send this message to person: private text"))
        assertTrue(ActiveChat.suppressAutomaticSearch("use Zernio to Send this message to person: private text"))
        assertTrue(ActiveChat.suppressAutomaticSearch("Please email them a private note"))
        assertTrue(ActiveChat.suppressAutomaticSearch("On Instagram, how do I know fragsspeed? Describe him"))
        assertFalse(ActiveChat.suppressAutomaticSearch("Search the web for how to send Instagram messages"))
        assertFalse(ActiveChat.suppressAutomaticSearch("How can I send an Instagram message?"))
    }

    @Test fun evidenceDoesNotExposeToolArgumentsOrResults() {
        val evidence = ActiveChat.toolEvidence(msg("result", "assistant", tools = listOf(use(), use(tool = "thread_send", ok = false))))
        assertTrue(evidence.contains("Zernio / inbox_list: returned without error"))
        assertTrue(evidence.contains("Zernio / thread_send: failed or declined"))
        assertTrue(evidence.contains("does not prove"))
        assertFalse(evidence.contains("private"))
        assertEquals("", ActiveChat.toolEvidence(msg("running", "assistant", tools = listOf(use(ms = -1)))))
    }
}
