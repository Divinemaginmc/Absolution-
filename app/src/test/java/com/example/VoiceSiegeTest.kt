package com.example

import com.example.ai.brains.MobBrainRouter
import com.example.chat.ChatMessage
import com.example.chat.MessageStatus
import com.example.siege.SiegeEngine
import com.example.voice.EdgeTtsDrm
import com.example.voice.VoiceCharacter
import com.example.voice.VoiceText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSiegeTest {

    @Test
    fun `Sec-MS-GEC token matches the edge-tts reference vectors`() {
        assertEquals(
            "4B0D0DCCC7F35A12-7CF1CEE4534773072A530083E501181682833222D1A9AF9224FA5108619CB75E",
            EdgeTtsDrm.token(1764600000.0)
        )
        assertEquals(
            "2D62557F1142BC5D-FD9C30C68FF194A5EE6B45FEFC5E2BA1D1239F88A90569AB55CFFFAA7799F40E",
            EdgeTtsDrm.token(2000000000.0)
        )
        assertEquals(
            "0919602B5750900A-EC9DD394F23CB5635CF62A0E8E24136DCD32B26D10C543B10082E482D7516397",
            EdgeTtsDrm.token(1700000123.0)
        )
    }

    @Test
    fun `voice text strips emoji markdown and actions and says MAGIN as May-jin`() {
        val out = VoiceText.clean("**MAGIN** fr 💀🔥 [ACTION: dance] idk")
        assertFalse(out.contains("💀"))
        assertFalse(out.contains("*"))
        assertFalse(out.contains("ACTION"))
        assertTrue(out.contains("for real"))
        assertTrue(out.contains("I don't know"))
        assertFalse(out.contains("MAGIN"))
    }

    @Test
    fun `twelve brains with unique ranks`() {
        val ranks = MobBrainRouter.brains.map { it.ch.rank }.sorted()
        assertEquals((1..12).toList(), ranks)
        assertEquals(VoiceCharacter.entries.size, MobBrainRouter.brains.size)
        assertEquals(1, MobBrainRouter.brain(VoiceCharacter.MAGIN_X).ch.rank)
        assertEquals(MobBrainRouter.Kind.NVIDIA, MobBrainRouter.brain(VoiceCharacter.MAGIN_X).routes.first().kind)
    }

    @Test
    fun `brain output is tidied into one clean spoken line`() {
        val t = MobBrainRouter.tidy("<think>plan</think>Herobrine: \"Kneel, mortals.\" (lightning) The storm is mine. Extra sentence here.")
        assertEquals("Kneel, mortals. The storm is mine.", t)
    }

    private fun msg(id: String, sender: String, text: String) = ChatMessage(
        id = id, conversationId = "c", senderId = sender, senderName = sender, text = text,
        timestampMillis = 1_800_000_000_000L, status = MessageStatus.SENT, outgoing = false
    )

    @Test
    fun `grades follow the damage table`() {
        assertEquals(SiegeEngine.Grade.CAP, SiegeEngine.grade(msg("1", "a", "trust me I bench 300"), emptyList(), null))
        assertEquals(SiegeEngine.Grade.MID, SiegeEngine.grade(msg("2", "a", "going to the shop"), emptyList(), null))
        assertEquals(SiegeEngine.Grade.COOL, SiegeEngine.grade(msg("3", "a", "lmao"), emptyList(), null))
        assertEquals(SiegeEngine.Grade.REAL, SiegeEngine.grade(msg("4", "a", "skill issue"), emptyList(), null))
        assertEquals(10, SiegeEngine.Grade.MID.dmg)
        assertEquals(200, SiegeEngine.Grade.GODLIKE.dmg)
    }

    @Test
    fun `social EQ flags awkward and serious moments`() {
        assertTrue(SiegeEngine.isAwkward("that's awkward", emptyList()))
        assertTrue(SiegeEngine.isAwkward("my grandma is in the hospital", emptyList()))
        assertFalse(SiegeEngine.isAwkward("let's gooo that was insane", emptyList()))
    }
}
