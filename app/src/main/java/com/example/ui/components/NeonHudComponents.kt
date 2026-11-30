package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.model.ActionPulseEvent
import com.example.model.CodexEntryHighlight
import com.example.model.HudTone
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.IchigoCrimson
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.IchigoGold
import com.example.ui.theme.IchigoViolet
import com.example.ui.theme.PlayfairDisplayFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ensures full-screen Dialog windows keep system status and navigation bars hidden
 * cleanly using WindowInsetsControllerCompat sticky transient bars.
 */
@Composable
fun ImmersiveDialogSystemBarsEffect() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

/**
 * Small crisp 4-point Gemini-style sparkle bot emblem drawn smoothly on Canvas.
 */
@Composable
fun GeminiSparkleBotIcon(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.46f
        val cy = h * 0.52f
        val r = w * 0.42f

        val mainSpark = Path().apply {
            moveTo(cx, cy - r)
            quadraticTo(cx, cy, cx + r, cy)
            quadraticTo(cx, cy, cx, cy + r)
            quadraticTo(cx, cy, cx - r, cy)
            quadraticTo(cx, cy, cx, cy - r)
            close()
        }
        drawPath(
            path = mainSpark,
            brush = Brush.linearGradient(
                colors = listOf(GoogleBlue, IchigoCyan, IchigoViolet, primary),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        val sx = w * 0.80f
        val sy = h * 0.22f
        val sr = w * 0.16f
        val miniSpark = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(path = miniSpark, color = IchigoCyan)
    }
}

private data class HudVisualPalette(
    val backdrop: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val slashColor: Color,
    val cardBg: Color,
    val titleColor: Color,
    val subtitleColor: Color
)

private fun paletteForTone(tone: HudTone): HudVisualPalette = when (tone) {
    HudTone.YOUTUBE_RED -> HudVisualPalette(
        backdrop = Color(0xFF180409),
        primaryAccent = Color(0xFFFF2E55),
        secondaryAccent = Color(0xFFFFB703),
        slashColor = Color(0xFFFF4D6D),
        cardBg = Color(0xFF230810),
        titleColor = Color.White,
        subtitleColor = Color(0xFFFCA5A5)
    )
    HudTone.MEMORIES_PURPLE -> HudVisualPalette(
        backdrop = Color(0xFF140726),
        primaryAccent = Color(0xFFB366FF),
        secondaryAccent = IchigoCyan,
        slashColor = Color(0xFFD946EF),
        cardBg = Color(0xFF1E0C38),
        titleColor = Color.White,
        subtitleColor = Color(0xFFD8B4FE)
    )
    HudTone.PLUS_WHITE -> HudVisualPalette(
        backdrop = Color(0xFFFFFFFF),
        primaryAccent = Color(0xFF6D28D9),
        secondaryAccent = Color(0xFF0891B2),
        slashColor = Color(0xFFEC4899),
        cardBg = Color(0xFFF3F6FC),
        titleColor = Color(0xFF0E0818),
        subtitleColor = Color(0xFF475569)
    )
    HudTone.DEFAULT -> HudVisualPalette(
        backdrop = Color(0xFF0A0612),
        primaryAccent = IchigoCyan,
        secondaryAccent = IchigoViolet,
        slashColor = IchigoCrimson,
        cardBg = Color(0xFF0E1320),
        titleColor = Color.White,
        subtitleColor = Color(0xFF94A3B8)
    )
}

/**
 * Ink-splash action HUD shown when a major screen opens (Settings, Magin AI, YouTube, ...).
 *
 * Replaces the old 2-second opaque "energy ring" overlay that spun, bounced and blocked the screen.
 * It's now a short (~1.3s), translucent, non-blocking ink moment:
 *  1. A drop of neon ink blooms from the centre with a wet, wobbling edge and flicks droplets.
 *  2. A tapered brush stroke paints itself under the title while the title is "inked" in.
 *  3. Everything dissolves with an ease-in fade.
 * If [isHoldingUntilReady] (YouTube still loading) the ink gently breathes until ready (max 12s).
 */
@Composable
fun NeonIchigoActionHud(
    event: ActionPulseEvent?,
    reducedMotion: Boolean = false,
    majorDurationSeconds: Int = 5,
    minorDurationSeconds: Int = 5,
    minorDismissable: Boolean = false,
    isHoldingUntilReady: Boolean = false,
    onFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (event == null) return

    val holdReadyState by rememberUpdatedState(isHoldingUntilReady)
    val palette = remember(event.tone) { paletteForTone(event.tone) }
    val bloom = remember(event.id) { Animatable(0f) }
    val brush = remember(event.id) { Animatable(0f) }
    val ink = remember(event.id) { Animatable(0f) }
    val breathe = remember(event.id) { Animatable(0f) }
    val master = remember(event.id) { Animatable(1f) }
    val seed = remember(event.id) { ((event.id % 1000L).toFloat() / 1000f) * 6.28f }

    LaunchedEffect(event.id, reducedMotion) {
        if (reducedMotion) {
            bloom.snapTo(1f); brush.snapTo(1f); ink.snapTo(1f)
            delay(700L)
        } else {
            launch { bloom.animateTo(1f, tween(620, easing = InkMotion.EaseOut)) }
            launch { delay(140L); brush.animateTo(1f, tween(560, easing = InkMotion.EaseOut)) }
            launch { delay(200L); ink.animateTo(1f, tween(520, easing = InkMotion.EaseOut)) }
            delay(950L)
        }
        var waited = 0L
        if (holdReadyState) {
            val breatheJob = launch {
                while (true) {
                    breathe.animateTo(1f, tween(900, easing = InkMotion.EaseInOut))
                    breathe.animateTo(0f, tween(900, easing = InkMotion.EaseInOut))
                }
            }
            while (holdReadyState && waited < 12_000L) {
                delay(100L)
                waited += 100L
            }
            breatheJob.cancel()
        }
        master.animateTo(0f, tween(if (reducedMotion) 220 else 420, easing = InkMotion.EaseIn))
        onFinished(event.id)
    }

    val alpha = master.value.coerceIn(0f, 1f)
    val b = bloom.value
    val br = brush.value
    val inkP = ink.value
    val breath = breathe.value

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .testTag("neon_ichigo_action_hud")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val minDim = size.minDimension

            // Soft translucent veil so the ink reads on any screen (never fully opaque).
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(palette.backdrop.copy(alpha = 0.62f * b), palette.backdrop.copy(alpha = 0.18f * b)),
                    center = Offset(cx, cy),
                    radius = maxOf(w, h) * 0.75f
                )
            )

            // Outer neon glow behind the drop.
            val glowR = minDim * (0.42f + 0.04f * breath) * b
            if (glowR > 1f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(palette.primaryAccent.copy(alpha = 0.30f), palette.secondaryAccent.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset(cx, cy)
                )
            }

            // The ink drop: organic wobbling edge that calms as it settles.
            val r = minDim * (0.27f + 0.012f * breath) * b
            if (r > 1f) {
                val wobble = r * (0.10f * (1f - b) + 0.025f + 0.01f * breath)
                val blob = Path()
                val steps = 90
                for (k in 0..steps) {
                    val a = (k.toFloat() / steps) * 2f * PI.toFloat()
                    val n = sin(a * 3f + seed) * 0.55f + sin(a * 5f + seed * 1.9f) * 0.30f + sin(a * 9f + seed * 0.7f) * 0.15f
                    val rr = r + wobble * n
                    val x = cx + rr * cos(a)
                    val y = cy + rr * sin(a)
                    if (k == 0) blob.moveTo(x, y) else blob.lineTo(x, y)
                }
                blob.close()
                drawPath(
                    path = blob,
                    brush = Brush.radialGradient(
                        listOf(palette.cardBg.copy(alpha = 0.96f), palette.backdrop.copy(alpha = 0.92f)),
                        center = Offset(cx, cy - r * 0.2f),
                        radius = r * 1.2f
                    )
                )
                drawPath(
                    path = blob,
                    brush = Brush.sweepGradient(
                        listOf(palette.primaryAccent, palette.slashColor, palette.secondaryAccent, palette.primaryAccent),
                        center = Offset(cx, cy)
                    ),
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Flicked droplets that fly out and shrink as the drop lands.
                for (k in 0 until 11) {
                    val a = seed + k * 2.39996f // golden angle spread
                    val dist = r * (1.12f + 0.55f * ((k * 37 % 11) / 11f)) * (0.6f + 0.4f * b)
                    val dr = (2.2f + (k % 3) * 1.4f).dp.toPx() * (1.15f - 0.55f * b)
                    val dc = if (k % 2 == 0) palette.primaryAccent else palette.slashColor
                    drawCircle(
                        color = dc.copy(alpha = 0.85f * (1f - 0.35f * b)),
                        radius = dr,
                        center = Offset(cx + dist * cos(a), cy + dist * sin(a))
                    )
                }
            }

            // Tapered calligraphy brush stroke under the title.
            if (br > 0.01f) {
                val sx = cx - minDim * 0.24f
                val len = minDim * 0.48f * br
                val sy = cy + 23.dp.toPx()
                val maxW = 5.5.dp.toPx()
                val top = Path()
                val segs = 40
                for (k in 0..segs) {
                    val u = k.toFloat() / segs
                    val x = sx + len * u
                    val y = sy - sin(u * PI.toFloat()) * 4.dp.toPx() - maxW * sin(u * PI.toFloat()) * (0.4f + 0.6f * (1f - u))
                    if (k == 0) top.moveTo(x, y) else top.lineTo(x, y)
                }
                for (k in segs downTo 0) {
                    val u = k.toFloat() / segs
                    val x = sx + len * u
                    val y = sy - sin(u * PI.toFloat()) * 4.dp.toPx() + maxW * 0.35f * sin(u * PI.toFloat())
                    top.lineTo(x, y)
                }
                top.close()
                drawPath(
                    path = top,
                    brush = Brush.horizontalGradient(
                        listOf(palette.primaryAccent, palette.slashColor, palette.secondaryAccent),
                        startX = sx,
                        endX = sx + minDim * 0.48f
                    )
                )
            }
        }

        // Title "inked" in left-to-right with a soft lift; subtitle follows.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .padding(bottom = 18.dp)
                .graphicsLayer { translationY = (1f - inkP) * 10.dp.toPx() }
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_absolute_magin_icon),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        val s = 0.85f + 0.15f * b
                        scaleX = s
                        scaleY = s
                        this.alpha = b
                    }
                    .clip(CircleShape)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = event.titleAbove,
                fontFamily = PlayfairDisplayFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = palette.titleColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * inkP) { this@drawWithContent.drawContent() }
                }
            )
            if (event.messageBelow.isNotBlank()) {
                Spacer(Modifier.height(22.dp))
                Text(
                    text = event.messageBelow,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.subtitleColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .graphicsLayer { this.alpha = ((inkP - 0.35f) / 0.65f).coerceIn(0f, 1f) }
                )
            }
        }
    }
}
