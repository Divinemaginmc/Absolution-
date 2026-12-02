package com.example.siege

import kotlin.math.roundToInt

/**
 * ⚔️ Pure battle rules for SIEGE phase 2 (no Android, unit-tested):
 * combos → Overcharge, damage modifiers, enrage threshold, Last Stand, MVP and the
 * emotion-driven villain aggression.
 */
object SiegeMath {
    const val HP_MAX = 1000
    const val COMBO_WINDOW_MS = 60_000L
    const val COMBO_HITS = 3
    const val TAUNT_WINDOW_MS = 20_000L
    const val DRIVE_BY_MS = 30_000L
    const val MAX_HIT = 600
    const val ULTIMATE_DMG = 250
    const val LAST_STAND_AFTER_MS = 3 * 60_000L
    const val CLONES = 3

    fun isStrong(g: SiegeEngine.Grade): Boolean =
        g == SiegeEngine.Grade.REAL || g == SiegeEngine.Grade.SAVAGE || g == SiegeEngine.Grade.GODLIKE

    /**
     * Strong hits of one sender inside the 60 s window. Returns the kept timestamps and true when
     * this hit completes a 3-hit combo (the combo then resets).
     */
    fun combo(prev: List<Long>, now: Long): Pair<List<Long>, Boolean> {
        val kept = prev.filter { now - it in 0 until COMBO_WINDOW_MS } + now
        return if (kept.size >= COMBO_HITS) emptyList<Long>() to true else kept to false
    }

    /** Overcharge ×1.5, Sunglasses drive-by ×1.5, counter-roast (taunt bait) crit ×2. Capped. */
    fun damage(base: Int, overcharge: Boolean, driveBy: Boolean, tauntCrit: Boolean): Int {
        if (base <= 0) return 0
        var d = base.toDouble()
        if (overcharge) d *= 1.5
        if (driveBy) d *= 1.5
        if (tauntCrit) d *= 2.0
        return d.roundToInt().coerceAtMost(MAX_HIT)
    }

    /** True exactly when this hit takes a villain from above half HP to half or below (still alive). */
    fun crossedEnrage(before: Int, after: Int, max: Int = HP_MAX): Boolean =
        before > max / 2 && after <= max / 2 && after > 0

    /** Only one human has been talking lately. */
    fun isSolo(recentSenders: List<String>): Boolean = recentSenders.takeLast(20).distinct().size <= 1

    /** Golem + Warden give a lone fighter one Ultimate when the villains still dominate after 3 min. */
    fun lastStand(solo: Boolean, battleMs: Long, hpH: Int, hpE: Int, used: Boolean): Boolean =
        solo && !used && battleMs >= LAST_STAND_AFTER_MS && hpH > 700 && hpE > 700

    /** Villains strike every N beats: MAGIN-X savage → every 2nd beat, soft → every 4th. */
    fun attackEvery(savage: Float): Int = when {
        savage >= 0.72f -> 2
        savage >= 0.4f -> 3
        else -> 4
    }

    /** Most damage wins the crown (ties → first recorded). */
    fun mvp(damageBy: Map<String, Int>): String? =
        damageBy.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key

    /** Squad ability damage (cosmetic randomness comes from the director, damage is fixed per hero). */
    fun abilityDamage(who: String): Int = when (who) {
        "golem" -> 50
        "warden" -> 60
        "creeper" -> 40
        "shades" -> 15
        "dragon" -> 45   // 🐉 sky beam (alive until Herobrine's Null Form)
        "skeleton" -> 30 // 🏹 arrow volley from the lane (alive until Entity 303 enrages)
        else -> 0
    }

    // ---------------------------------------------------------------- phase 3: villain teamwork

    /** Storm armour lasts this long. */
    const val ARMOR_MS = 20_000L

    /** Storm armour halves human damage (minimum 1 so a hit is never a no-op). */
    fun armor(dmg: Int, armored: Boolean): Int = if (armored && dmg > 0) (dmg / 2).coerceAtLeast(1) else dmg

    /** Beats between villain teamwork moves: angrier MAGIN-X → more frequent tag-team plays. */
    fun patternGap(savage: Float): Int = when {
        savage >= 0.72f -> 5
        savage >= 0.4f -> 7
        else -> 9
    }

    // ---------------------------------------------------------------- 🛡️ the player's own health

    /** Player HP cap at the top of the Aura curve. */
    const val PLAYER_HP_CAP = 500

    /** Revive delay after the player drops to 0 HP. */
    const val PLAYER_REVIVE_MS = 30_000L

    /** More lifetime Aura = more HP (and a longer bar): 100 HP base, +1 per 5 Aura, capped at 500. */
    fun playerMaxHp(lifetimeAura: Int): Int = (100 + lifetimeAura.coerceAtLeast(0) / 5).coerceIn(100, PLAYER_HP_CAP)

    /** HUD bar width share (0.4..1): a legend's bar spans the strip, a newcomer's is short. */
    fun playerBarWidth(maxHp: Int): Float = (maxHp.toFloat() / PLAYER_HP_CAP).coerceIn(0.4f, 1f)

    /** Villain strike on the player's message. Double-team hurts most. */
    fun villainHit(who: String, double: Boolean): Int = when {
        double -> 32
        who == "herobrine" -> 22
        else -> 16
    }

    /** Lifesteal: a strong hit (≥ 70 dmg) patches you up a little. */
    fun lifesteal(dmg: Int): Int = if (dmg >= 70) 8 else 0
}
