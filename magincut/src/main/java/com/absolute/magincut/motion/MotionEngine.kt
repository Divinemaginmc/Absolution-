package com.absolute.magincut.motion

import kotlin.math.min

/** Values are pure functions of source time: no wall-clock animation state. */
enum class MotionPreset(val label: String) { RISE("Rise"), POP("Pop"), FADE("Fade"), TYPEWRITER("Typewriter") }
enum class TitlePlacement(val label: String) { TOP("Top"), CENTER("Center"), BOTTOM("Bottom") }

data class MotionFrame(
    val visible: Boolean,
    val alpha: Float = 0f,
    val scale: Float = 1f,
    /** Vertical displacement relative to the video viewport height. */
    val offsetY: Float = 0f,
    val revealedFraction: Float = 1f
)

/** Time is a half-open interval in source microseconds; works across trimmed or split clips. */
fun motionFrame(preset: MotionPreset, startUs: Long, endUs: Long, sourceTimeUs: Long): MotionFrame {
    if (startUs < 0 || endUs <= startUs || sourceTimeUs < startUs || sourceTimeUs >= endUs) return MotionFrame(false)
    val duration = endUs - startUs
    val ramp = min(600_000L, (duration / 2).coerceAtLeast(1L))
    val enter = ((sourceTimeUs - startUs).toDouble() / ramp).coerceIn(0.0, 1.0).toFloat()
    val exit = ((endUs - sourceTimeUs).toDouble() / ramp).coerceIn(0.0, 1.0).toFloat()
    val ease = 1f - (1f - enter) * (1f - enter) * (1f - enter)
    val alpha = min(enter * 2f, 1f) * exit
    return when (preset) {
        MotionPreset.RISE -> MotionFrame(true, alpha, 1f, (1f - ease) * 0.09f)
        MotionPreset.POP -> MotionFrame(true, alpha, 0.68f + 0.32f * ease)
        MotionPreset.FADE -> MotionFrame(true, alpha)
        MotionPreset.TYPEWRITER -> MotionFrame(true, alpha, revealedFraction = enter)
    }
}
