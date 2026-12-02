package com.example.siege

import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import com.example.ui.chat.BubbleKickKind
import com.example.ui.chat.ChatImpact
import com.example.ui.chat.MobStage

/**
 * Cues coming back from `assets/siege/siege.js` → native screen FX (flash, shake, haptics,
 * Compose bubble kicks). Flashes are rate limited to ≤ 3 per second (photosensitivity guard).
 */
object SiegeBridge {
    private val flashTimes = ArrayDeque<Long>()

    fun onCue(kind: String, id: String) {
        val haptics = MobStage.hapticsOn()
        when (kind) {
            "siegeFlash" -> {
                val now = SystemClock.uptimeMillis()
                while (flashTimes.isNotEmpty() && now - flashTimes.first() > 1_000L) flashTimes.removeFirst()
                if (flashTimes.size >= 3) return
                flashTimes.addLast(now)
                ChatImpact.flash(parse(id) ?: Color.White, 0.14f, 260)
            }
            "siegeSlain" -> {
                ChatImpact.shake(0.7f, 520)
                if (haptics) ChatImpact.haptic(ChatImpact.Haptic.BOOM)
                SiegeEngine.onStageSlain(id)
            }
            "siegeBattle" -> if (haptics) ChatImpact.haptic(ChatImpact.Haptic.HEARTBEAT)
            "siegeLanded" -> {
                ChatImpact.shake(0.35f, 240)
                if (haptics) ChatImpact.haptic(ChatImpact.Haptic.HIT)
            }
            "siegeKick" -> if (id.isNotBlank()) MobStage.kick(id, BubbleKickKind.BOUNCE)
            "siegeGlow" -> if (id.isNotBlank()) MobStage.glow(id)
            "siegeShoveL" -> if (id.isNotBlank()) MobStage.kick(id, BubbleKickKind.RECOIL_LEFT)
            "siegeShoveR" -> if (id.isNotBlank()) MobStage.kick(id, BubbleKickKind.RECOIL_RIGHT)
            "siegeUltimate" -> {
                ChatImpact.shake(0.9f, 700)
                if (haptics) ChatImpact.haptic(ChatImpact.Haptic.BOOM)
            }
            "siegeRevived" -> if (haptics) ChatImpact.haptic(ChatImpact.Haptic.SOFT)
            "siegeEnded" -> Unit
        }
    }

    private fun parse(hex: String): Color? = runCatching {
        val h = hex.trim().removePrefix("#")
        if (h.length != 6) return null
        Color(0xFF000000 or h.toLong(16))
    }.getOrNull()
}
