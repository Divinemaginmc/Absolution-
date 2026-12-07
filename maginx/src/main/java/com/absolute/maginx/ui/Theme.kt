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

/** Our own mark: a black orb with a white ring and a four-colour spark (never OpenAI's logo). */
@Composable
fun MxOrb(size: Dp, modifier: Modifier = Modifier, glow: Boolean = false) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        if (glow) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x552F7CF6), Color.Transparent), center = c, radius = r * 1.0f),
                radius = r, center = c
            )
        }
        drawCircle(Color(0xFF0B0B0B), radius = r * 0.86f, center = c)
        drawCircle(Color.White, radius = r * 0.80f, center = c, style = Stroke(width = r * 0.09f))
        val spark = Path().apply {
            val s = r * 0.48f
            moveTo(c.x, c.y - s)
            quadraticBezierTo(c.x + s * 0.12f, c.y - s * 0.12f, c.x + s, c.y)
            quadraticBezierTo(c.x + s * 0.12f, c.y + s * 0.12f, c.x, c.y + s)
            quadraticBezierTo(c.x - s * 0.12f, c.y + s * 0.12f, c.x - s, c.y)
            quadraticBezierTo(c.x - s * 0.12f, c.y - s * 0.12f, c.x, c.y - s)
            close()
        }
        drawPath(
            spark,
            Brush.linearGradient(
                listOf(Color(0xFF4F8BFF), Color(0xFFB36BFF), Color(0xFFFF6B8B), Color(0xFFFFC24F)),
                start = Offset(c.x - r * 0.5f, c.y - r * 0.5f),
                end = Offset(c.x + r * 0.5f, c.y + r * 0.5f)
            )
        )
    }
}
