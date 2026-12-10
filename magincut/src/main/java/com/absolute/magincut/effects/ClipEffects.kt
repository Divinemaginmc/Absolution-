package com.absolute.magincut.effects

import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import com.absolute.magincut.data.ClipEntity

/**
 * Rotation and color-filter effects shared verbatim by preview (ExoPlayer.setVideoEffects) and
 * export (Transformer), so what you see is what renders. Speed and titles are path-specific:
 * preview uses player properties and a Compose overlay, export uses a speed effect and
 * [com.absolute.magincut.export.TitleBurnInOverlay].
 *
 * When width/height are unknown (effects attach before the player knows the video size), a
 * quarter-turn rotation falls back to a fill scale of 1 and is corrected once the size arrives.
 */
@UnstableApi
fun spatialEffects(clip: ClipEntity, width: Int = 0, height: Int = 0): List<Effect> {
    val effects = mutableListOf<Effect>()
    if (clip.rotate != 0) {
        val fill = if (clip.rotate % 180 != 0 && width > 0 && height > 0) {
            val w = width.toFloat()
            val h = height.toFloat()
            maxOf(w / h, h / w)
        } else {
            1f
        }
        effects += ScaleAndRotateTransformation.Builder()
            .setRotationDegrees(-clip.rotate.toFloat())
            .setScale(fill, fill)
            .build()
    }
    effects += filterEffects(clip.filter)
    return effects
}

/** Maps the editor's filter names onto media3's built-in color effects. */
fun filterEffects(name: String): List<Effect> = when (name) {
    "MONO" -> listOf(RgbFilter.createGrayscaleFilter())
    "VIVID" -> listOf(HslAdjustment.Builder().adjustSaturation(50f).build())
    "WARM" -> listOf(RgbAdjustment.Builder().setRedScale(1.12f).setBlueScale(0.88f).build())
    "COOL" -> listOf(RgbAdjustment.Builder().setRedScale(0.9f).setBlueScale(1.12f).build())
    "SOFT" -> listOf(HslAdjustment.Builder().adjustSaturation(-18f).adjustLightness(6f).build())
    else -> emptyList()
}
