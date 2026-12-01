package com.example.ui.chat

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.magin.MaginAction
import com.example.ai.magin.MaginEmotion
import com.example.ai.magin.MaginX

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Default words for the 3D sign a mob raises (the chat itself never gets text stamps). */
fun signFor(event: RefereeEvent, badge: String?): String? {
    val b = badge?.trim().orEmpty().takeIf { it.length in 2..26 }
    return when (event) {
        RefereeEvent.COOL_VIBE -> b?.let { if (it.contains("😎")) it else "😎 $it" } ?: "😎 CERTIFIED COOL"
        RefereeEvent.ROAST_WIN -> b?.let { if (it.contains("🔥")) it else "🔥 $it" } ?: "🔥 THAT'S HOT"
        RefereeEvent.CAP_DETECTED -> "🧢 CAP"
        RefereeEvent.RESPECT -> "🫡 RESPECT"
        else -> null
    }
}

/**
 * Turns every referee verdict into a 3D mob performance on the [MobStage], aimed at the exact
 * bubble on screen. Replaces the old flat Canvas overlay.
 */
@Composable
fun MobRefereeDirector(
    controller: MaginRefereeController,
    bubbleBounds: Map<String, Rect>,
    rootTop: Float,
    headerBottomPx: Float,
    inputTopPx: Float,
    isOutgoing: (String) -> Boolean,
    soundOn: Boolean
) {
    val latestSound by rememberUpdatedState(soundOn)
    val latestBounds by rememberUpdatedState(bubbleBounds)
    val nonce = controller.fxNonce
    LaunchedEffect(nonce) {
        if (nonce == 0) return@LaunchedEffect
        val v = controller.lastFx ?: return@LaunchedEffect
        if (v.event == RefereeEvent.NONE) return@LaunchedEffect
        val r = latestBounds[v.targetMessageId]?.let { Rect(it.left, it.top + rootTop, it.right, it.bottom + rootTop) }
        val snap = runCatching { MaginEmotion.currentSnapshot() }.getOrNull()
        val savage = v.event == RefereeEvent.ROAST_WIN && ((snap?.arousal ?: 0.5f) > 0.3f || Math.random() < 0.65)
        MobStage.play(
            event = v.event.name,
            messageId = v.targetMessageId,
            rectPx = r,
            side = if (isOutgoing(v.targetMessageId)) "right" else "left",
            headerPx = headerBottomPx + rootTop,
            inputPx = inputTopPx + rootTop,
            sign = signFor(v.event, v.badgeText),
            aura = auraFor(v.event),
            savage = savage,
            sound = latestSound
        )
    }
}

fun auraFor(e: RefereeEvent): Int = when (e) {
    RefereeEvent.COOL_VIBE -> 50
    RefereeEvent.ROAST_WIN -> 100
    RefereeEvent.RESPECT -> 40
    RefereeEvent.CAP_DETECTED -> -50
    else -> 0
}

/** `[ACTION:SPAWN_DRAGON]` → the 3D Ender Dragon sweeps across the open chat. */
@Composable
fun MobDragonListener(soundOn: Boolean, headerBottomPx: Float) {
    val latestSound by rememberUpdatedState(soundOn)
    val header by rememberUpdatedState(headerBottomPx)
    LaunchedEffect(Unit) {
        MaginX.uiEvents.collect { action ->
            if (action == MaginAction.SpawnDragon) MobStage.play("DRAGON_FLYBY", headerPx = header, sound = latestSound)
        }
    }
}

/** Physical reaction of a bubble to the mobs (anticipation pulse, arrow recoil, planted sign). */
fun Modifier.mobKick(messageId: String): Modifier = composed {
    val kick = MobStage.kicks[messageId]
    val anim = remember(messageId) { Animatable(0f) }
    val density = LocalDensity.current
    LaunchedEffect(kick?.nonce) {
        if (kick != null) {
            anim.snapTo(1f)
            anim.animateTo(0f, spring(dampingRatio = 0.32f, stiffness = 420f))
        }
    }
    val k = anim.value
    val kind = kick?.kind
    if (kind == null || k == 0f) this else this.graphicsLayer {
        when (kind) {
            BubbleKickKind.PULSE -> { scaleX = 1f + 0.04f * k; scaleY = 1f + 0.04f * k }
            BubbleKickKind.RECOIL_LEFT -> { translationX = -with(density) { 12.dp.toPx() } * k; rotationZ = -2.2f * k; transformOrigin = TransformOrigin(0f, 0.5f) }
            BubbleKickKind.RECOIL_RIGHT -> { translationX = with(density) { 12.dp.toPx() } * k; rotationZ = 2.2f * k; transformOrigin = TransformOrigin(1f, 0.5f) }
            BubbleKickKind.BOUNCE -> { scaleY = 1f - 0.07f * k; scaleX = 1f + 0.04f * k; transformOrigin = TransformOrigin(0.5f, 1f) }
        }
    }
}

// ============================================================================ emotion meter

private fun emotionTint(e: MaginEmotion.Emotion): Color = when (e) {
    MaginEmotion.Emotion.JOY -> Color(0xFFFFD93D)
    MaginEmotion.Emotion.TRUST -> Color(0xFF8BE36B)
    MaginEmotion.Emotion.FEAR -> Color(0xFF2FBF7A)
    MaginEmotion.Emotion.SURPRISE -> Color(0xFF33C3F0)
    MaginEmotion.Emotion.SADNESS -> Color(0xFF4D7CFE)
    MaginEmotion.Emotion.DISGUST -> Color(0xFFB06CFF)
    MaginEmotion.Emotion.ANGER -> Color(0xFFFF4D4D)
    MaginEmotion.Emotion.ANTICIPATION -> Color(0xFFFF9A3D)
}

/**
 * The only "text-like" thing MAGIN-X puts on the chat: a slim emotion meter. Tap → big meter.
 */
@Composable
fun MaginEmotionMeter(modifier: Modifier = Modifier) {
    val snap by MaginEmotion.state.collectAsState()
    var big by remember { mutableStateOf(false) }
    val savage by animateFloatAsState(snap.savage, spring(dampingRatio = 0.6f), label = "meter_savage")
    val energy by animateFloatAsState(snap.arousal, spring(dampingRatio = 0.6f), label = "meter_energy")
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ChatNeon.Glass)
            .border(0.8.dp, ChatNeon.GlassBorder, RoundedCornerShape(12.dp))
            .clickable { big = !big }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("chat_emotion_meter")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(snap.feelingEmoji, fontSize = 12.sp)
            Spacer(Modifier.width(5.dp))
            // soft ←→ savage bar
            Box(
                modifier = Modifier
                    .width(58.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF5AD8FF), Color(0xFFB06CFF), Color(0xFFFF2E9A))))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(1f - savage.coerceIn(0f, 1f))
                        .height(6.dp)
                        .align(Alignment.CenterEnd)
                        .background(Color.Black.copy(alpha = 0.55f))
                )
            }
        }
        AnimatedVisibility(visible = big, enter = expandVertically(spring(dampingRatio = 0.75f)) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${snap.feeling} · ${snap.moodLabel}", color = ChatNeon.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                MeterLine("⚡", energy, Color(0xFF33C3F0), Color(0xFFFF9A3D))
                snap.levels.entries.sortedByDescending { it.value }.take(4).forEach { (e, v) ->
                    MeterLine(e.emoji, v, emotionTint(e).copy(alpha = 0.7f), emotionTint(e))
                }
            }
        }
    }
}

@Composable
private fun MeterLine(icon: String, value: Float, from: Color, to: Color) {
    val v by animateFloatAsState(value.coerceIn(0f, 1f), spring(dampingRatio = 0.7f), label = "meter_line")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 10.sp)
        Spacer(Modifier.width(4.dp))
        Box(Modifier.width(110.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxWidth(v.coerceAtLeast(0.02f)).height(5.dp).background(Brush.horizontalGradient(listOf(from, to))))
        }
    }
}

// ============================================================================ ⚡ FX Test dock

private data class FxTest(val label: String, val event: String, val savage: Boolean = false, val sign: String? = null)

private val FX_TESTS = listOf(
    FxTest("😎 Cool", "COOL_VIBE"),
    FxTest("🔥 Roast", "ROAST_WIN"),
    FxTest("💀 Savage", "ROAST_WIN", savage = true),
    FxTest("🏹 Skeleton", "SKELETON_FIX"),
    FxTest("🐉 Topic", "TOPIC_SHIFT"),
    FxTest("🧢 Cap", "CAP_DETECTED"),
    FxTest("🌹 Respect", "RESPECT"),
    FxTest("😂 Laugh", "HYPE_LAUGH"),
    FxTest("💙 Support", "EMOTIONAL_SUPPORT"),
    FxTest("⚔️ Argue", "ARGUMENT"),
    FxTest("🐲 Dragon", "DRAGON_FLYBY"),
    FxTest("🎁 Chest", "CHEST_DROP"),
    FxTest("🟢 XP", "XP_BURST"),
    FxTest("🏆 Victory", "VICTORY")
)

/**
 * Collapsible "⚡ FX" pill: fires every mob animation + Web Audio sound on demand, aimed at the
 * newest bubble on screen (so you see exactly what a real reaction looks like).
 */
@Composable
fun FxTestDock(
    targetMessageId: String?,
    bubbleBounds: Map<String, Rect>,
    rootTop: Float,
    headerBottomPx: Float,
    inputTopPx: Float,
    isOutgoing: (String) -> Boolean,
    soundOn: Boolean,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text(
            text = if (open) "⚡ ✕" else "⚡ FX",
            color = if (open) ChatNeon.Cyan else ChatNeon.TextMid,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(ChatNeon.Glass)
                .border(0.8.dp, if (open) ChatNeon.Cyan.copy(alpha = 0.7f) else ChatNeon.GlassBorder, RoundedCornerShape(50))
                .clickable { open = !open }
                .padding(horizontal = 9.dp, vertical = 4.dp)
                .testTag("chat_fx_test_pill")
        )
        AnimatedVisibility(visible = open, enter = expandHorizontally(spring(dampingRatio = 0.8f)) + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.testTag("chat_fx_test_dock")
            ) {
                items(FX_TESTS, key = { it.label }) { t ->
                    Text(
                        text = t.label,
                        color = ChatNeon.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Brush.linearGradient(listOf(ChatNeon.Pink.copy(alpha = 0.28f), ChatNeon.Cyan.copy(alpha = 0.22f))))
                            .border(0.8.dp, ChatNeon.PinkSoft.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable {
                                val id = targetMessageId
                                val r = id?.let { bubbleBounds[it] }?.let { Rect(it.left, it.top + rootTop, it.right, it.bottom + rootTop) }
                                val ev = runCatching { RefereeEvent.valueOf(t.event) }.getOrNull()
                                MobStage.play(
                                    event = t.event,
                                    messageId = id,
                                    rectPx = r,
                                    side = if (id != null && isOutgoing(id)) "right" else "left",
                                    headerPx = headerBottomPx + rootTop,
                                    inputPx = inputTopPx + rootTop,
                                    sign = ev?.let { signFor(it, null) },
                                    aura = ev?.let { auraFor(it) } ?: 0,
                                    savage = t.savage,
                                    sound = soundOn
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
