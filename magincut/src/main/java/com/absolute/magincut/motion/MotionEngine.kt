package com.absolute.magincut.motion

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Values are pure functions of source time: no wall-clock animation state.
 * Every preset shares one entry/exit ramp so titles feel like one family.
 */
enum class MotionPreset(val label: String) {
    RISE("Rise"),
    POP("Pop"),
    FADE("Fade"),
    TYPEWRITER("Typewriter"),
    SLIDE_L("Slide left"),
    SLIDE_R("Slide right"),
    BOUNCE("Bounce"),
    ZOOM("Zoom"),
    WAVE("Wave"),
    GLITCH("Glitch"),
    ROLL("Roll"),
    TRACK("Track in");

    companion object {
        fun fromName(name: String?): MotionPreset = entries.firstOrNull { it.name == name } ?: RISE
    }
}

enum class TitlePlacement(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom");

    companion object {
        fun fromName(name: String?): TitlePlacement = entries.firstOrNull { it.name == name } ?: CENTER
    }
}

data class MotionFrame(
    val visible: Boolean,
    val alpha: Float = 0f,
    val scale: Float = 1f,
    /** Vertical displacement relative to the video viewport height (positive = down). */
    val offsetY: Float = 0f,
    val revealedFraction: Float = 1f,
    /** Horizontal displacement relative to the video viewport width. */
    val offsetX: Float = 0f,
    /** Clockwise rotation in degrees. */
    val rotation: Float = 0f,
    /** Extra letter spacing in em units (Track in). */
    val letterSpacingEm: Float = 0f,
)

/** Time is a half-open interval in source microseconds; works across trimmed or split clips. */
fun motionFrame(preset: MotionPreset, startUs: Long, endUs: Long, sourceTimeUs: Long): MotionFrame {
    if (startUs < 0 || endUs <= startUs || sourceTimeUs < startUs || sourceTimeUs >= endUs) return MotionFrame(false)
    val duration = endUs - startUs
    val ramp = min(600_000L, (duration / 2).coerceAtLeast(1L))
    val elapsed = sourceTimeUs - startUs
    val enter = (elapsed.toDouble() / ramp).coerceIn(0.0, 1.0).toFloat()
    val exit = ((endUs - sourceTimeUs).toDouble() / ramp).coerceIn(0.0, 1.0).toFloat()
    val ease = 1f - (1f - enter) * (1f - enter) * (1f - enter)
    val alpha = min(enter * 2f, 1f) * exit
    return when (preset) {
        MotionPreset.RISE -> MotionFrame(true, alpha, 1f, (1f - ease) * 0.09f)
        MotionPreset.POP -> MotionFrame(true, alpha, 0.68f + 0.32f * ease)
        MotionPreset.FADE -> MotionFrame(true, alpha)
        MotionPreset.TYPEWRITER -> MotionFrame(true, alpha, revealedFraction = enter)
        MotionPreset.SLIDE_L -> MotionFrame(true, alpha, offsetX = -(1f - ease) * 0.55f)
        MotionPreset.SLIDE_R -> MotionFrame(true, alpha, offsetX = (1f - ease) * 0.55f)
        MotionPreset.BOUNCE -> MotionFrame(
            true,
            alpha,
            scale = 1f + 0.16f * sin(enter * PI).toFloat(),
            offsetY = (1f - ease) * 0.10f,
        )
        MotionPreset.ZOOM -> MotionFrame(true, alpha, scale = 0.35f + 0.65f * ease)
        MotionPreset.WAVE -> MotionFrame(
            true,
            alpha,
            offsetY = sin(elapsed / 120_000.0 * 2.0 * PI).toFloat() * 0.035f,
        )
        MotionPreset.GLITCH -> {
            val step = elapsed / 50_000L
            val jitter = ((step * 1_103_515_245L + 12_345L) % 997L) / 997f - 0.5f
            val flicker = if (step % 2L == 0L) 1f else 0.74f
            MotionFrame(true, alpha * flicker, offsetX = jitter * 0.07f, rotation = jitter * 3f)
        }
        MotionPreset.ROLL -> MotionFrame(
            true,
            alpha,
            offsetY = (1f - ease) * 0.05f,
            rotation = -(1f - ease) * 14f,
        )
        MotionPreset.TRACK -> MotionFrame(true, alpha, letterSpacingEm = (1f - ease) * 0.55f)
    }
}

/**
 * Title color as ARGB. Returns null when the layer has no explicit color, so callers can fall
 * back to the preset's automatic color. Pure Kotlin: unit-testable without Android.
 */
fun parseTitleColor(hex: String?): Int? {
    if (hex.isNullOrBlank()) return null
    val body = hex.removePrefix("#")
    if (body.length != 6 && body.length != 8) return null
    val value = body.toLongOrNull(16) ?: return null
    return if (body.length == 6) (value or 0xFF000000L).toInt() else value.toInt()
}

/** Automatic per-preset title color (ARGB), matching the classic preview look. */
fun autoTitleColorArgb(preset: MotionPreset): Int = when (preset) {
    MotionPreset.POP -> 0xFFCCFF73.toInt()
    MotionPreset.TYPEWRITER -> 0xFFBFF4EE.toInt()
    else -> 0xFFFFFFFF.toInt()
}
