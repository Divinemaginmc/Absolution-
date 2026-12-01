package com.example

import com.example.ai.magin.MaginEmotion
import com.example.chat.ChatMessage
import com.example.chat.MessageStatus
import com.example.ui.chat.MaginInstinct
import com.example.ui.chat.RefereeEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaginTurbo2Test {

    private var clock = 1_800_000_000_000L
    private fun msg(id: String, sender: String, text: String) = ChatMessage(
        id = id,
        conversationId = "c",
        senderId = sender,
        senderName = sender,
        text = text,
        timestampMillis = clock.also { clock += 5_000L },
        status = MessageStatus.SENT,
        outgoing = false
    )

    @Test
    fun `one person saying cool is never a COOL verdict`() {
        val a = msg("m1", "alice", "that's so cool 😎")
        val hit = MaginInstinct.detect(a, listOf(a))
        assertNotEquals(RefereeEvent.COOL_VIBE, hit?.event)
        // Same person repeating it still isn't agreement.
        val a2 = msg("m2", "alice", "cool cool cool")
        assertEquals(0, MaginInstinct.coolConsensus(a2, listOf(a, a2)))
    }

    @Test
    fun `two different people agreeing reaches cool consensus`() {
        val a = msg("m1", "alice", "this beat is cool")
        val filler = msg("m2", "carol", "what time is practice")
        val b = msg("m3", "bob", "yeah so cool")
        val chat = listOf(a, filler, b)
        assertEquals(2, MaginInstinct.coolConsensus(b, chat))
        assertTrue(MaginInstinct.hasCoolConsensus("m3", chat))
        // A third person joining makes it a squad.
        val c = msg("m4", "carol", "ok that's cool")
        assertEquals(3, MaginInstinct.coolConsensus(c, chat + c))
    }

    @Test
    fun `emotions react like a human and drive savage vs soft`() {
        MaginEmotion.reset()
        val calm = MaginEmotion.currentSnapshot().savage
        repeat(3) { MaginEmotion.appraise("you're a useless bot, gemini is better than you", aboutMagin = true) }
        val angry = MaginEmotion.currentSnapshot()
        assertTrue("insults should push it savage", angry.savage > calm)
        assertTrue(angry.levels.getValue(MaginEmotion.Emotion.ANGER) > MaginEmotion.Emotion.ANGER.baseline)

        MaginEmotion.reset()
        repeat(3) { MaginEmotion.appraise("i'm so sad and lonely today, bad day", aboutMagin = true) }
        val soft = MaginEmotion.currentSnapshot()
        assertTrue("someone hurting should bring out the soft side", soft.savage < calm)
        assertTrue(MaginEmotion.promptBlock().startsWith("[EMOTIONAL STATE]"))
        MaginEmotion.reset()
    }
}
