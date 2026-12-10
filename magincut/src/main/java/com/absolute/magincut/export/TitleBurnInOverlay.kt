package com.absolute.magincut.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.StaticOverlaySettings
import com.absolute.magincut.data.MotionLayerEntity
import com.absolute.magincut.motion.MotionPreset
import com.absolute.magincut.motion.TitlePlacement
import com.absolute.magincut.motion.autoTitleColorArgb
import com.absolute.magincut.motion.motionFrame
import com.absolute.magincut.motion.parseTitleColor

/**
 * Burns animated motion titles into exported frames.
 *
 * One bitmap covers the whole frame; every title is drawn into it per presentation timestamp
 * with plain Canvas/Paint, so preview (Compose) and export (Canvas) share [motionFrame] and the
 * stored layer styles. The overlay itself stays static (centered, full frame): all motion is
 * baked into the bitmap, which sidesteps per-frame anchor math.
 */
@UnstableApi
class TitleBurnInOverlay(
    private val titleLayers: List<MotionLayerEntity>,
    private val clipStartUs: Long,
    private val speedFactor: Float,
    videoWidth: Int,
    videoHeight: Int,
) : BitmapOverlay() {
    private val longestSide = maxOf(videoWidth, videoHeight)
    private val bitmapScale = if (longestSide > CAP_LONG_SIDE) CAP_LONG_SIDE.toFloat() / longestSide else 1f
    private val bitmapWidth = (videoWidth * bitmapScale).toInt().coerceAtLeast(2)
    private val bitmapHeight = (videoHeight * bitmapScale).toInt().coerceAtLeast(2)
    private val frame = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(frame)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val defaultSettings: OverlaySettings = StaticOverlaySettings.Builder().build()

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        frame.eraseColor(Color.TRANSPARENT)
        val sourceTimeUs = clipStartUs + (presentationTimeUs.toDouble() * speedFactor).toLong()
        for (layer in titleLayers) drawLayer(layer, sourceTimeUs)
        return frame
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = defaultSettings

    private fun drawLayer(layer: MotionLayerEntity, sourceTimeUs: Long) {
        val preset = MotionPreset.fromName(layer.preset)
        val placement = TitlePlacement.fromName(layer.placement)
        val anim = motionFrame(preset, layer.startUs, layer.endUs, sourceTimeUs)
        if (!anim.visible || anim.alpha <= 0.01f) return

        var text = if (layer.uppercase == 1) layer.text.uppercase() else layer.text
        val count = text.codePointCount(0, text.length)
        val shown = (count * anim.revealedFraction).toInt().coerceIn(0, count)
        text = text.substring(0, text.offsetByCodePoints(0, shown))
        if (text.isEmpty()) return

        val sizeMul = when (layer.sizeMode) {
            1 -> 0.75f
            2 -> 1.3f
            else -> 1f
        }
        val textSize = bitmapWidth / 11f * sizeMul
        val alpha = (anim.alpha * 255).toInt().coerceIn(0, 255)
        val fill = layer.colorHex?.let { parseTitleColor(it) } ?: autoTitleColorArgb(preset)

        textPaint.textSize = textSize
        textPaint.letterSpacing = anim.letterSpacingEm
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.style = Paint.Style.FILL
        textPaint.strokeWidth = textSize * 0.14f
        textPaint.setShadowLayer(textSize * 0.10f, 0f, textSize * 0.03f, Color.argb((anim.alpha * 180f).toInt(), 0, 0, 0))

        val maxWidthPx = (bitmapWidth * 0.86f).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(4)
            .build()
        var lineWidth = 0f
        for (line in 0 until layout.lineCount) lineWidth = maxOf(lineWidth, layout.getLineWidth(line))
        val blockHeight = layout.height.toFloat()
        val padY = bitmapHeight * 0.12f
        val centerX = bitmapWidth / 2f + anim.offsetX * bitmapWidth
        val centerY = when (placement) {
            TitlePlacement.TOP -> padY + blockHeight / 2f
            TitlePlacement.CENTER -> bitmapHeight / 2f
            TitlePlacement.BOTTOM -> bitmapHeight - padY - blockHeight / 2f
        } + anim.offsetY * bitmapHeight

        canvas.save()
        try {
            canvas.rotate(anim.rotation, centerX, centerY)
            canvas.scale(anim.scale, anim.scale, centerX, centerY)
            if (layer.bgMode != 0) {
                val padX = textSize * 0.5f
                val padV = textSize * 0.3f
                val rect = RectF(
                    centerX - lineWidth / 2f - padX,
                    centerY - blockHeight / 2f - padV,
                    centerX + lineWidth / 2f + padX,
                    centerY + blockHeight / 2f + padV,
                )
                backgroundPaint.color = if (layer.bgMode == 1) {
                    Color.argb((anim.alpha * 115f).toInt(), 0, 0, 0)
                } else {
                    Color.argb((anim.alpha * 158f).toInt(), 0, 0, 0)
                }
                val radius = if (layer.bgMode == 1) textSize * 0.45f else textSize * 0.14f
                canvas.drawRoundRect(rect, radius, radius, backgroundPaint)
            }
            canvas.translate(centerX - maxWidthPx / 2f, centerY - blockHeight / 2f)
            if (layer.outlined == 1) {
                textPaint.style = Paint.Style.STROKE
                textPaint.color = Color.argb(alpha, 0, 0, 0)
                layout.draw(canvas)
                textPaint.style = Paint.Style.FILL
            }
            textPaint.color = Color.argb(alpha, Color.red(fill), Color.green(fill), Color.blue(fill))
            layout.draw(canvas)
        } finally {
            canvas.restore()
        }
    }

    private companion object {
        const val CAP_LONG_SIDE = 1920
    }
}
