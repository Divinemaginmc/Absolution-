package com.example.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.siege.SiegeEngine
import kotlinx.coroutines.delay
import kotlin.math.max

private val HudPlate = Color(0xD90B0614)
private val HudBorder = Color(0x66FF2E9A)
private val HbFill = listOf(Color(0xFFE8FBFF), Color(0xFF2CB5C4))
private val HbNull = listOf(Color(0xFFFFFFFF), Color(0xFFB04DFF))
private val E3Fill = listOf(Color(0xFFFF7A8A), Color(0xFFFF2442))
private val E3Rage = listOf(Color(0xFFFF2442), Color(0xFF6A0018))
private val Gold = Color(0xFFFFD84D)

/**
 * ⚔️ SIEGE HUD: Minecraft-style boss bars (white damage trail, hit shake, floating damage),
 * ENRAGE / Null Form tags, Entity 303 clone pips, squad buff chips (Allay shield, Villager totem,
 * Sunglasses drive-by ×1.5), my Overcharge combo, the damage leader and the counter-roast timer.
 * Touch-through: it never takes taps away from the chat.
 */
@Composable
fun SiegeHud(conversationId: String, modifier: Modifier = Modifier) {
    val hudState by SiegeEngine.hud.collectAsStateWithLifecycle()
    val h = hudState?.takeIf { it.conv == conversationId } ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(h.tauntUntil, h.driveByUntil, h.armorUntil) {
        while (true) {
            now = System.currentTimeMillis()
            if (now > max(max(h.tauntUntil, h.driveByUntil), h.armorUntil)) break
            delay(250)
        }
    }

    Column(modifier = modifier.widthIn(max = 380.dp).testTag("siege_hud"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AnimatedVisibility(visible = h.on, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HudPlate, RoundedCornerShape(12.dp))
                    .border(1.dp, if (h.enragedH || h.enragedE) Color(0xAAFF2442) else HudBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                BossBar(
                    name = "⚡ HEROBRINE",
                    hp = h.hpH, max = h.hpMax,
                    fill = if (h.enragedH) HbNull else HbFill,
                    tag = if (h.enragedH) "NULL FORM" else null,
                    hitNonce = if (h.lastHitTarget == "herobrine") h.hitNonce else 0L,
                    lastDmg = h.lastHitDmg,
                    testTag = "siege_bar_herobrine"
                )
                BossBar(
                    name = "🩸 ENTITY 303",
                    hp = h.hpE, max = h.hpMax,
                    fill = if (h.enragedE) E3Rage else E3Fill,
                    tag = when {
                        h.clones > 0 -> "CLONES " + "◆".repeat(h.clones)
                        h.enragedE -> "ENRAGED"
                        else -> null
                    },
                    hitNonce = if (h.lastHitTarget == "e303") h.hitNonce else 0L,
                    lastDmg = h.lastHitDmg,
                    testTag = "siege_bar_e303"
                )
                BuffRow(h, now)
                if (now < h.tauntUntil && h.tauntName.isNotBlank()) TauntTimer(h.tauntName, h.tauntUntil, now)
            }
        }
        // 🔥 Savage meter (peace): roasts fill it, a full meter = the villains ambush.
        AnimatedVisibility(visible = !h.on && h.meter > 0, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            SavageMeter(h.meter)
        }
        if (h.slainSk || h.slainDr) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (h.slainSk) Chip("💀 Skeleton slain", Color(0xFFD9D9D9))
                if (h.slainDr) Chip("🥚 Dragon · relic", Color(0xFFC04DFF))
            }
        }
    }
}

@Composable
private fun BossBar(
    name: String,
    hp: Int,
    max: Int,
    fill: List<Color>,
    tag: String?,
    hitNonce: Long,
    lastDmg: Int,
    testTag: String
) {
    val frac = (hp.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)
    val live by animateFloatAsState(frac, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "bar_live")
    // The white "damage chip" catches up slowly after a beat (classic fighting-game trail).
    val trail = remember { Animatable(frac) }
    LaunchedEffect(frac) {
        if (frac < trail.value) { delay(260); trail.animateTo(frac, tween(650)) } else trail.snapTo(frac)
    }
    val shake = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    LaunchedEffect(hitNonce) {
        if (hitNonce == 0L) return@LaunchedEffect
        pop.snapTo(1f)
        shake.snapTo(1f)
        shake.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = Spring.StiffnessHigh))
        pop.animateTo(0f, tween(900))
    }
    val pulse = rememberInfiniteTransition(label = "rage").animateFloat(0.45f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "rage_a")
    val dead = hp <= 0
    Column(modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value * 7.dp.toPx() }.testTag(testTag)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                color = if (dead) Color(0xFF7A7A8A) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp,
                maxLines = 1
            )
            if (tag != null && !dead) {
                Spacer(Modifier.width(6.dp))
                Text(
                    tag,
                    color = fill.last(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer { alpha = pulse.value }
                )
            }
            Spacer(Modifier.weight(1f))
            if (pop.value > 0.01f && lastDmg > 0) {
                Text(
                    "-$lastDmg",
                    color = Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.graphicsLayer { alpha = pop.value; translationY = -(1f - pop.value) * 10.dp.toPx() }
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                if (dead) "DEFEATED" else "$hp",
                color = if (dead) Color(0xFF7A7A8A) else Color(0xCCFFFFFF),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .drawBehind {
                    val r = CornerRadius(2.dp.toPx())
                    drawRoundRect(Color(0xFF1A1024), cornerRadius = r)
                    drawRoundRect(Color.White.copy(alpha = 0.85f), size = Size(size.width * trail.value, size.height), cornerRadius = r)
                    drawRoundRect(Brush.horizontalGradient(fill), size = Size(size.width * live, size.height), cornerRadius = r)
                    // shine + Minecraft notches (10 segments)
                    drawRect(Color.White.copy(alpha = 0.22f), size = Size(size.width * live, size.height * 0.35f))
                    for (i in 1 until 10) {
                        val x = size.width * i / 10f
                        drawRect(Color(0x99000000), topLeft = Offset(x - 0.5.dp.toPx(), 0f), size = Size(1.dp.toPx(), size.height))
                    }
                }
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(2.dp))
        )
    }
}

@Composable
private fun BuffRow(h: SiegeEngine.Hud, now: Long) {
    val drive = ((h.driveByUntil - now) / 1000L).coerceAtLeast(0L)
    val armor = ((h.armorUntil - now) / 1000L).coerceAtLeast(0L)
    val any = h.shield || h.totem || drive > 0 || h.myCombo > 0 || h.leaderName.isNotBlank() || h.wall || armor > 0
    if (!any) return
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (h.myCombo > 0) ComboPips(h.myCombo)
        if (h.shield) Chip("🛡️ Shield", Color(0xFF7FD8FF))
        if (h.totem) Chip("🗿 Totem", Color(0xFF4DFF8C))
        if (drive > 0) Chip("😎 ×1.5 ${drive}s", Gold)
        // 🤝 Villain teamwork (phase 3): lightning wall on Entity 303, storm armour halves your hits.
        if (h.wall) Chip("⚡ Wall", Color(0xFFFFE066))
        if (armor > 0) Chip("🌩️ ½ dmg ${armor}s", Color(0xFFB39DFF))
        if (h.leaderName.isNotBlank()) {
            Spacer(Modifier.weight(1f))
            Text(
                "👑 ${h.leaderName} · ${h.leaderDmg}",
                color = Gold,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ComboPips(n: Int) {
    val full = n >= 3
    val glow = rememberInfiniteTransition(label = "combo").animateFloat(0.6f, 1f, infiniteRepeatable(tween(380), RepeatMode.Reverse), label = "combo_a")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(Color(0x33FFD84D), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        repeat(3) { i ->
            Box(
                Modifier
                    .padding(horizontal = 1.5.dp)
                    .size(7.dp)
                    .graphicsLayer { alpha = if (full) glow.value else 1f }
                    .background(if (i < n) Gold else Color(0x55FFFFFF), CircleShape)
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(if (full) "OVERCHARGE" else "COMBO", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
    }
}

@Composable
private fun TauntTimer(name: String, until: Long, now: Long) {
    val left = ((until - now) / 1000f).coerceAtLeast(0f)
    val frac = (left / 20f).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().testTag("siege_taunt")) {
        Text(
            "🎣 $name: counter-roast in ${left.toInt()}s for ×2 CRIT",
            color = Color(0xFFFF7A8A),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x33FFFFFF), RoundedCornerShape(50))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Color(0xFFFF2442), RoundedCornerShape(50)))
        }
    }
}

@Composable
private fun Chip(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        modifier = Modifier
            .background(HudPlate, RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

private val MeterFill = listOf(Color(0xFFFFD84D), Color(0xFFFF8A1F), Color(0xFFFF2442), Color(0xFFFF2E9A))

/**
 * 🔥 SAVAGE METER: a flame bar that jumps with every roast (spring), glows and throbs as it
 * nears the top, and reads MILD → SPICY → SAVAGE → NUCLEAR → "VILLAINS INCOMING".
 */
@Composable
private fun SavageMeter(value: Int) {
    val frac = (value / 100f).coerceIn(0f, 1f)
    val live by animateFloatAsState(frac, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "meter_live")
    val throb = rememberInfiniteTransition(label = "meter").animateFloat(0.55f, 1f, infiniteRepeatable(tween(if (value >= 75) 320 else 700, easing = LinearEasing), RepeatMode.Reverse), label = "meter_a")
    val tier = when {
        value >= 85 -> "VILLAINS INCOMING"
        value >= 65 -> "SAVAGE"
        value >= 45 -> "SPICY"
        value >= 25 -> "MILD"
        else -> "WARMING UP"
    }
    val hot = value >= 65
    Column(
        modifier = Modifier
            .widthIn(max = 230.dp)
            .background(HudPlate, RoundedCornerShape(12.dp))
            .border(1.dp, if (hot) Color(0xCCFF2442).copy(alpha = throb.value) else HudBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag("siege_savage_meter")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔥 SAVAGE METER", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(
                tier,
                color = if (hot) Color(0xFFFF5A6E) else Gold,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = if (hot) throb.value else 1f }
            )
        }
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(7.dp)
                .graphicsLayer { scaleY = if (value >= 85) 0.9f + throb.value * 0.2f else 1f }
                .drawBehind {
                    val r = CornerRadius(3.dp.toPx())
                    drawRoundRect(Color(0xFF1A1024), cornerRadius = r)
                    drawRoundRect(Brush.horizontalGradient(MeterFill, endX = size.width), size = Size(size.width * live, size.height), cornerRadius = r)
                    drawRect(Color.White.copy(alpha = 0.25f), size = Size(size.width * live, size.height * 0.35f))
                    // the hot tip
                    if (live > 0.02f) drawCircle(Color(0xFFFFF3C4).copy(alpha = 0.6f * throb.value), radius = size.height * 0.9f, center = Offset(size.width * live, size.height / 2))
                }
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(3.dp))
        )
    }
}
