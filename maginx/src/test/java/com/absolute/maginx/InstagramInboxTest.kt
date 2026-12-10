package com.absolute.maginx

import com.absolute.maginx.ai.InstagramInbox
import com.absolute.maginx.ai.Risk
import com.absolute.maginx.ai.Skills
import com.absolute.maginx.plugins.ExposedTool
import com.absolute.maginx.plugins.PluginDef
import com.absolute.maginx.plugins.ToolDef
import org.junit.Assert.*
import org.junit.Test

class InstagramInboxTest {
    private fun tool(name: String, url: String = "https://mcp.zernio.com/mcp", readOnly: Boolean = false) =
        ExposedTool("zernio__$name", PluginDef(id = "zernio", name = "Zernio", description = "", kind = "mcp", url = url),
            ToolDef(name, "", readOnly = readOnly))

    @Test fun builtInSkillIsEnabledAndMatchesInstagramAndDmRequests() {
        val s = Skills.byId("instagram_inbox")!!
        assertTrue(s.defaultOn)
        assertTrue(s.applies("auto", "DM this to fragsspeed"))
        assertTrue(s.applies("auto", "On Instagram, describe him based on our messages"))
        assertTrue(s.instruction.contains("exact recipient and exact text"))
        assertTrue(s.instruction.contains("never claim it is ready", ignoreCase = true))
    }

    @Test fun onlyKnownZernioReadsSkipConfirmation() {
        assertFalse(Risk.sensitive(tool("messages_list_inbox_conversations")))
        assertFalse(Risk.sensitive(tool("messages_get_inbox_conversation_messages")))
        assertTrue(Risk.sensitive(tool("messages_send_inbox_message")))
        assertTrue(Risk.sensitive(tool("messages_send_inbox_message", readOnly = true)))
        assertTrue(Risk.sensitive(tool("messages_send_inbox_message", "https://mcp.zernio.com.evil.example/mcp")))
        assertFalse(InstagramInbox.isRead(tool("messages_list_inbox_conversations", "http://mcp.zernio.com/mcp")))
        assertFalse(InstagramInbox.isSend(tool("messages_send_inbox_message", "https://mcp.zernio.com@evil.example/mcp")))
    }
}
