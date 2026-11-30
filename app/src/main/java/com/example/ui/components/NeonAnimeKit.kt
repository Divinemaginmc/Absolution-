package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Shared palette for the neon-anime surfaces (Magin AI, Settings, Profile), taken from the
 * reference mockups: near-black glass, soft magenta / violet / cyan / lime glows.
 */
object NeonInk {
    val Bg = Color(0xFF07050D)
    val BgDeep = Color(0xFF040309)
    val Panel = Color(0xFF14111D)
    val PanelHigh = Color(0xFF1C1828)
    val PanelGlass = Color(0xD9161220)
    val Hairline = Color(0x22FFFFFF)
    val Magenta = Color(0xFFFF3DA8)
    val Violet = Color(0xFF9D5CFF)
    val Cyan = Color(0xFF2BE4FF)
    val Lime = Color(0xFF7DFFAF)
    val Amber = Color(0xFFFFB84D)
    val TextHigh = Color(0xFFF5F2FF)
    val TextLow = Color(0xFFA7A1BC)

    val AccentBrush: Brush get() = Brush.linearGradient(listOf(Magenta, Violet, Cyan))
    val SendBrush: Brush get() = Brush.linearGradient(listOf(Magenta, Violet))
}

/**
 * Motion language: everything eases out like ink settling on paper. No overshoot or bouncy
 * springs, which made the old transitions read as stiff and mechanical.
 */
object InkMotion {
    /** easeOutQuint: fast start, long silky settle. */
    val EaseOut: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    /** Gentle accelerate for exits. */
    val EaseIn: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    /** Symmetric, for breathing/looping motion. */
    val EaseInOut: Easing = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

    const val REVEAL_MS = 520
}

/**
 * An organic "ink drop" clip shape: a circle whose edge wobbles like wet ink, grown from [origin]
 * (fractions of the box) to cover the whole box at progress = 1.
 */
class InkBlobShape(
    private val progress: Float,
    private val origin: Offset = Offset(0.5f, 0.5f),
    private val seed: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width * origin.x
        val cy = size.height * origin.y
        val maxR = hypot(
            maxOf(cx, size.width - cx).toDouble(),
            maxOf(cy, size.height - cy).toDouble()
        ).toFloat() * 1.12f
        val r = maxR * progress.coerceIn(0f, 1f)
        val path = Path()
        val steps = 72
        // The wobble fades out as the drop spreads, so the final edge is clean.
        val wobble = r * 0.07f * (1f - progress).coerceIn(0f, 1f)
        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * 2f * PI.toFloat()
            val n = sin(a * 3f + seed) * 0.6f + sin(a * 7f + seed * 1.7f) * 0.4f
            val rr = r + wobble * n
            val x = cx + rr * kotlin.math.cos(a)
            val y = cy + rr * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Reveals [content] with a spreading ink drop the first time it is composed (per [key]).
 * The clip is dropped once the reveal completes so WebViews / video surfaces aren't clipped.
 */
@Composable
fun InkRevealBox(
    key: Any?,
    modifier: Modifier = Modifier,
    origin: Offset = Offset(0.5f, 0.92f),
    enabled: Boolean = true,
    durationMillis: Int = InkMotion.REVEAL_MS,
    content: @Composable BoxScope.() -> Unit
) {
    val progress = remember(key) { Animatable(if (enabled) 0f else 1f) }
    val seed = remember(key) { (key.hashCode() % 628) / 100f }
    LaunchedEffect(key, enabled) {
        if (enabled) progress.animateTo(1f, tween(durationMillis, easing = InkMotion.EaseOut))
        else progress.snapTo(1f)
    }
    val p = progress.value
    Box(
        modifier = modifier.then(
            if (p < 0.999f) {
                Modifier.graphicsLayer {
                    clip = true
                    shape = InkBlobShape(p, origin, seed)
                    alpha = (0.35f + p * 1.3f).coerceAtMost(1f)
                }
            } else Modifier
        ),
        content = content
    )
}

/** Fades + lifts content in once (per [key]) with the ink easing: used for chat bubbles and cards. */
@Composable
fun InkRiseIn(
    key: Any?,
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    content: @Composable BoxScope.() -> Unit
) {
    val t = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        t.animateTo(1f, tween(460, delayMillis = delayMillis, easing = InkMotion.EaseOut))
    }
    Box(
        modifier = modifier.graphicsLayer {
            val v = t.value
            alpha = v
            translationY = (1f - v) * 14.dp.toPx()
            val s = 0.97f + 0.03f * v
            scaleX = s
            scaleY = s
        },
        content = content
    )
}

/** Dark, edge-to-edge Material colour scheme matching the neon-anime references. */
@Composable
fun NeonAnimeTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val scheme = remember(base) {
        darkColorScheme(
            primary = NeonInk.Cyan,
            onPrimary = Color(0xFF00141A),
            primaryContainer = Color(0xFF2A1745),
            onPrimaryContainer = NeonInk.TextHigh,
            secondary = NeonInk.Magenta,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF3A1230),
            onSecondaryContainer = NeonInk.TextHigh,
            tertiary = NeonInk.Lime,
            onTertiary = Color(0xFF00210F),
            background = NeonInk.Bg,
            onBackground = NeonInk.TextHigh,
            surface = NeonInk.Panel,
            onSurface = NeonInk.TextHigh,
            surfaceVariant = NeonInk.PanelHigh,
            onSurfaceVariant = NeonInk.TextLow,
            surfaceContainerLowest = NeonInk.BgDeep,
            surfaceContainerLow = Color(0xFF110E19),
            surfaceContainer = NeonInk.Panel,
            surfaceContainerHigh = NeonInk.PanelHigh,
            surfaceContainerHighest = Color(0xFF242034),
            outline = Color(0x55FFFFFF),
            outlineVariant = NeonInk.Hairline,
            error = Color(0xFFFF6B8B),
            errorContainer = Color(0xFF3B0E1C),
            onErrorContainer = Color(0xFFFFD9E0),
            inverseSurface = NeonInk.TextHigh,
            inverseOnSurface = NeonInk.Bg,
            scrim = Color.Black
        )
    }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides NeonInk.TextHigh,
            content = content
        )
    }
}

/**
 * Near-black canvas with slowly drifting neon ink glows and an optional anime art banner at the
 * top that dissolves into the dark (like the reference profile/landing screens).
 */
@Composable
fun NeonAnimeBackdrop(
    modifier: Modifier = Modifier,
    @DrawableRes bannerRes: Int? = null,
    bannerHeight: Dp = 260.dp,
    bannerAlpha: Float = 0.55f,
    content: @Composable BoxScope.() -> Unit
) {
    val drift = rememberInfiniteTransition(label = "neon_backdrop_drift")
    val t by drift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "neon_backdrop_t"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NeonInk.Bg)
    ) {
        if (bannerRes != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeight)
            ) {
                Image(
                    painter = painterResource(bannerRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = bannerAlpha,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to NeonInk.Bg.copy(alpha = 0.25f),
                                0.55f to NeonInk.Bg.copy(alpha = 0.55f),
                                1f to NeonInk.Bg
                            )
                        )
                )
            }
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val a = t * 2f * PI.toFloat()
            fun glow(color: Color, cx: Float, cy: Float, r: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color, Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
            }
            val w = size.width
            val h = size.height
            glow(NeonInk.Magenta.copy(alpha = 0.16f), w * (0.12f + 0.06f * sin(a)), h * (0.30f + 0.04f * sin(a * 2f)), w * 0.75f)
            glow(NeonInk.Cyan.copy(alpha = 0.10f), w * (0.92f + 0.05f * sin(a + 2f)), h * (0.62f + 0.05f * sin(a + 1f)), w * 0.70f)
            glow(NeonInk.Lime.copy(alpha = 0.06f), w * (0.40f + 0.08f * sin(a + 4f)), h * (0.96f + 0.02f * sin(a * 2f + 3f)), w * 0.65f)
        }
        content()
    }
}

/** Glass card with a hairline gradient rim that brightens to [accent] when given. */
@Composable
fun NeonGlassCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    corner: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    val rim = if (accent != null) {
        Brush.linearGradient(listOf(accent.copy(alpha = 0.75f), Color.White.copy(alpha = 0.06f), accent.copy(alpha = 0.25f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)))
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(NeonInk.PanelGlass)
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.035f), Color.Transparent)
                )
            )
            .border(BorderStroke(1.dp, rim), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

/** Round gradient orb holding an icon, used for list leading icons and headers. */
@Composable
fun NeonIconOrb(
    icon: ImageVector,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(Brush.linearGradient(colors.map { it.copy(alpha = 0.22f) }))
            .border(1.dp, Brush.linearGradient(colors.map { it.copy(alpha = 0.7f) }), RoundedCornerShape(size * 0.34f))
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = colors.first(), modifier = Modifier.size(iconSize))
    }
}

/** Big bold title where one word glows in the accent gradient ("Magin **AI**"). */
@Composable
fun NeonAccentTitle(
    lead: String,
    accent: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 26.sp,
    accentBrush: Brush = Brush.linearGradient(listOf(NeonInk.Lime, NeonInk.Cyan))
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = NeonInk.TextHigh)) { append(lead) }
            withStyle(SpanStyle(brush = accentBrush)) { append(accent) }
        },
        style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.ExtraBold, lineHeight = fontSize * 1.15f),
        modifier = modifier
    )
}

/** Three ink drops that swell in sequence: a soft "thinking" indicator. */
@Composable
fun InkTypingDots(modifier: Modifier = Modifier, color: Color = NeonInk.Cyan) {
    val tr = rememberInfiniteTransition(label = "ink_typing")
    val t by tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "ink_typing_t"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        repeat(3) { i ->
            val phase = ((t - i * 0.18f) % 1f + 1f) % 1f
            val k = InkMotion.EaseInOut.transform(if (phase < 0.5f) phase * 2f else (1f - phase) * 2f)
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        val s = 0.6f + 0.5f * k
                        scaleX = s
                        scaleY = s
                        alpha = 0.35f + 0.65f * k
                    }
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color.White, color)))
            )
        }
    }
}

/** Small rounded label chip in the reference style. */
@Composable
fun NeonChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
