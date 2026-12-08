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
        val titleSize = (maxWidth.value / 11f).coerceIn(14f, 34f).sp
        layers.forEach { layer ->
            val preset = MotionPreset.entries.firstOrNull { it.name == layer.preset } ?: MotionPreset.RISE
            val placement = TitlePlacement.entries.firstOrNull { it.name == layer.placement } ?: TitlePlacement.CENTER
            val frame = motionFrame(preset, layer.startUs, layer.endUs, sourceTimeUs)
            if (frame.visible) {
                val count = layer.text.codePointCount(0, layer.text.length)
                val shown = (count * frame.revealedFraction).toInt().coerceIn(0, count)
                val displayed = layer.text.substring(0, layer.text.offsetByCodePoints(0, shown))
                val align = when (placement) {
                    TitlePlacement.TOP -> Alignment.TopCenter
                    TitlePlacement.CENTER -> Alignment.Center
                    TitlePlacement.BOTTOM -> Alignment.BottomCenter
                }
                val fill = when (preset) {
                    MotionPreset.POP -> Color(0xFFCCFF73)
                    MotionPreset.TYPEWRITER -> Color(0xFFBFF4EE)
                    else -> Color.White
                }
                Text(
                    text = displayed,
                    modifier = Modifier.align(align)
                        .padding(horizontal = 12.dp, vertical = maxHeight * 0.12f)
                        .graphicsLayer {
                            alpha = frame.alpha
                            scaleX = frame.scale
                            scaleY = frame.scale
                            translationY = viewportHeightPx * frame.offsetY
                        }
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    style = TextStyle(color = fill, fontWeight = FontWeight.Black, fontSize = titleSize,
                        textAlign = TextAlign.Center, shadow = Shadow(Color.Black, Offset(1f, 3f), 5f)),
                    maxLines = 4
                )
            }
        }
    }
}
