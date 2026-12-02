package com.example.ui.chat

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

// ============================================================================ original pixel art

/** Original pixel-art cast for the MAGIN-X vibe engine (drawn here, no external assets). */
object MaginSprites {
    private val palette = mapOf(
        'K' to 0xFF101015.toInt(), // outline / shades
        'w' to 0xFFFFFFFF.toInt(), // glint / eye white
        'G' to 0xFF5BE36B.toInt(), // blob green
        'g' to 0xFF2E9E45.toInt(), // blob shade
        'H' to 0xFFB7F5BE.toInt(), // blob highlight
        'S' to 0xFFC98E62.toInt(), // villager skin
        's' to 0xFF9A6440.toInt(), // villager skin shade / nose
        'B' to 0xFF3B2414.toInt(), // brow
        'R' to 0xFF6B3E1E.toInt(), // robe
        'r' to 0xFF4A2A12.toInt(), // robe shade
        'E' to 0xFF2FAE4F.toInt(), // villager eye green
        'I' to 0xFFD8D8CF.toInt(), // iron
        'i' to 0xFF9F9F95.toInt(), // iron shade
        'V' to 0xFF5E8A3A.toInt(), // vines
        'O' to 0xFFE23A2E.toInt(), // poppy red
        'o' to 0xFF2F7D2B.toInt(), // poppy stem
        'y' to 0xFFFFE05A.toInt(), // poppy centre / emoji yellow
        'A' to 0xFF5AD8FF.toInt(), // allay blue
        'a' to 0xFF2E8FD6.toInt(), // allay shade
        'W' to 0xFFE8FBFF.toInt(), // allay wing
        'Y' to 0xFFFFC928.toInt(), // emoji face
        'T' to 0xFF49B8FF.toInt(), // tears
        'M' to 0xFF7A3A12.toInt(), // mouth
        'F' to 0xFFFF6A1A.toInt(), // fire orange
        'f' to 0xFFFFD23A.toInt(), // fire core
        'D' to 0xFFC81E1E.toInt()  // fire deep red
    )

    private fun bitmap(rows: List<String>): ImageBitmap {
        val w = rows.maxOf { it.length }
        val h = rows.size
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        rows.forEachIndexed { y, row ->
            for (x in 0 until w) bmp.setPixel(x, y, palette[row.getOrNull(x) ?: '.'] ?: 0)
        }
        return bmp.asImageBitmap()
    }

    /** "Pixel Blob": a bouncy cube creature that wears the shades. */
    val blob: ImageBitmap by lazy {
        bitmap(listOf(
            "..KKKKKKKKKK..",
            ".KHHGGGGGGGGK.",
            "KHGGGGGGGGGGGK",
            "KGGGGGGGGGGGGK",
            "KGGKKGGGGKKGGK",
            "KGGKwGGGGKwGGK",
            "KGGGGGGGGGGGGK",
            "KGGGGKKKKGGGGK",
            "KgGGGGGGGGGGgK",
            "KggggggggggggK",
            ".KKKKKKKKKKKK."
        ))
    }

    /** "Deal with it" shades. */
    val shades: ImageBitmap by lazy {
        bitmap(listOf(
            "KKKKKKKKKKKK",
            "KKwKKKKKwKKK",
            ".KKKK..KKKK.",
            "..KK....KK.."
        ))
    }

    /** Squinting villager — unibrow down, big nose. */
    val villager: ImageBitmap by lazy {
        bitmap(listOf(
            "..SSSSSSSS..",
            "..SSSSSSSS..",
            "..BBBBBBBB..",
            "..SKEKKEKS..",
            "..SSSssSSS..",
            "..SSSssSSS..",
            "..SSSssSSS..",
            "..SSMMMMSS..",
            "..SSSSSSSS..",
            ".RRRRRRRRRR.",
            "RRrRSSSSRrRR",
            "RRrRSSSSRrRR",
            "RRrRRRRRRrRR",
            "..RRRRRRRR..",
            "..RRR..RRR..",
            "..rrr..rrr.."
        ))
    }

    /** Iron golem offering a red poppy (arm stretched right). */
    val golem: ImageBitmap by lazy {
        bitmap(listOf(
            "....IIIIII..........",
            "....IiIIiI..........",
            "....IODIOI..........",
            "....IIiiII..........",
            "....IIiiII..........",
            "..IIIIIIIIII........",
            ".IIIIVIIIIIIIIIII.Oy",
            ".IIIIIIVIIIIIIIIIoOO",
            ".IIiIIIIIVIIiII..o..",
            ".IIiIIIIIIIIi.......",
            ".IIiIIIIIIIIi.......",
            ".II.IIIIIIII........",
            ".II.IIIVIIII........",
            "....IIII.III........",
            "....IIi..IIi........",
            "....IIi..IIi........",
            "...iIIi..IIii......."
        ))
    }

    /** Allay — a small blue spirit with translucent wings. */
    val allay: ImageBitmap by lazy {
        bitmap(listOf(
            "WW.......WW",
            "WWW.AAA.WWW",
            ".WWAAAAAWW.",
            "..AAwAwAA..",
            "..AAAAAAA..",
            "...aAAAa...",
            "...AAAAA...",
            "....aAa....",
            ".....a....."
        ))
    }

    val laugh: ImageBitmap by lazy {
        bitmap(listOf(
            "..YYYYY..",
            ".YYYYYYY.",
            "YKKYYYKKY",
            "TYYYYYYYT",
            "TYMMMMMYT",
            "YYMwwwMYY",
            "YYYMMMYYY",
            ".YYYYYYY.",
            "..YYYYY.."
        ))
    }

    val fire: ImageBitmap by lazy {
        bitmap(listOf(
            "...F...",
            "..FF...",
            "..FFF.F",
            ".FFfFFF",
            "FFfffFF",
            "FFfyfFF",
            "DFfyyfF",
            "DFFffFD",
            ".DFFFD."
        ))
    }
}

// ============================================================================ FX overlay

/**
 * Full-thread, touch-transparent canvas that plays the latest referee verdict:
 * Warden sonic boom, Skeleton's glowing arrow, Ender Dragon breath, shades blob, squinting
 * villager, floating laughs, iron golem's poppy and the Allay — synced on every phone.
 */
@Composable
fun MaginRefereeOverlay(
    controller: MaginRefereeController,
    bubbleBounds: Map<String, Rect>,
    headerBottomPx: Float,
    sfx: (Sfx, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val frame = remember { mutableLongStateOf(0L) }
    val start = remember { mutableLongStateOf(0L) }
    val verdict = controller.lastFx
    val nonce = controller.fxNonce
    val dragon = remember { PixelDragonRenderer() }

    LaunchedEffect(nonce) {
        val v = verdict ?: return@LaunchedEffect
        if (nonce == 0) return@LaunchedEffect
        start.longValue = System.nanoTime()
        launch { playEventSounds(v.event, sfx) }
        playEventImpact(v.event)
        val endAt = System.nanoTime() + durationNs(v.event)
        while (System.nanoTime() < endAt) {
            withFrameNanos { frame.longValue = it }
        }
        frame.longValue = 0L
        start.longValue = 0L
    }

    // Warden awake (ARGUMENT) keeps animating while awake.
    val awakeUntil = controller.wardenAwakeUntil
    LaunchedEffect(awakeUntil) {
        if (awakeUntil > System.currentTimeMillis()) {
            ChatImpact.wardenAwake(beats = ((awakeUntil - System.currentTimeMillis()) / 1_000L).toInt().coerceIn(2, 7))
        }
        while (System.currentTimeMillis() < awakeUntil) {
            withFrameNanos { frame.longValue = it }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        frame.longValue
        val now = System.nanoTime()
        if (System.currentTimeMillis() < controller.wardenAwakeUntil) {
            drawWardenAwakeCinematic(now, headerBottomPx, (controller.wardenAwakeUntil - System.currentTimeMillis()) / 7_000f)
        }
        val s = start.longValue
        val v = verdict ?: return@Canvas
        if (s == 0L) return@Canvas
        val p = ((now - s).toFloat() / durationNs(v.event)).coerceIn(0f, 1f)
        val target = bubbleBounds[v.targetMessageId]
        val tCenter = target?.center ?: Offset(size.width * 0.5f, size.height * 0.55f)
        when (v.event) {
            RefereeEvent.ROAST_WIN -> drawWardenSonicBoom(p, now, target, tCenter)
            RefereeEvent.SKELETON_FIX -> drawSkeletonSnipe(p, now, target, tCenter)
            RefereeEvent.TOPIC_SHIFT -> drawDragonPass(p, dragon, (now - s) / 1e9f, 4.6.dp.toPx(), yFrac = 0.12f, roarAt = 0.3f, breathTarget = tCenter)
            RefereeEvent.COOL_VIBE -> drawShadesBlob(p)
            RefereeEvent.CAP_DETECTED -> drawVillager(p, now)
            RefereeEvent.HYPE_LAUGH -> drawLaughs(p, tCenter, v.id.hashCode())
            RefereeEvent.RESPECT -> drawGolem(p, tCenter)
            RefereeEvent.EMOTIONAL_SUPPORT -> drawAllay(p, now, target, tCenter)
            RefereeEvent.ARGUMENT -> drawArgumentPulse(p, headerBottomPx)
            RefereeEvent.NONE -> Unit
        }
    }
}

private fun durationNs(e: RefereeEvent): Long = when (e) {
    RefereeEvent.ROAST_WIN -> 2_400_000_000L
    RefereeEvent.SKELETON_FIX -> 2_000_000_000L
    RefereeEvent.TOPIC_SHIFT -> 3_000_000_000L
    RefereeEvent.COOL_VIBE -> 3_600_000_000L
    RefereeEvent.CAP_DETECTED -> 2_800_000_000L
    RefereeEvent.HYPE_LAUGH -> 2_600_000_000L
    RefereeEvent.RESPECT -> 3_200_000_000L
    RefereeEvent.EMOTIONAL_SUPPORT -> 3_400_000_000L
    RefereeEvent.ARGUMENT -> 1_400_000_000L
    RefereeEvent.NONE -> 1L
}

/** Camera shake, darkness, flashes and haptics — timed to land exactly with the visuals + sound. */
private fun playEventImpact(e: RefereeEvent) {
    when (e) {
        RefereeEvent.ROAST_WIN -> ChatImpact.wardenBoom(chargeMs = 840)
        RefereeEvent.ARGUMENT -> Unit // handled by the awake-warden heartbeat
        RefereeEvent.SKELETON_FIX -> ChatImpact.skeletonSnipe(releaseMs = 420, hitMs = 1_000)
        RefereeEvent.TOPIC_SHIFT -> ChatImpact.dragonRoar(3_000)
        RefereeEvent.COOL_VIBE -> ChatImpact.cool(900)
        RefereeEvent.CAP_DETECTED -> ChatImpact.capSquint()
        RefereeEvent.HYPE_LAUGH -> ChatImpact.laugh()
        RefereeEvent.RESPECT -> ChatImpact.respect()
        RefereeEvent.EMOTIONAL_SUPPORT -> ChatImpact.support()
        RefereeEvent.NONE -> Unit
    }
}

private suspend fun playEventSounds(e: RefereeEvent, sfx: (Sfx, Float) -> Unit) {
    when (e) {
        RefereeEvent.ROAST_WIN -> {
            sfx(Sfx.WARDEN_CREAK, 0.8f)
            delay(840)
            sfx(Sfx.WARDEN_BOOM, 1f)
        }
        RefereeEvent.ARGUMENT -> {
            sfx(Sfx.WARDEN_CREAK, 0.9f)
            delay(450)
            sfx(Sfx.WARDEN_HEARTBEAT, 1f)
            delay(1100)
            sfx(Sfx.WARDEN_HEARTBEAT, 0.8f)
        }
        RefereeEvent.SKELETON_FIX -> {
            delay(420)
            sfx(Sfx.BOW_SHOOT, 1f)
            delay(580)
            sfx(Sfx.ARROW_HIT, 1f)
        }
        RefereeEvent.TOPIC_SHIFT -> {
            delay(250)
            sfx(Sfx.ENDER_DRAGON, 1f)
        }
        RefereeEvent.COOL_VIBE -> {
            delay(900)
            sfx(Sfx.COOL_SHADES, 0.9f)
        }
        RefereeEvent.CAP_DETECTED -> {
            delay(250)
            sfx(Sfx.VILLAGER_HMMM, 1f)
        }
        RefereeEvent.HYPE_LAUGH -> sfx(Sfx.LEVEL_UP, 0.85f)
        RefereeEvent.RESPECT -> {
            delay(700)
            sfx(Sfx.AMETHYST_CHIME, 0.9f)
        }
        RefereeEvent.EMOTIONAL_SUPPORT -> sfx(Sfx.GENTLE_CHIME, 0.85f)
        RefereeEvent.NONE -> Unit
    }
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

private fun DrawScope.drawSonicBoom(p: Float, c: Offset, target: Rect?) {
    val maxR = size.width * 0.75f
    for (k in 0 until 4) {
        val pk = (p * 1.3f - k * 0.12f).coerceIn(0f, 1f)
        if (pk <= 0f || pk >= 1f) continue
        val r = 12.dp.toPx() + pk * maxR
        drawCircle(
            color = (if (k % 2 == 0) ChatNeon.SculkGlow else Color.White).copy(alpha = (1f - pk) * 0.75f),
            radius = r,
            center = c,
            style = Stroke(width = (6.dp.toPx() * (1f - pk)).coerceAtLeast(1f))
        )
    }
    if (p < 0.35f) {
        val a = 1f - p / 0.35f
        drawCircle(
            Brush.radialGradient(listOf(ChatNeon.SculkGlow.copy(alpha = 0.55f * a), Color.Transparent), center = c, radius = 120.dp.toPx()),
            radius = 120.dp.toPx(),
            center = c
        )
        target?.let {
            drawRect(Color(0xFFFF7A1A).copy(alpha = 0.25f * a), topLeft = it.topLeft, size = it.size, blendMode = BlendMode.Plus)
        }
    }
    // shockwave debris
    val rnd = Random(7)
    repeat(18) {
        val ang = rnd.nextFloat() * 2f * PI.toFloat()
        val dist = (40 + rnd.nextInt(160)).dp.toPx() * p
        val sz = (2 + rnd.nextInt(4)).dp.toPx() * (1f - p)
        drawRect(
            if (it % 3 == 0) Color(0xFFFF7A1A) else ChatNeon.SculkGlow,
            topLeft = Offset(c.x + cos(ang) * dist, c.y + sin(ang) * dist),
            size = Size(sz, sz),
            alpha = (1f - p),
            blendMode = BlendMode.Plus
        )
    }
}

private fun DrawScope.drawAwakeWarden(now: Long, headerBottom: Float, remain: Float) {
    val px = 3.2.dp.toPx()
    val img = PixelSprites.warden
    val w = img.width * px
    val rise = (1f - remain).coerceIn(0f, 1f)
    val slide = (if (rise < 0.15f) rise / 0.15f else if (remain < 0.12f) remain / 0.12f else 1f).coerceIn(0f, 1f)
    val x = size.width - w * slide - 10.dp.toPx()
    val y = headerBottom + 8.dp.toPx() + sin(now / 1e9 * 2.0).toFloat() * 2.dp.toPx()
    val core = Offset(x + 9f * px, y + 11.5f * px)
    val beat = ((now / 1_000_000L) % 900L) / 900f
    val pulse = (0.5f + 0.5f * exp(-((beat - 0.1f) * 14f).let { it * it }) + 0.4f * exp(-((beat - 0.3f) * 14f).let { it * it }))
    drawCircle(
        Brush.radialGradient(listOf(ChatNeon.SculkGlow.copy(alpha = 0.55f * pulse * slide), Color.Transparent), center = core, radius = 80.dp.toPx() * pulse),
        radius = 80.dp.toPx() * pulse,
        center = core
    )
    drawSprite(img, Offset(x, y), px, alpha = 0.95f * slide)
    drawRect(ChatNeon.SculkGlow.copy(alpha = pulse.coerceAtMost(1f) * slide), topLeft = Offset(core.x - px * 1.5f, core.y - px * 1.5f), size = Size(px * 3, px * 3), blendMode = BlendMode.Plus)
}

private fun DrawScope.drawArgumentPulse(p: Float, headerBottom: Float) {
    val a = sin(p * PI.toFloat())
    drawRect(
        Brush.verticalGradient(listOf(ChatNeon.SculkGlow.copy(alpha = 0.22f * a), Color.Transparent), startY = headerBottom, endY = headerBottom + 160.dp.toPx()),
        topLeft = Offset(0f, headerBottom),
        size = Size(size.width, 160.dp.toPx())
    )
}

private fun DrawScope.drawSkeletonShot(p: Float, target: Rect?, tCenter: Offset) {
    val px = 2.4.dp.toPx()
    val img = PixelSprites.skeletonAim
    val sw = img.width * px
    val sh = img.height * px
    val enter = (p / 0.15f).coerceIn(0f, 1f)
    val exit = ((1f - p) / 0.15f).coerceIn(0f, 1f)
    val sx = 12.dp.toPx() - (1f - enter) * sw * 1.5f
    val sy = size.height - sh - 90.dp.toPx()
    drawSprite(img, Offset(sx, sy), px, alpha = exit)
    val launchAt = 0.22f
    val hit = 0.55f
    val from = Offset(sx + sw / 2f, sy)
    val to = target?.let { Offset(it.right - 10.dp.toPx(), it.center.y) } ?: tCenter
    if (p in launchAt..hit) {
        val q = (p - launchAt) / (hit - launchAt)
        val pos = Offset(from.x + (to.x - from.x) * q, from.y + (to.y - from.y) * q - sin(q * PI.toFloat()) * 60.dp.toPx())
        // glowing trail
        for (k in 1..8) {
            val qq = (q - k * 0.03f).coerceAtLeast(0f)
            val tp = Offset(from.x + (to.x - from.x) * qq, from.y + (to.y - from.y) * qq - sin(qq * PI.toFloat()) * 60.dp.toPx())
            drawCircle(ChatNeon.SculkGlow.copy(alpha = 0.5f / k), radius = (5 - k * 0.4f).coerceAtLeast(1f).dp.toPx(), center = tp, blendMode = BlendMode.Plus)
        }
        val next = Offset(from.x + (to.x - from.x) * (q + 0.02f), from.y + (to.y - from.y) * (q + 0.02f) - sin((q + 0.02f) * PI.toFloat()) * 60.dp.toPx())
        val angle = Math.toDegrees(kotlin.math.atan2((next.y - pos.y).toDouble(), (next.x - pos.x).toDouble())).toFloat() + 90f
        val arrow = PixelSprites.arrow
        val apx = 2.6.dp.toPx()
        rotate(angle, pivot = pos) {
            drawCircle(Brush.radialGradient(listOf(ChatNeon.SculkGlow.copy(alpha = 0.7f), Color.Transparent), center = pos, radius = 18.dp.toPx()), radius = 18.dp.toPx(), center = pos)
            drawSprite(arrow, Offset(pos.x - arrow.width * apx / 2f, pos.y - arrow.height * apx / 2f), apx)
        }
    } else if (p > hit) {
        val q = ((p - hit) / (1f - hit)).coerceIn(0f, 1f)
        // arrow stuck in the bubble + impact sparks
        val arrow = PixelSprites.arrow
        val apx = 2.6.dp.toPx()
        rotate(60f, pivot = to) {
            drawSprite(arrow, Offset(to.x - arrow.width * apx / 2f, to.y - arrow.height * apx * 0.9f), apx, alpha = (1f - q * 0.6f))
        }
        drawCircle(ChatNeon.SculkGlow.copy(alpha = (1f - q) * 0.8f), radius = 8.dp.toPx() + q * 40.dp.toPx(), center = to, style = Stroke(2.dp.toPx()))
        val rnd = Random(3)
        repeat(10) {
            val ang = rnd.nextFloat() * 2f * PI.toFloat()
            val d = q * (20 + rnd.nextInt(40)).dp.toPx()
            drawRect(ChatNeon.SculkGlow, topLeft = Offset(to.x + cos(ang) * d, to.y + sin(ang) * d), size = Size(3.dp.toPx(), 3.dp.toPx()), alpha = 1f - q, blendMode = BlendMode.Plus)
        }
    }
}

private fun DrawScope.drawDragonBreath(p: Float, now: Long, tCenter: Offset) {
    val px = 4.dp.toPx()
    val frameUp = (now / 230_000_000L) % 2L == 0L
    val img = if (frameUp) PixelSprites.dragonUp else PixelSprites.dragonDown
    val w = img.width * px
    val x = -w + (size.width + 2 * w) * p
    val y = size.height * 0.16f + sin(p * 4f * PI.toFloat()) * 8.dp.toPx()
    // breath beam from the dragon's mouth down to the new-topic line
    if (p in 0.25f..0.85f) {
        val q = (p - 0.25f) / 0.6f
        val mouth = Offset(x + w * 0.95f, y + 6 * px)
        val a = sin(q * PI.toFloat())
        drawLine(
            Brush.verticalGradient(listOf(Color(0xFFE45CFF).copy(alpha = 0.9f * a), Color(0xFF9B5CFF).copy(alpha = 0.5f * a)), startY = mouth.y, endY = tCenter.y),
            start = mouth,
            end = Offset(mouth.x + 20.dp.toPx(), tCenter.y),
            strokeWidth = 10.dp.toPx() * a
        )
        val spread = size.width * q
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFB04DFF).copy(alpha = 0.7f * a), Color(0xFFE45CFF).copy(alpha = 0.8f * a), Color(0xFFB04DFF).copy(alpha = 0.7f * a), Color.Transparent)),
            topLeft = Offset(size.width / 2f - spread / 2f, tCenter.y - 3.dp.toPx()),
            size = Size(spread, 6.dp.toPx()),
            blendMode = BlendMode.Plus
        )
    }
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x66B04DFF), Color.Transparent), center = Offset(x + w * 0.55f, y + 6 * px), radius = w * 0.6f),
        radius = w * 0.6f,
        center = Offset(x + w * 0.55f, y + 6 * px)
    )
    drawSprite(img, Offset(x, y), px)
}

private fun DrawScope.drawShadesBlob(p: Float) {
    val px = 4.dp.toPx()
    val blob = MaginSprites.blob
    val bw = blob.width * px
    val bh = blob.height * px
    val slideIn = easeOutBack((p / 0.22f).coerceIn(0f, 1f))
    val out = ((1f - p) / 0.12f).coerceIn(0f, 1f)
    val bx = size.width - bw * slideIn - 16.dp.toPx() + (1f - out) * (bw + 30.dp.toPx())
    val bounce = abs(sin(p * 9f * PI.toFloat())) * 4.dp.toPx() * (1f - p)
    val by = size.height - bh - 96.dp.toPx() - bounce
    drawOval(Color.Black.copy(alpha = 0.3f), topLeft = Offset(bx + bw * 0.1f, by + bh - 2.dp.toPx()), size = Size(bw * 0.8f, 6.dp.toPx()))
    drawSprite(blob, Offset(bx, by), px)
    // shades lower from above and lock onto the eyes
    val shades = MaginSprites.shades
    val drop = ((p - 0.25f) / 0.25f).coerceIn(0f, 1f)
    val eyeY = by + 4 * px
    val sy = (by - 60.dp.toPx()) + (eyeY - (by - 60.dp.toPx())) * FastOutSlowInEasing.transform(drop)
    if (p > 0.25f) drawSprite(shades, Offset(bx + px, sy), px)
    if (drop >= 1f) {
        val glint = ((p - 0.5f) / 0.15f).coerceIn(0f, 1f)
        val gx = bx + px + shades.width * px * glint
        drawCircle(Color.White.copy(alpha = sin(glint * PI.toFloat())), radius = 4.dp.toPx(), center = Offset(gx, eyeY + px), blendMode = BlendMode.Plus)
    }
}

private fun DrawScope.drawVillager(p: Float, now: Long) {
    val px = 4.dp.toPx()
    val img = MaginSprites.villager
    val w = img.width * px
    val h = img.height * px
    val up = easeOutBack((p / 0.2f).coerceIn(0f, 1f))
    val down = ((1f - p) / 0.15f).coerceIn(0f, 1f)
    val visible = (up * down).coerceIn(0f, 1.1f)
    val x = size.width * 0.62f
    val y = size.height - h * 0.62f * visible - 70.dp.toPx() + (1f - visible) * h
    val tilt = sin(now / 1e9 * 3.0).toFloat() * 6f
    rotate(tilt, pivot = Offset(x + w / 2, y + h)) {
        drawSprite(img, Offset(x, y), px)
    }
    // "?" bubble
    if (p in 0.25f..0.85f) {
        val bx = x + w * 0.85f
        val by = y - 18.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.92f), radius = 12.dp.toPx(), center = Offset(bx, by))
        drawRect(ChatNeon.Obsidian, topLeft = Offset(bx - 2.dp.toPx(), by - 6.dp.toPx()), size = Size(4.dp.toPx(), 7.dp.toPx()))
        drawRect(ChatNeon.Obsidian, topLeft = Offset(bx - 2.dp.toPx(), by + 3.dp.toPx()), size = Size(4.dp.toPx(), 3.dp.toPx()))
    }
}

private fun DrawScope.drawLaughs(p: Float, c: Offset, seed: Int) {
    val rnd = Random(seed)
    val px = 3.dp.toPx()
    repeat(14) { i ->
        val delayK = rnd.nextFloat() * 0.35f
        val q = ((p - delayK) / 0.65f).coerceIn(0f, 1f)
        if (q <= 0f || q >= 1f) return@repeat
        val img = if (i % 3 == 0) MaginSprites.fire else MaginSprites.laugh
        val dx = (rnd.nextFloat() - 0.5f) * size.width * 0.7f
        val x = c.x + dx * q + sin(q * 6f + i) * 10.dp.toPx()
        val y = c.y - q * size.height * 0.45f
        val a = if (q < 0.2f) q / 0.2f else 1f - (q - 0.2f) / 0.8f
        drawSprite(img, Offset(x, y), px, alpha = a.coerceIn(0f, 1f))
    }
}

private fun DrawScope.drawGolem(p: Float, tCenter: Offset) {
    val px = 3.6.dp.toPx()
    val img = MaginSprites.golem
    val w = img.width * px
    val h = img.height * px
    val inP = FastOutSlowInEasing.transform((p / 0.3f).coerceIn(0f, 1f))
    val outP = ((1f - p) / 0.15f).coerceIn(0f, 1f)
    val x = -w + (w + 12.dp.toPx()) * inP - (1f - outP) * (w + 20.dp.toPx())
    val minY = 100.dp.toPx()
    val y = (tCenter.y - h * 0.4f).coerceIn(minY, maxOf(minY, size.height - h - 80.dp.toPx()))
    drawSprite(img, Offset(x, y), px)
    if (p in 0.35f..0.9f) {
        val q = (p - 0.35f) / 0.55f
        val flower = Offset(x + w - px, y + 6.5f * px)
        drawCircle(Color(0xFFE23A2E).copy(alpha = 0.35f * sin(q * PI.toFloat())), radius = 26.dp.toPx(), center = flower, blendMode = BlendMode.Plus)
        // little hearts / petals drifting
        repeat(5) { k ->
            val qq = (q - k * 0.12f).coerceIn(0f, 1f)
            if (qq > 0f) drawRect(Color(0xFFFF5C7A), topLeft = Offset(flower.x + qq * (30 + k * 12).dp.toPx(), flower.y - qq * (40 + k * 8).dp.toPx()), size = Size(4.dp.toPx(), 4.dp.toPx()), alpha = 1f - qq)
        }
    }
}

private fun DrawScope.drawAllay(p: Float, now: Long, target: Rect?, c: Offset) {
    val px = 3.4.dp.toPx()
    val img = MaginSprites.allay
    val w = img.width * px
    val left = (target?.left ?: 0f) - w
    val right = (target?.right ?: size.width) + w
    val x = left + (right - left) * p
    val y = (target?.top ?: c.y) - w * 0.8f + sin(p * 5f * PI.toFloat()) * 12.dp.toPx()
    // sparkle trail
    repeat(10) { k ->
        val tp = (p - k * 0.02f).coerceAtLeast(0f)
        val tx = left + (right - left) * tp
        val ty = (target?.top ?: c.y) - w * 0.4f + sin(tp * 5f * PI.toFloat()) * 12.dp.toPx()
        drawCircle(Color(0xFF9FE9FF).copy(alpha = 0.55f * (1f - k / 10f)), radius = (3.5f - k * 0.25f).dp.toPx(), center = Offset(tx, ty), blendMode = BlendMode.Plus)
    }
    val flap = sin(now / 1e8).toFloat()
    drawCircle(Brush.radialGradient(listOf(Color(0x885AD8FF), Color.Transparent), center = Offset(x + w / 2, y + w / 2), radius = w), radius = w, center = Offset(x + w / 2, y + w / 2))
    drawSprite(img, Offset(x, y + flap * 1.5f.dp.toPx()), px)
}

// ============================================================================ small UI pieces

/** Neon cyan "AI" badge for MAGIN-X. */
@Composable
fun MaginAiBadge(modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "ai_badge")
    val glow by tr.animateFloat(0.45f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "ai_badge_glow")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .drawBehind {
                drawRoundRect(
                    Brush.radialGradient(listOf(ChatNeon.Cyan.copy(alpha = 0.55f * glow), Color.Transparent), radius = size.maxDimension),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height),
                    topLeft = Offset(-6f, -6f),
                    size = Size(size.width + 12f, size.height + 12f)
                )
            }
            .clip(RoundedCornerShape(50))
            .background(Brush.linearGradient(listOf(ChatNeon.Cyan, Color(0xFF7CF9FF))))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text("AI", color = ChatNeon.Obsidian, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
    }
}

/** Little pixel MAGIN-X crest avatar (rotating neon ring). */
@Composable
fun MaginAvatar(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "magin_avatar")
    val angle by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "magin_avatar_angle")
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle }
                .clip(CircleShape)
                .background(Brush.sweepGradient(listOf(ChatNeon.Cyan, ChatNeon.Violet, ChatNeon.Pink, ChatNeon.Cyan)))
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(2.dp)
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF0E2A3A), ChatNeon.Obsidian)))
        ) {
            Text("X", color = ChatNeon.Cyan, fontWeight = FontWeight.Black, fontSize = (size.value * 0.42f).sp)
        }
    }
}

/** Glowing "MAGIN-X THINKING…" pulse. */
@Composable
fun MaginThinkingPulse(label: String = "MAGIN-X THINKING...", modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "magin_thinking")
    val pulse by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "magin_thinking_pulse")
    val glow = 0.5f + 0.5f * sin(pulse * 2f * PI.toFloat())
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .drawBehind {
                drawRoundRect(
                    Brush.horizontalGradient(listOf(ChatNeon.Cyan.copy(alpha = 0.10f + 0.18f * glow), ChatNeon.Violet.copy(alpha = 0.10f + 0.14f * glow))),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx())
                )
                // scanning bar
                val x = size.width * pulse
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, ChatNeon.Cyan.copy(alpha = 0.55f), Color.Transparent), startX = x - 40.dp.toPx(), endX = x + 40.dp.toPx()),
                    topLeft = Offset(x - 40.dp.toPx(), size.height - 2.dp.toPx()),
                    size = Size(80.dp.toPx(), 2.dp.toPx())
                )
            }
            .border(BorderStroke(1.dp, ChatNeon.Cyan.copy(alpha = 0.35f + 0.5f * glow)), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Box(
            Modifier
                .size(9.dp)
                .graphicsLayer { scaleX = 0.8f + 0.5f * glow; scaleY = 0.8f + 0.5f * glow }
                .clip(CircleShape)
                .background(ChatNeon.Cyan)
        )
        Spacer(Modifier.width(9.dp))
        Text(label, color = ChatNeon.Cyan.copy(alpha = 0.7f + 0.3f * glow), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
    }
}

/** Temporary verdict stamp shown on a bubble ("🔥 THAT'S HOT", "😎 CERTIFIED COOL"…). */
@Composable
fun RefereeBadgeChip(badge: RefereeBadge, modifier: Modifier = Modifier) {
    val scale = remember(badge.text) { Animatable(2.2f) }
    val alpha = remember(badge.text) { Animatable(0f) }
    LaunchedEffect(badge.text) {
        launch { alpha.animateTo(1f, tween(160)) }
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    val remaining = badge.expiresAt - System.currentTimeMillis()
    val fade = if (remaining < 12_000L) (remaining / 12_000f).coerceIn(0.2f, 1f) else 1f
    val colors = when (badge.event) {
        RefereeEvent.ROAST_WIN -> listOf(Color(0xFFFF3D00), Color(0xFFFFB300))
        RefereeEvent.COOL_VIBE -> listOf(ChatNeon.Cyan, ChatNeon.Violet)
        RefereeEvent.CAP_DETECTED -> listOf(Color(0xFF3A6BFF), Color(0xFFFF3D6E))
        RefereeEvent.HYPE_LAUGH -> listOf(Color(0xFFFFC928), Color(0xFFFF6A1A))
        RefereeEvent.RESPECT -> listOf(Color(0xFFD8D8CF), Color(0xFFE23A2E))
        RefereeEvent.EMOTIONAL_SUPPORT -> listOf(Color(0xFF5AD8FF), Color(0xFF2E8FD6))
        else -> listOf(ChatNeon.Pink, ChatNeon.Violet)
    }
    val tr = rememberInfiniteTransition(label = "badge_glow")
    val glow by tr.animateFloat(0.4f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "badge_glow_v")
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value * fade
                rotationZ = -4f
            }
            .drawBehind {
                drawRoundRect(
                    Brush.radialGradient(listOf(colors[0].copy(alpha = 0.6f * glow), Color.Transparent), radius = size.maxDimension * 0.8f),
                    topLeft = Offset(-10f, -10f),
                    size = Size(size.width + 20f, size.height + 20f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height)
                )
            }
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.linearGradient(colors))
            .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(badge.text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp, maxLines = 1)
    }
}

/** Translucent "MAGIN-X Arrow Note" pinned under the target message (correction / fact / comeback). */
@Composable
fun ArrowNoteCard(note: ArrowNote, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = modifier
            .widthIn(max = 290.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ChatNeon.SculkDeep.copy(alpha = 0.72f))
            .border(1.dp, ChatNeon.SculkGlow.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text("🏹", fontSize = 13.sp)
        Spacer(Modifier.width(6.dp))
        Column {
            Text("MAGIN-X ARROW NOTE", color = ChatNeon.SculkGlow, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            Text(note.text, color = ChatNeon.White.copy(alpha = 0.92f), fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/** Purple Dragon-Breath divider marking a topic shift. */
@Composable
fun TopicShiftDivider(modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "topic_divider")
    val shimmer by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "topic_shimmer")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .drawBehind {
                val y = size.height / 2
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFB04DFF), Color(0xFFE45CFF), Color(0xFFB04DFF), Color.Transparent)),
                    topLeft = Offset(0f, y - 1.5.dp.toPx()),
                    size = Size(size.width, 3.dp.toPx())
                )
                val x = size.width * shimmer
                drawCircle(Color(0xFFFFB8FF).copy(alpha = 0.8f), radius = 3.dp.toPx(), center = Offset(x, y), blendMode = BlendMode.Plus)
            }
    ) {
        Text(
            "  ✦ NEW TOPIC ✦  ",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Brush.linearGradient(listOf(Color(0xFF6A1FB0), Color(0xFFB04DFF))))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** Mood pill: 😎 Chill / 🔥 Hyped / 🧢 Sus / 💀 Menace — morphs when the vibe changes. */
@Composable
fun MoodPill(mood: ChatMood?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = mood,
        transitionSpec = {
            (scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.4f) + fadeIn(tween(160))) togetherWith
                (scaleOut(tween(140), targetScale = 1.6f) + fadeOut(tween(140)))
        },
        label = "mood_pill",
        modifier = modifier
    ) { m ->
        val (bg, label) = when (m) {
            ChatMood.CHILL -> listOf(ChatNeon.Cyan, ChatNeon.Violet) to "😎 Chill"
            ChatMood.HYPED -> listOf(Color(0xFFFF3D00), Color(0xFFFFB300)) to "🔥 Hyped"
            ChatMood.SUS -> listOf(Color(0xFF3A6BFF), Color(0xFF9B5CFF)) to "🧢 Sus"
            ChatMood.MENACE -> listOf(Color(0xFF3B0A2A), Color(0xFFFF2E9A)) to "💀 Menace"
            null -> listOf(Color(0xFF6E7FA3), Color(0xFF8E8CC9)) to "✦ Vibe: scanning"
        }
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Brush.linearGradient(bg))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** "👁️ AI Referee: ON/OFF" pill. */
@Composable
fun RefereePill(enabled: Boolean, elected: Boolean, thinking: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "ref_pill")
    val blink by tr.animateFloat(0.3f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "ref_blink")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) Color(0xFF0098C9).copy(alpha = 0.16f) else Color(0x667A88A6))
            .border(1.dp, if (enabled) ChatNeon.Cyan.copy(alpha = 0.7f) else Color(0x997A88A6), RoundedCornerShape(50))
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text("👁️", fontSize = 11.sp)
        Spacer(Modifier.width(4.dp))
        Text(
            "AI Referee: ${if (enabled) "ON" else "OFF"}",
            color = if (enabled) Color(0xFF0098C9) else Color(0xFF3E4C6B),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (enabled && (thinking || elected)) {
            Spacer(Modifier.width(5.dp))
            Box(
                Modifier
                    .size(6.dp)
                    .graphicsLayer { alpha = if (thinking) blink else 0.9f }
                    .clip(CircleShape)
                    .background(if (thinking) ChatNeon.XpGreen else ChatNeon.Cyan)
            )
        }
    }
}

/** MAGIN-X one-liner banner (hype, roast, joke or pep talk). */
@Composable
fun RefereeBannerCard(banner: RefereeBanner, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val accent = when (banner.event) {
        RefereeEvent.ARGUMENT -> ChatNeon.SculkGlow
        RefereeEvent.CAP_DETECTED -> Color(0xFF6B8CFF)
        RefereeEvent.HYPE_LAUGH -> Color(0xFFFFC928)
        RefereeEvent.EMOTIONAL_SUPPORT -> Color(0xFF5AD8FF)
        else -> ChatNeon.Cyan
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(ChatNeon.PlumDeep.copy(alpha = 0.94f), Color(0xFF0B1E2A).copy(alpha = 0.94f))))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        MaginAvatar(size = 26.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("MAGIN-X", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                Spacer(Modifier.width(5.dp))
                MaginAiBadge()
            }
            Text(banner.text, color = ChatNeon.White, fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
}

/** The shared "MAGIN EXCLUSIVE" glowing badge on images MAGIN-X brings. */
@Composable
fun MaginExclusiveBadge(modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "exclusive")
    val glow by tr.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "exclusive_glow")
    Text(
        "✦ MAGIN EXCLUSIVE",
        color = Color.White,
        fontSize = 10.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.5.sp,
        modifier = modifier
            .drawBehind {
                drawRoundRect(
                    Brush.radialGradient(listOf(ChatNeon.Cyan.copy(alpha = 0.7f * glow), Color.Transparent), radius = size.maxDimension * 0.8f),
                    topLeft = Offset(-12f, -12f),
                    size = Size(size.width + 24f, size.height + 24f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height)
                )
            }
            .clip(RoundedCornerShape(50))
            .background(Brush.linearGradient(listOf(ChatNeon.Pink, ChatNeon.Violet, ChatNeon.Cyan)))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** Small row of temporary vibe emoji (e.g. 😎) next to a sender name. */
@Composable
fun VibeTagText(tag: VibeTag?, modifier: Modifier = Modifier) {
    if (tag == null) return
    val bob = rememberInfiniteTransition(label = "vibe_tag").animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "vibe_bob")
    Text(
        tag.emoji,
        fontSize = 12.sp,
        modifier = modifier.graphicsLayer { translationY = -2.dp.toPx() * bob.value }
    )
}

/** Horizontal arrangement helper used by the referee bar. */
internal val RefereeBarArrangement = Arrangement.spacedBy(8.dp)
