package com.example

import com.example.siege.SiegeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 🛡️ The player's own health bar: more lifetime Aura = more HP and a longer bar. */
class SiegePlayerHpTest {
    @Test
    fun `max hp grows with aura and is capped`() {
        assertEquals(100, SiegeMath.playerMaxHp(0))
        assertEquals(100, SiegeMath.playerMaxHp(-50))
        assertEquals(200, SiegeMath.playerMaxHp(500))
        assertEquals(SiegeMath.PLAYER_HP_CAP, SiegeMath.playerMaxHp(1_000_000))
        assertTrue(SiegeMath.playerMaxHp(1000) > SiegeMath.playerMaxHp(100))
    }

    @Test
    fun `bar width scales from a short newcomer bar to a full legend bar`() {
        assertEquals(0.4f, SiegeMath.playerBarWidth(100))
        assertEquals(1f, SiegeMath.playerBarWidth(SiegeMath.PLAYER_HP_CAP))
        assertTrue(SiegeMath.playerBarWidth(300) in 0.4f..1f)
    }

    @Test
    fun `villain hits and lifesteal`() {
        assertEquals(32, SiegeMath.villainHit("e303", double = true))
        assertTrue(SiegeMath.villainHit("herobrine", double = false) > SiegeMath.villainHit("e303", double = false))
        assertEquals(8, SiegeMath.lifesteal(90))
        assertEquals(0, SiegeMath.lifesteal(10))
    }
}
