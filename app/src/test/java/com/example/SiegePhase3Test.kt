package com.example

import com.example.siege.Lines
import com.example.siege.SiegeDirector
import com.example.siege.SiegeDirector.Ev
import com.example.siege.SiegeDirector.Event
import com.example.siege.SiegeLineBank
import com.example.siege.SiegeMath
import com.example.siege.SiegePrefs
import com.example.voice.VoiceCharacter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiegePhase3Test {

    private val always = { 0f }   // every chance succeeds
    private val never = { 1f }    // every chance fails

    private fun plan(
        events: List<Event>, mem: SiegeDirector.Memory, now: Long,
        intensity: Int = SiegePrefs.HIGH, sk: Boolean = false, dr: Boolean = false,
        savage: Float = 0.6f, roll: () -> Float = never
    ) = SiegeDirector.plan(events, mem, now, intensity, sk, dr, savage, roll)

    @Test
    fun `highest priority event wins the beat`() {
        val cues = plan(listOf(
            Event(Ev.HIT, target = "herobrine", text = "ok", sender = "A", dmg = 40),
            Event(Ev.ULTIMATE, sender = "A", dmg = 250)
        ), SiegeDirector.Memory(), 100_000L)
        assertEquals(VoiceCharacter.MAGIN_X, cues.first().ch)
        assertEquals(Lines.ULTIMATE, cues.first().bank)
    }

    @Test
    fun `banter chain - the hurt villain answers MAGIN-X's hype`() {
        val cues = plan(listOf(Event(Ev.GODLIKE, target = "herobrine", text = "legendary", sender = "A", dmg = 200)),
            SiegeDirector.Memory(), 100_000L, roll = always)
        assertEquals(2, cues.size)
        assertEquals(VoiceCharacter.MAGIN_X, cues[0].ch)
        assertEquals(VoiceCharacter.HEROBRINE, cues[1].ch)
        assertTrue(cues[1].reply)
        assertFalse(cues[0].reply)
    }

    @Test
    fun `villain line is answered by the Twin for attacks`() {
        val cues = plan(listOf(Event(Ev.ATTACK, actor = "e303", text = "hi", sender = "B")),
            SiegeDirector.Memory(), 100_000L, roll = always)
        assertEquals(VoiceCharacter.ENTITY_303, cues[0].ch)
        assertEquals(VoiceCharacter.TWIN, cues[1].ch)
        assertEquals(SiegeLineBank.twinBack, cues[1].bank)
    }

    @Test
    fun `per-character cooldowns stop the same voice repeating`() {
        val mem = SiegeDirector.Memory()
        val ev = listOf(Event(Ev.GODLIKE, target = "herobrine", text = "legendary", sender = "A", dmg = 200))
        val first = plan(ev, mem, 100_000L, roll = always)
        assertEquals(2, first.size) // MAGIN + Herobrine reply (no room for the echo)
        val second = plan(ev, mem, 105_000L, roll = always)
        // MAGIN-X (10 s) and Herobrine (12 s) are cooling down → only the Twin echo fits.
        assertEquals(1, second.size)
        assertEquals(VoiceCharacter.TWIN, second[0].ch)
        assertEquals(SiegeLineBank.echo, second[0].bank)
        val third = plan(ev, mem, 116_000L, roll = always)
        assertEquals(VoiceCharacter.MAGIN_X, third.first().ch)
    }

    @Test
    fun `lines per minute budget follows the intensity slider`() {
        assertEquals(9, SiegeDirector.budgetPerMinute(SiegePrefs.HIGH))
        assertEquals(6, SiegeDirector.budgetPerMinute(SiegePrefs.MEDIUM))
        assertEquals(3, SiegeDirector.budgetPerMinute(SiegePrefs.LOW))
        assertEquals(0, SiegeDirector.budgetPerMinute(SiegePrefs.OFF))
        val mem = SiegeDirector.Memory()
        val kinds = listOf(
            Event(Ev.ABILITY, actor = "golem", target = "herobrine", dmg = 50),
            Event(Ev.ABILITY, actor = "warden", target = "e303", dmg = 60),
            Event(Ev.ABILITY, actor = "allay", target = "herobrine"),
            Event(Ev.ABILITY, actor = "villager", target = "herobrine"),
            Event(Ev.ABILITY, actor = "creeper", target = "e303", dmg = 40),
            Event(Ev.ABILITY, actor = "shades", target = "e303")
        )
        var total = 0
        kinds.forEachIndexed { i, e -> total += plan(listOf(e), mem, 100_000L + i * 5_000L, SiegePrefs.LOW, roll = always).size }
        assertEquals(3, total)
        // A minute later the budget refills.
        assertTrue(plan(listOf(kinds[0]), mem, 200_000L, SiegePrefs.LOW).isNotEmpty())
    }

    @Test
    fun `intensity off means a silent director`() {
        assertTrue(plan(listOf(Event(Ev.ULTIMATE, dmg = 250)), SiegeDirector.Memory(), 1L, SiegePrefs.OFF, sk = true).isEmpty())
    }

    @Test
    fun `ghost whispers come every six beats from the fallen hero`() {
        val mem = SiegeDirector.Memory()
        val ghostBeats = (1..13).filter { b -> plan(emptyList(), mem, b * 60_000L, sk = true).any { it.ghost } }
        assertEquals(listOf(1, 7, 13), ghostBeats)
        val dr = plan(emptyList(), SiegeDirector.Memory(), 60_000L, dr = true)
        assertEquals(VoiceCharacter.DRAGON, dr.single().ch)
        assertTrue(dr.single().ghost)
        assertTrue(plan(emptyList(), SiegeDirector.Memory(), 60_000L).isEmpty()) // nobody dead → no ghosts
    }

    @Test
    fun `twin echo needs a strong message and respects its gap`() {
        val mem = SiegeDirector.Memory()
        val half = { 0.5f } // below the 60 % echo chance, above the chain chance at savage 0
        val a = plan(listOf(Event(Ev.HIT, target = "herobrine", text = "you fold like a lawn chair", sender = "A", dmg = 90)), mem, 100_000L, savage = 0f, roll = half)
        assertEquals(listOf(VoiceCharacter.HEROBRINE, VoiceCharacter.TWIN), a.map { it.ch })
        val b = plan(listOf(Event(Ev.HIT, target = "e303", text = "another banger message", sender = "A", dmg = 90)), mem, 110_000L, savage = 0f, roll = half)
        assertEquals(listOf(VoiceCharacter.ENTITY_303), b.map { it.ch }) // echo still on its 25 s gap
        val weak = plan(listOf(Event(Ev.HIT, target = "e303", text = "meh", sender = "A", dmg = 40)), SiegeDirector.Memory(), 100_000L, savage = 0f, roll = half)
        assertFalse(weak.any { it.bank == SiegeLineBank.echo })
    }

    @Test
    fun `storm armour halves damage and pattern gap tracks the mood`() {
        assertEquals(45, SiegeMath.armor(90, true))
        assertEquals(90, SiegeMath.armor(90, false))
        assertEquals(1, SiegeMath.armor(1, true))
        assertEquals(0, SiegeMath.armor(0, true))
        assertEquals(5, SiegeMath.patternGap(0.8f))
        assertEquals(7, SiegeMath.patternGap(0.5f))
        assertEquals(9, SiegeMath.patternGap(0.1f))
    }

    @Test
    fun `offline line banks are big and fit the one-line format`() {
        val banks = listOf(SiegeLineBank.teamHb, SiegeLineBank.armorHb, SiegeLineBank.doubleE3, SiegeLineBank.wallHold,
            SiegeLineBank.twinBack, SiegeLineBank.shadesBurn, SiegeLineBank.villainBanter, SiegeLineBank.echo,
            SiegeLineBank.ghost(VoiceCharacter.SKELETON), SiegeLineBank.ghost(VoiceCharacter.DRAGON))
        banks.forEach { assertTrue(it.size >= 5) }
        banks.flatten().forEach { assertTrue(it, it.length <= 160) }
        assertTrue(SiegeLineBank.total() >= 150)
    }
}
