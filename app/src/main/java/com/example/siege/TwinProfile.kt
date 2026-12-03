package com.example.siege

import android.content.Context
import org.json.JSONObject

/**
 * 🧍 The user's customizable 3D Player Twin: a mirror-copy hero that fights for the chat.
 * Colors are 0xRRGGBB ints (sent straight to VoxKit). [range] = Range Mode (bow / trident volleys
 * from the floor); off = melee lunges with the sword.
 */
data class TwinProfile(
    val skin: Int = 0xC8946E,
    val hair: Int = 0x2B1B10,
    val shirt: Int = 0x45E6E0,
    val pants: Int = 0x1C3C9F,
    val eyes: Int = 0x3B4CC0,
    val weapon: String = "bow",
    val range: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject()
        .put("skin", skin).put("hair", hair).put("shirt", shirt).put("pants", pants).put("eyes", eyes)
        .put("weapon", weapon).put("range", range)

    companion object {
        val WEAPONS = listOf("bow", "sword", "trident")
        val SKINS = listOf(0xF3D2B5, 0xE0AC80, 0xC8946E, 0x9C6B45, 0x6B4428, 0x3F2616)
        val COLORS = listOf(0x45E6E0, 0xFF2E9A, 0xFFD84D, 0x4DFF8C, 0x8A5BFF, 0xFF4D4D, 0xF2F2F2, 0x222222, 0x1C3C9F, 0x7A5230)

        fun fromJson(o: JSONObject?): TwinProfile {
            if (o == null) return TwinProfile()
            val d = TwinProfile()
            return TwinProfile(
                skin = o.optInt("skin", d.skin),
                hair = o.optInt("hair", d.hair),
                shirt = o.optInt("shirt", d.shirt),
                pants = o.optInt("pants", d.pants),
                eyes = o.optInt("eyes", d.eyes),
                weapon = o.optString("weapon", d.weapon).takeIf { it in WEAPONS } ?: d.weapon,
                range = o.optBoolean("range", d.range)
            )
        }

        fun load(context: Context): TwinProfile =
            runCatching { fromJson(JSONObject(SiegePrefs.prefs(context).getString("twin", null) ?: "{}")) }.getOrDefault(TwinProfile())

        fun save(context: Context, p: TwinProfile) {
            SiegePrefs.prefs(context).edit().putString("twin", p.toJson().toString()).apply()
            SiegeEngine.twinChanged(p)
        }
    }
}

/** Siege settings: the intensity slider (Off / Low / Medium / High "Full GTA Chaos", default High). */
object SiegePrefs {
    const val OFF = 0
    const val LOW = 1
    const val MEDIUM = 2
    const val HIGH = 3
    val LABELS = listOf("Off", "Low", "Medium", "Full Street Chaos")

    fun prefs(context: Context) = context.applicationContext.getSharedPreferences("absolution_siege", Context.MODE_PRIVATE)

    fun intensity(context: Context): Int = prefs(context).getInt("intensity", HIGH).coerceIn(OFF, HIGH)
    fun setIntensity(context: Context, v: Int) = prefs(context).edit().putInt("intensity", v.coerceIn(OFF, HIGH)).apply()

    /** Minimum gap between two ambushes in one chat (no daily cap; battles fire on natural peaks). */
    fun ambushGapMs(intensity: Int): Long = when (intensity) {
        HIGH -> 3 * 60_000L
        MEDIUM -> 8 * 60_000L
        LOW -> 20 * 60_000L
        else -> Long.MAX_VALUE
    }

    /** Starting render tier for the stage's quality governor (it still drops on slow frames). */
    fun quality(intensity: Int): String = when (intensity) {
        HIGH -> "A"
        MEDIUM -> "B"
        else -> "C"
    }
}
