package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.IchigoCrimson
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.IchigoViolet
import com.example.ui.theme.PlayfairDisplayFontFamily
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

/**
 * Centered Ichigo Emblem HUD with smooth neon ring lighting and ink-written status text
 * rendered above and below on actions across the app and Settings.
 * Completely non-blocking to touch events.
 */
@Composable
fun NeonIchigoActionHud(
    event: ActionPulseEvent?,
    reducedMotion: Boolean = false,
    majorDurationSeconds: Int = 5,
    minorDurationSeconds: Int = 5,
    minorDismissable: Boolean = false,
    onFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (event == null) return

    val isMajor = event.isMajorTransition
    val durationSec = if (isMajor) majorDurationSeconds.coerceIn(1, 10) else minorDurationSeconds.coerceIn(1, 10)
    val totalDurationMs = durationSec * 1000L
    val canSkip = isMajor || minorDismissable

    val progress = remember(event.id) { Animatable(0f) }
    val inkReveal = remember(event.id) { Animatable(0f) }
    val ringRotation = remember(event.id) { Animatable(0f) }
    val hudAlpha = remember(event.id) { Animatable(0f) }
    var codexIndex by remember(event.id) { androidx.compose.runtime.mutableIntStateOf(0) }

    val entries = event.codexEntries.ifEmpty {
        listOf(
            CodexEntryHighlight("I", "The Architecture of Unconditional Sovereignty", "Beyond Incantation and Conduit", "Pure ontological authority where the practitioner becomes the source of magic itself."),
            CodexEntryHighlight("II", "The Aesthetic of Luminous Majesty", "Luminous Stillness in Motion", "Visual grandeur expressed not through noise, but total composure."),
            CodexEntryHighlight("III", "The Burden of Omnipotence", "When Restraint Becomes the True Test", "Strength without limit shifts conflict inward toward ethics, empathy, and remembrance.")
        )
    }

    val dismissAction = {
        onFinished(event.id)
    }

    LaunchedEffect(event.id, reducedMotion, totalDurationMs) {
        if (reducedMotion) {
            hudAlpha.snapTo(1f)
            progress.snapTo(1f)
            inkReveal.snapTo(1f)
            delay(minOf(totalDurationMs, 2000L))
            hudAlpha.snapTo(0f)
            dismissAction()
        } else {
            val fadeInJob = launch {
                hudAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
            }
            val logoScaleJob = launch {
                progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            }
            val inkJob = launch {
                inkReveal.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
            val spinJob = launch {
                while (true) {
                    ringRotation.animateTo(ringRotation.value + 360f, tween(1800, easing = LinearEasing))
                }
            }

            // Cycle Codex entries evenly across hold window
            val sliceTime = totalDurationMs / maxOf(1, entries.size)
            val cycleJob = launch {
                for (i in 1 until entries.size) {
                    delay(sliceTime)
                    codexIndex = i
                }
            }

            fadeInJob.join()
            logoScaleJob.join()
            inkJob.join()

            delay(maxOf(200L, totalDurationMs - 900L))
            spinJob.cancel()
            cycleJob.cancel()

            hudAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            dismissAction()
        }
    }

    val scaleVal = 0.86f + (0.14f * progress.value)
    val inkFraction = inkReveal.value.coerceIn(0f, 1f)
    val masterAlpha = hudAlpha.value.coerceIn(0f, 1f)

    if (masterAlpha <= 0.01f) return

    val currentCodex = entries[codexIndex.coerceIn(0, entries.size - 1)]

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(if (isMajor) Color.Black.copy(alpha = masterAlpha) else Color.Transparent)
            .then(
                if (isMajor && canSkip) {
                    Modifier.clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = dismissAction
                    )
                } else {
                    Modifier
                }
            )
            .testTag("neon_ichigo_action_hud")
    ) {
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
                .then(
                    if (!isMajor && canSkip) {
                        Modifier.clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = dismissAction
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // Top Status Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isMajor) Color(0xEE0A0F1A) else Color(0xDB0A0F1A),
                border = androidx.compose.foundation.BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.45f)),
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * inkFraction) {
                        this@drawWithContent.drawContent()
                    }
                }
            ) {
                Text(
                    text = event.titleAbove,
                    fontFamily = PlayfairDisplayFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = IchigoCyan,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Centered Ichigo Emblem + Rotating Neon Arc Ring
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(104.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = ringRotation.value }
                ) {
                    val stroke = 4.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                IchigoCyan.copy(alpha = 0.42f),
                                IchigoViolet.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        ),
                        radius = size.minDimension * 0.58f
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                IchigoCyan,
                                IchigoViolet,
                                IchigoCrimson,
                                IchigoCyan
                            )
                        ),
                        startAngle = 0f,
                        sweepAngle = 310f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0F1A)),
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

            Spacer(Modifier.height(16.dp))

            // Underneath: Cycling Codex Entries Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isMajor) Color(0xF20A0F1A) else Color(0xD90A0F1A),
                border = androidx.compose.foundation.BorderStroke(1.dp, IchigoViolet.copy(alpha = 0.45f)),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .drawWithContent {
                        clipRect(right = size.width * inkFraction) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                AnimatedContent(
                    targetState = codexIndex.coerceIn(0, entries.size - 1),
                    transitionSpec = {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                    },
                    label = "codex_cycle_transition"
                ) { activeIdx ->
                    val entry = entries[activeIdx]
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "CODEX ${entry.chapterRoman} · ${entry.chapterTitle.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = IchigoCyan,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = IchigoViolet.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "${activeIdx + 1} / ${entries.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = entry.subsectionTitle,
                            fontFamily = PlayfairDisplayFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = entry.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (canSkip) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (isMajor) "Tap anywhere to skip" else "Tap HUD to skip",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.58f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
