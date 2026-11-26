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
        titleColor = Color(0xFF0A0D12),
        subtitleColor = Color(0xFF475569)
    )
    HudTone.DEFAULT -> HudVisualPalette(
        backdrop = Color(0xFF06080E),
        primaryAccent = IchigoCyan,
        secondaryAccent = IchigoViolet,
        slashColor = IchigoCrimson,
        cardBg = Color(0xFF0E1320),
        titleColor = Color.White,
        subtitleColor = Color(0xFF94A3B8)
    )
}

/**
 * Flashy Anime Action HUD with exact 2s fade-in -> >=1s opaque hold (waiting if
 * holdUntilReady / YouTube page load is still in progress) -> 2s fade-out.
 * Displays 1 Codex highlight entry with no "Tap to skip" prompt.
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
    val scaleAnim = remember(event.id) { Animatable(if (reducedMotion) 1f else 0.72f) }
    val inkReveal = remember(event.id) { Animatable(0f) }
    val ringRotation = remember(event.id) { Animatable(0f) }
    val slashSweep = remember(event.id) { Animatable(0f) }
    val auraPulse = remember(event.id) { Animatable(0f) }
    val hudAlpha = remember(event.id) { Animatable(0f) }

    val singleCodex = remember(event.id) {
        event.codexEntries.firstOrNull()
            ?: AbsoluteMaginCodex.selectSingleCodexForAction(event.titleAbove)
    }
    val palette = remember(event.tone) { paletteForTone(event.tone) }

    LaunchedEffect(event.id, reducedMotion) {
        if (reducedMotion) {
            hudAlpha.snapTo(1f)
            scaleAnim.snapTo(1f)
            inkReveal.snapTo(1f)
            slashSweep.snapTo(1f)
            var waited = 0L
            delay(1000L)
            while (holdReadyState && waited < 10_000L) {
                delay(120L)
                waited += 120L
            }
            hudAlpha.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
            onFinished(event.id)
        } else {
            val spinJob = launch {
                while (true) {
                    ringRotation.animateTo(ringRotation.value + 360f, tween(1500, easing = LinearEasing))
                }
            }
            val auraJob = launch {
                while (true) {
                    auraPulse.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
                    auraPulse.animateTo(0f, tween(750, easing = FastOutSlowInEasing))
                }
            }
            val slashJob = launch {
                slashSweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            }
            val springJob = launch {
                scaleAnim.animateTo(
                    1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            val inkJob = launch {
                inkReveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
            }

            // 1. Exact 2-second fade-in to full opacity
            hudAlpha.animateTo(1f, tween(2000, easing = FastOutSlowInEasing))
            springJob.join()
            inkJob.join()
            slashJob.join()

            // 2. At least 1-second opaque hold; extend while YouTube/page is still loading (safety cap 12s)
            delay(1000L)
            var extraWaited = 0L
            while (holdReadyState && extraWaited < 12_000L) {
                delay(120L)
                extraWaited += 120L
            }

            // 3. Exact 2-second fade-out
            hudAlpha.animateTo(0f, tween(2000, easing = FastOutSlowInEasing))
            spinJob.cancel()
            auraJob.cancel()
            onFinished(event.id)
        }
    }

    val masterAlpha = hudAlpha.value.coerceIn(0f, 1f)
    if (masterAlpha <= 0.005f && !reducedMotion) {
        // Keep transparent host mounted during first frame of fade-in
    }
    val inkFraction = inkReveal.value.coerceIn(0f, 1f)
    val scaleVal = scaleAnim.value
    val pulseVal = auraPulse.value
    val slashVal = slashSweep.value

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(palette.backdrop.copy(alpha = masterAlpha))
            .testTag("neon_ichigo_action_hud")
    ) {
        // Full-screen Anime Energy Aura & Diagonal Getsuga Crescent Slash Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = masterAlpha }
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.44f

            // Pulsing radial core bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryAccent.copy(alpha = 0.26f + 0.16f * pulseVal),
                        palette.secondaryAccent.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = size.minDimension * (0.50f + 0.09f * pulseVal)
                ),
                center = Offset(cx, cy),
                radius = size.minDimension * 0.65f
            )

            // Expanding anime shockwave energy ring
            if (!reducedMotion) {
                val shockR = size.minDimension * (0.20f + 0.22f * pulseVal)
                drawCircle(
                    color = palette.primaryAccent.copy(alpha = (1f - pulseVal) * 0.42f),
                    radius = shockR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Radial anime focus speed-lines around outer perimeter
                val speedRayCount = 16
                val rayBase = ringRotation.value * 0.25f * (PI / 180.0)
                val innerRayR = size.minDimension * 0.44f
                val outerRayR = size.minDimension * (0.56f + 0.05f * pulseVal)
                for (i in 0 until speedRayCount) {
                    val ang = rayBase + i * (2.0 * PI / speedRayCount)
                    val rStart = Offset(
                        cx + (cos(ang) * innerRayR).toFloat(),
                        cy + (sin(ang) * innerRayR).toFloat()
                    )
                    val rEnd = Offset(
                        cx + (cos(ang) * outerRayR).toFloat(),
                        cy + (sin(ang) * outerRayR).toFloat()
                    )
                    drawLine(
                        color = (if (i % 2 == 0) palette.primaryAccent else palette.secondaryAccent)
                            .copy(alpha = 0.22f + 0.18f * pulseVal),
                        start = rStart,
                        end = rEnd,
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Diagonal Getsuga crescent slash sweep
            if (!reducedMotion && slashVal > 0.02f) {
                val slashProgress = slashVal
                val startX = w * 0.08f
                val startY = cy + h * 0.14f
                val endX = startX + (w * 0.84f) * slashProgress
                val endY = startY - (h * 0.28f) * slashProgress
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            palette.slashColor.copy(alpha = 0.78f),
                            palette.primaryAccent.copy(alpha = 0.92f),
                            Color.White.copy(alpha = 0.85f)
                        ),
                        start = Offset(startX, startY),
                        end = Offset(endX, endY)
                    ),
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = (3.5f + 2.5f * pulseVal).dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Orbiting anime energy sparks
            if (!reducedMotion) {
                val baseAngle = ringRotation.value * (PI / 180.0)
                val orbitR = size.minDimension * 0.30f
                for (i in 0 until 8) {
                    val ang = baseAngle + i * (PI / 4.0)
                    val r = orbitR * (if (i % 2 == 0) 1.0f else 0.76f)
                    val px = cx + (cos(ang) * r).toFloat()
                    val py = cy + (sin(ang) * r).toFloat()
                    val sparkColor = if (i % 2 == 0) palette.primaryAccent else palette.secondaryAccent
                    drawCircle(
                        color = sparkColor.copy(alpha = 0.65f + 0.25f * pulseVal),
                        radius = (2.5f + (i % 3)).dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    alpha = masterAlpha
                    scaleX = scaleVal
                    scaleY = scaleVal
                }
        ) {
            // Top Action Title Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.cardBg,
                border = BorderStroke(1.4.dp, palette.primaryAccent.copy(alpha = 0.65f)),
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * inkFraction) {
                        this@drawWithContent.drawContent()
                    }
                }
            ) {
                Text(
                    text = event.titleAbove,
                    fontFamily = PlayfairDisplayFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = palette.primaryAccent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            // Centered Anime Crest + Counter-Rotating Arcane Rings
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(124.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outerStroke = 4.2.dp.toPx()
                    val innerStroke = 2.4.dp.toPx()

                    // Outer primary neon arc ring (CW)
                    rotate(ringRotation.value) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    palette.primaryAccent,
                                    palette.secondaryAccent,
                                    palette.slashColor,
                                    palette.primaryAccent
                                )
                            ),
                            startAngle = 0f,
                            sweepAngle = 295f,
                            useCenter = false,
                            style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                        )
                    }

                    // Counter-rotating inner magic ring (CCW)
                    rotate(-ringRotation.value * 1.45f) {
                        val inset = 9.dp.toPx()
                        drawArc(
                            color = palette.secondaryAccent.copy(alpha = 0.85f),
                            startAngle = 20f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                            style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = palette.slashColor.copy(alpha = 0.85f),
                            startAngle = 200f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                            style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(palette.cardBg),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_absolute_magin_icon),
                        contentDescription = "Absolute Magin Crest",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (event.messageBelow.isNotBlank()) {
                Text(
                    text = event.messageBelow,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.subtitleColor,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
            } else {
                Spacer(Modifier.height(10.dp))
            }

            // Single Codex Highlight Card (never 3 cards / never 1 / 3)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.cardBg,
                border = BorderStroke(1.2.dp, palette.secondaryAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .drawWithContent {
                        clipRect(right = size.width * inkFraction) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "CODEX ${singleCodex.chapterRoman} · ${singleCodex.chapterTitle.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.primaryAccent,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = singleCodex.subsectionTitle,
                        fontFamily = PlayfairDisplayFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleColor,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = singleCodex.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.subtitleColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
