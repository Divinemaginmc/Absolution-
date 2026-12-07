package com.absolute.maginx.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Mx {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF171717)
    val Surface2 = Color(0xFF212121)
    val Pill = Color(0xFF2A2A2A)
    val Line = Color(0xFF303030)
    val Text = Color(0xFFECECEC)
    val Sub = Color(0xFF9B9B9B)
    val Faint = Color(0xFF6B6B6B)
    val Blue = Color(0xFF2F7CF6)
    val BlueSoft = Color(0xFF1E3A66)
    val Danger = Color(0xFFFF6B6B)
    val UserBubble = Color(0xFF2F2F2F)
    // The command-bar shell (the wordmark + status chip + terminal transcript).
    val Brand = Color(0xFFFF4757)
    val Teal = Color(0xFF19C6D1)
    val Ok = Color(0xFF34C759)
}

private val scheme = darkColorScheme(
    primary = Mx.Blue,
    onPrimary = Color.White,
    background = Mx.Bg,
    onBackground = Mx.Text,
    surface = Mx.Surface,
    onSurface = Mx.Text,
    surfaceVariant = Mx.Surface2,
    onSurfaceVariant = Mx.Sub,
    outline = Mx.Line,
    error = Mx.Danger
)

private val type = Typography(
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun MxTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}

/**
 * The MAGIN X mark: a terminal-prompt badge — rounded dark square, brand-red ring, a ">" chevron and a teal
 * cursor underscore. Reads as "command shell" and is uniquely ours (never a generic orb, never another AI's logo).
 */
@Composable
fun MxOrb(size: Dp, modifier: Modifier = Modifier, glow: Boolean = false) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val w = this.size.width
        val inset = r * 0.16f
        if (glow) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x40FF4757), Color.Transparent), center = c, radius = r),
                radius = r, center = c
            )
        }
        drawRoundRect(
            Color(0xFF0B0B0B),
            topLeft = Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(w - inset * 2, w - inset * 2),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.42f, r * 0.42f)
        )
        drawRoundRect(
            Color(0xFFFF4757),
            topLeft = Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(w - inset * 2, w - inset * 2),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.42f, r * 0.42f),
            style = Stroke(width = r * 0.085f)
        )
        val s = r * 0.52f
        // the ">" chevron
        drawLine(
            Color(0xFFFF4757),
            start = Offset(c.x - s * 0.62f, c.y - s * 0.58f),
            end = Offset(c.x - s * 0.08f, c.y),
            strokeWidth = r * 0.11f
        )
        drawLine(
            Color(0xFFFF4757),
            start = Offset(c.x - s * 0.08f, c.y),
            end = Offset(c.x - s * 0.62f, c.y + s * 0.58f),
            strokeWidth = r * 0.11f
        )
        // the cursor underscore
        drawLine(
            Color(0xFF19C6D1),
            start = Offset(c.x + s * 0.12f, c.y + s * 0.58f),
            end = Offset(c.x + s * 0.68f, c.y + s * 0.58f),
            strokeWidth = r * 0.11f
        )
    }
}
