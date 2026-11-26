package com.example.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.border
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.AppSettings
import com.example.ui.components.GlowingBrandLogo
import com.example.ui.theme.IchigoCrimson
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.IchigoGold
import kotlinx.coroutines.delay

private val CURATED_ADVICE_POOL = listOf(
    "Absolute Magin delivers raw speed, zero-distraction workflow, and frictionless memory recall.",
    "Save what matters in a single tap—Local AI indexes your notes, photos, and YouTube clips instantly.",
    "Every tap is intentional. No paywalls, no bloat—just pure utility designed to get things done.",
    "Turn today's fleeting thoughts into tomorrow's organized insights with offline recall self-reminders.",
    "True focus means absolute execution. Keep your studio clean and your ideas instantly searchable."
)

@Composable
fun NeonInkWelcomeOverlay(
    displayName: String,
    avatarUri: String?,
    settings: AppSettings,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val adviceText = remember {
        CURATED_ADVICE_POOL.random()
    }

    var displayedCharCount by remember { mutableIntStateOf(0) }
    var isAccelerated by remember { mutableStateOf(false) }
    var isHolding by remember { mutableStateOf(false) }
    val alphaAnim = remember { Animatable(1f) }

    val typingDone = displayedCharCount >= adviceText.length

    // Ink typing loop
    LaunchedEffect(adviceText, isAccelerated) {
        if (!typingDone && !isHolding) {
            val charDelay = if (isAccelerated) 6L else 28L
            while (displayedCharCount < adviceText.length) {
                delay(charDelay)
                displayedCharCount++
            }
            isHolding = true
            delay(1000L) // Hold 1 second after finishing typing
            alphaAnim.animateTo(0f, animationSpec = tween(durationMillis = 420))
            onComplete()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(alphaAnim.value)
            .background(Color(0xFF05070D))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                if (!typingDone) {
                    isAccelerated = true
                } else {
                    onComplete()
                }
            }
            .testTag("neon_ink_welcome_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Neon ambient glow background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(IchigoCyan.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(w * 0.2f, h * 0.25f),
                    radius = w * 0.75f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF2A5F).copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(w * 0.82f, h * 0.78f),
                    radius = w * 0.7f
                )
            )
        }

        val haloSpin = if (settings.reducedMotion) 0f else {
            val inf = rememberInfiniteTransition(label = "ink_welcome_halo")
            inf.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Restart),
                label = "halo_rot"
            ).value
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.widthIn(max = 440.dp)
            ) {
                Box(
                    modifier = Modifier.size(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .rotate(haloSpin)
                    ) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(IchigoCyan, IchigoCrimson, IchigoGold, IchigoCyan)
                            ),
                            radius = size.minDimension * 0.48f,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    if (!avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(avatarUri, context) {
                                ImageRequest.Builder(context).data(avatarUri).build()
                            },
                            contentDescription = "User profile picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFF0E1B2E), Color(0xFF280D2B)))
                                )
                                .border(1.5.dp, IchigoCyan.copy(alpha = 0.75f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            GlowingBrandLogo(size = 86.dp, cornerRadius = 43.dp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = IchigoCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = IchigoCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "WELCOME BACK",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.6.sp,
                            color = IchigoCyan
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = displayName.ifBlank { "Creator" },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                Surface(
                    color = Color(0xFF0E1320).copy(alpha = 0.90f),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(
                        1.2.dp,
                        Brush.linearGradient(listOf(IchigoCyan, IchigoCrimson.copy(alpha = 0.65f), IchigoGold))
                    ),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = IchigoCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Absolute Magin · Memory Vault",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = IchigoCyan
                            )
                        }

                        Text(
                            text = adviceText.take(displayedCharCount) + if (!typingDone) "▌" else "",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFF4F7FC),
                            lineHeight = 24.sp
                        )

                        if (!typingDone) {
                            Text(
                                text = "Tap anywhere to speed up",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }

            Text(
                text = "made by absolute magin",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.5.sp,
                color = Color.White.copy(alpha = 0.28f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            )
        }
    }
}
