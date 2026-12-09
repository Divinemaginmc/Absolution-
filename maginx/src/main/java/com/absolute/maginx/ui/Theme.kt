package com.absolute.maginx.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.R

/** App chrome follows appearance; the interactive Termux canvas retains its own selected theme. */
object Mx {
    private val darkState = mutableStateOf(true)
    val isDark: Boolean get() = darkState.value
    internal fun setDark(dark: Boolean) { darkState.value = dark }
    val Bg get() = if (isDark) Color(0xFF101010) else Color(0xFFFAF9F7)
    val Surface get() = if (isDark) Color(0xFF1C1C1C) else Color(0xFFF0EEEB)
    val Surface2 get() = if (isDark) Color(0xFF292929) else Color(0xFFE6E3DF)
    val Pill get() = if (isDark) Color(0xFF303030) else Color(0xFFE6E3DF)
    val Line get() = if (isDark) Color(0xFF383838) else Color(0xFFD2CECA)
    val Text get() = if (isDark) Color(0xFFEFEFEE) else Color(0xFF242321)
    val Sub get() = if (isDark) Color(0xFFB4B2AE) else Color(0xFF635F5B)
    val Faint get() = if (isDark) Color(0xFF918E89) else Color(0xFF77716C)
    val Blue = Color(0xFF2F7CF6)
    val BlueSoft = Color(0xFF1E3A66)
    val Danger = Color(0xFFFF6B6B)
    val UserBubble get() = if (isDark) Color(0xFF292829) else Color(0xFFE9E6E2)
    val Brand = Color(0xFF2F7CF6)
    val Teal = Color(0xFF2F7CF6)
    val Ok = Color(0xFF34C759)
}

/** Persisted values are stable; unknown values behave like System. */
fun appearanceDark(mode: String, systemDark: Boolean): Boolean = when (mode) {
    "light" -> false
    "dark" -> true
    else -> systemDark
}

private val type = Typography(
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun MxTheme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = appearanceDark(mode, isSystemInDarkTheme())
    SideEffect { Mx.setDark(dark) }
    val scheme = if (dark) darkColorScheme(
        primary = Mx.Blue, onPrimary = Color.White, background = Color(0xFF101010), onBackground = Color(0xFFEFEFEE),
        surface = Color(0xFF1C1C1C), onSurface = Color(0xFFEFEFEE), surfaceVariant = Color(0xFF292929),
        onSurfaceVariant = Color(0xFFB4B2AE), outline = Color(0xFF383838), error = Mx.Danger
    ) else lightColorScheme(
        primary = Color(0xFF8C3035), onPrimary = Color.White, background = Color(0xFFFAF9F7), onBackground = Color(0xFF242321),
        surface = Color(0xFFF0EEEB), onSurface = Color(0xFF242321), surfaceVariant = Color(0xFFE6E3DF),
        onSurfaceVariant = Color(0xFF635F5B), outline = Color(0xFFD2CECA), error = Color(0xFFB3261E)
    )
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}

/** MAGIN X's face — the anime terminal boy the owner picked. Used on splash, welcome and voice mode. */
@Composable
fun MxFace(size: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.mx_face),
        contentDescription = "MAGIN X",
        modifier = modifier.size(size).clip(CircleShape),
        contentScale = ContentScale.Crop
    )
}

private val PIXELS: Map<Char, List<String>> = mapOf(
    'M' to listOf("X...X", "XX.XX", "X.X.X", "X...X", "X...X"),
    'A' to listOf(".XXX.", "X...X", "XXXXX", "X...X", "X...X"),
    'G' to listOf(".XXXX", "X....", "X..XX", "X...X", ".XXX."),
    'I' to listOf("XXX", ".X.", ".X.", ".X.", "XXX"),
    'N' to listOf("X...X", "XX..X", "X.X.X", "X..XX", "X...X"),
    ' ' to listOf("..", "..", "..", "..", ".."),
    'X' to listOf("X...X", ".X.X.", "..X..", ".X.X.", "X...X")
)

/**
 * The wordmark, hand-drawn as a pixel font (no font asset needed): blocky red glyphs with a dark-red
 * echo and a cyan ghost — the glitch look the owner drew. ~34 columns wide, 5 tall.
 */
@Composable
fun PixelWordmark(height: Dp, modifier: Modifier = Modifier, red: Boolean = false) {
    Canvas(modifier.width((height / 5f) * 34f).height(height)) {
        val p = size.height / 5f
        val gap = p * 0.14f
        val layers: List<Pair<Color, Offset>> = if (red) listOf(
            Color(0xFF521214) to Offset(p * 0.30f, p * 0.26f),
            Color(0xFFFF8585).copy(alpha = 0.25f) to Offset(-p * 0.22f, -p * 0.18f),
            Color(0xFFE34B50) to Offset(0f, 0f)
        ) else listOf(
            Color(0xFF12275A) to Offset(p * 0.30f, p * 0.26f),
            Color(0xFF19C6D1).copy(alpha = 0.22f) to Offset(-p * 0.22f, -p * 0.18f),
            Mx.Brand to Offset(0f, 0f)
        )
        var col = 0f
        for (ch in "MAGIN X") {
            val rows = PIXELS[ch] ?: continue
            for ((r, row) in rows.withIndex()) for ((c, cell) in row.withIndex()) {
                if (cell != 'X') continue
                for ((color, off) in layers) {
                    drawRect(
                        color,
                        topLeft = Offset((col + c) * p + off.x, r * p + off.y),
                        size = Size(p - gap, p - gap)
                    )
                }
            }
            col += rows[0].length + 1
        }
    }
}
