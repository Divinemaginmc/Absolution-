package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.IchigoCrimson
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.IchigoViolet
import com.example.ui.theme.PlayfairDisplayFontFamily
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
    onFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (event == null) return

    val progress = remember(event.id) { Animatable(0f) }
    val inkReveal = remember(event.id) { Animatable(0f) }
    val ringRotation = remember(event.id) { Animatable(0f) }
    val hudAlpha = remember(event.id) { Animatable(0f) }

    LaunchedEffect(event.id, reducedMotion) {
        if (reducedMotion) {
            hudAlpha.snapTo(1f)
            progress.snapTo(1f)
            inkReveal.snapTo(1f)
            delay(700L)
            hudAlpha.snapTo(0f)
            onFinished(event.id)
        } else {
            val fadeInJob = launch {
                hudAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
            }
            val logoScaleJob = launch {
                progress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            }
            val inkJob = launch {
                inkReveal.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            }
            val spinJob = launch {
                ringRotation.animateTo(240f, tween(1350, easing = LinearEasing))
            }
            fadeInJob.join()
            logoScaleJob.join()
            inkJob.join()
            delay(560L)
            hudAlpha.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            spinJob.cancel()
            onFinished(event.id)
        }
    }

    val scaleVal = 0.80f + (0.20f * progress.value)
    val inkFraction = inkReveal.value.coerceIn(0f, 1f)
    val masterAlpha = hudAlpha.value.coerceIn(0f, 1f)

    if (masterAlpha <= 0.01f) return

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .alpha(masterAlpha)
            .testTag("neon_ichigo_action_hud")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    scaleX = scaleVal
                    scaleY = scaleVal
                }
        ) {
            // Ink-Written Status Title ABOVE
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC0A0F1A),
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Centered Ichigo Logo + Animated Neon Lighting Ring
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(92.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = ringRotation.value }
                ) {
                    val stroke = 3.5.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                IchigoCyan.copy(alpha = 0.34f),
                                IchigoCrimson.copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        ),
                        radius = size.minDimension * 0.56f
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
                        sweepAngle = 300f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0F1A)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_absolute_magin_icon),
                        contentDescription = "Absolute Magin Neon Pulse",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Ink-Written Detail BELOW
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xC80A0F1A),
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * inkFraction) {
                        this@drawWithContent.drawContent()
                    }
                }
            ) {
                Text(
                    text = event.messageBelow,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }
        }
    }
}
