package com.absolute.magincut.motion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.magincut.data.MotionLayerEntity

/** Drawn inside the fitted video rectangle, not on letterboxing. */
@Composable
fun MotionOverlay(layers: List<MotionLayerEntity>, sourceTimeUs: Long, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val viewportHeightPx = constraints.maxHeight.toFloat()
        val viewportWidthPx = constraints.maxWidth.toFloat()
        val baseSizeSp = (maxWidth.value / 11f).coerceIn(14f, 34f)
        layers.forEach { layer ->
            val preset = MotionPreset.fromName(layer.preset)
            val placement = TitlePlacement.fromName(layer.placement)
            val frame = motionFrame(preset, layer.startUs, layer.endUs, sourceTimeUs)
            if (frame.visible) {
                val source = if (layer.uppercase == 1) layer.text.uppercase() else layer.text
                val count = source.codePointCount(0, source.length)
                val shown = (count * frame.revealedFraction).toInt().coerceIn(0, count)
                val displayed = source.substring(0, source.offsetByCodePoints(0, shown))
                val align = when (placement) {
                    TitlePlacement.TOP -> Alignment.TopCenter
                    TitlePlacement.CENTER -> Alignment.Center
                    TitlePlacement.BOTTOM -> Alignment.BottomCenter
                }
                val sizeMul = when (layer.sizeMode) {
                    1 -> 0.75f
                    2 -> 1.3f
                    else -> 1f
                }
                val titleSizeSp = baseSizeSp * sizeMul
                val fill = parseTitleColor(layer.colorHex)?.let { Color(it) }
                    ?: Color(autoTitleColorArgb(preset))
                val stroke = layer.outlined == 1
                val background = when (layer.bgMode) {
                    1 -> Modifier.background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    2 -> Modifier.background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(3.dp))
                    else -> Modifier
                }
                Text(
                    text = displayed,
                    modifier = Modifier.align(align)
                        .padding(horizontal = 12.dp, vertical = maxHeight * 0.12f)
                        .graphicsLayer {
                            alpha = frame.alpha
                            scaleX = frame.scale
                            scaleY = frame.scale
                            translationX = viewportWidthPx * frame.offsetX
                            translationY = viewportHeightPx * frame.offsetY
                            rotationZ = frame.rotation
                        }
                        .then(background)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    style = TextStyle(
                        color = fill,
                        fontWeight = FontWeight.Black,
                        fontSize = titleSizeSp.sp,
                        letterSpacing = (frame.letterSpacingEm * titleSizeSp).sp,
                        textAlign = TextAlign.Center,
                        shadow = if (stroke) {
                            Shadow(Color.Black, Offset(0f, 0f), titleSizeSp * 0.22f)
                        } else {
                            Shadow(Color.Black, Offset(1f, 3f), 5f)
                        },
                    ),
                    maxLines = 4
                )
            }
        }
    }
}
