package com.example

import com.example.siege.SiegeEngine.Grade
import com.example.siege.SiegeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiegePhase2Test {

    @Test
    fun `three strong hits inside a minute overcharge and reset the combo`() {
        var list = emptyList<Long>()
        var r = SiegeMath.combo(list, 1_000L); list = r.first
        assertFalse(r.second)
        r = SiegeMath.combo(list, 20_000L); list = r.first
        assertFalse(r.second)
        r = SiegeMath.combo(list, 50_000L)
        assertTrue(r.second)
        assertTrue(r.first.isEmpty())
    }

    @Test
    fun `hits older than the window do not count toward the combo`() {
        var list = SiegeMath.combo(emptyList(), 0L).first
        list = SiegeMath.combo(list, 10_000L).first
        val r = SiegeMath.combo(list, 75_000L) // first two expired
        assertFalse(r.second)
        assertEquals(1, r.first.size)
    }

    @Test
    fun `only REAL SAVAGE and GODLIKE are strong`() {
        assertTrue(SiegeMath.isStrong(Grade.REAL))
        assertTrue(SiegeMath.isStrong(Grade.SAVAGE))
        assertTrue(SiegeMath.isStrong(Grade.GODLIKE))
        assertFalse(SiegeMath.isStrong(Grade.COOL))
        assertFalse(SiegeMath.isStrong(Grade.MID))
        assertFalse(SiegeMath.isStrong(Grade.CAP))
    }

    @Test
    fun `damage modifiers stack and are capped`() {
        assertEquals(90, SiegeMath.damage(90, overcharge = false, driveBy = false, tauntCrit = false))
        assertEquals(135, SiegeMath.damage(90, overcharge = true, driveBy = false, tauntCrit = false))
        assertEquals(180, SiegeMath.damage(90, overcharge = false, driveBy = false, tauntCrit = true))
        assertEquals(203, SiegeMath.damage(90, overcharge = true, driveBy = true, tauntCrit = false))
        assertEquals(SiegeMath.MAX_HIT, SiegeMath.damage(200, overcharge = true, driveBy = true, tauntCrit = true))
        assertEquals(0, SiegeMath.damage(0, overcharge = true, driveBy = true, tauntCrit = true))
    }

    @Test
    fun `enrage triggers once when crossing half HP`() {
        assertTrue(SiegeMath.crossedEnrage(600, 450))
        assertTrue(SiegeMath.crossedEnrage(501, 500))
        assertFalse(SiegeMath.crossedEnrage(450, 300))
        assertFalse(SiegeMath.crossedEnrage(600, 0)) // dead, not enraged
    }

    @Test
    fun `last stand only for a lone losing fighter after three minutes`() {
        assertTrue(SiegeMath.isSolo(listOf("a", "a", "a")))
        assertFalse(SiegeMath.isSolo(listOf("a", "b", "a")))
        assertTrue(SiegeMath.lastStand(true, 181_000L, 900, 800, used = false))
        assertFalse(SiegeMath.lastStand(true, 100_000L, 900, 800, used = false))
        assertFalse(SiegeMath.lastStand(false, 181_000L, 900, 800, used = false))
        assertFalse(SiegeMath.lastStand(true, 181_000L, 600, 800, used = false))
        assertFalse(SiegeMath.lastStand(true, 181_000L, 900, 800, used = true))
    }

    @Test
    fun `villains attack more often when MAGIN-X feels savage`() {
        assertEquals(2, SiegeMath.attackEvery(0.9f))
        assertEquals(3, SiegeMath.attackEvery(0.5f))
        assertEquals(4, SiegeMath.attackEvery(0.1f))
    }

    @Test
    fun `mvp is the top damage dealer`() {
        assertEquals("b", SiegeMath.mvp(mapOf("a" to 120, "b" to 300, "c" to 90)))
        assertNull(SiegeMath.mvp(emptyMap()))
        assertNull(SiegeMath.mvp(mapOf("a" to 0)))
    }

    @Test
    fun `support abilities deal no damage, attackers do`() {
        assertEquals(0, SiegeMath.abilityDamage("allay"))
        assertEquals(0, SiegeMath.abilityDamage("villager"))
        assertTrue(SiegeMath.abilityDamage("golem") > 0)
        assertTrue(SiegeMath.abilityDamage("warden") > 0)
        assertTrue(SiegeMath.abilityDamage("creeper") > 0)
        // 🐉🏹 the Dragon and the Skeleton fight first (they die later, mid-battle)
        assertTrue(SiegeMath.abilityDamage("dragon") > 0)
        assertTrue(SiegeMath.abilityDamage("skeleton") > 0)
    }
}
