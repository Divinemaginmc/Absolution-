package com.example.engine.studio

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.zIndex
import com.example.engine.anim.AbsMotionScale
import com.example.engine.anim.AnimTier
import com.example.engine.anim.AnimationEngine
import com.example.engine.text.AbsText
import com.example.engine.text.TextEffect
import com.example.engine.theme.ThemeEngine
import com.example.engine.transition.TColor
import kotlinx.coroutines.delay

/**
 * Makes a UI element editable by the Absolution Director (Theme engine admin level).
 *
 * Applies the owner's override for [id] (placement, look, enter animation, idle loop) and, only while the
 * live editor is open, reports the element's on-screen bounds so it can be selected. With no override and the
 * editor closed it costs one map lookup and adds nothing to the layout or draw tree.
 */
fun Modifier.absEditable(id: String, label: String, text: Boolean = false): Modifier = composed {
    val pack by StudioEngine.pack.collectAsState()
    val editing by StudioEngine.editing.collectAsState()
    val replay by StudioEngine.replay.collectAsState()
    val tier by AnimationEngine.tier.collectAsState()
    val s = pack.style(id)
    val motionOn = tier != AnimTier.BATTERY && AbsMotionScale.scaleFactor > 0f

    DisposableEffect(id, editing) { onDispose { StudioEngine.unregister(id) } }

    // Enter animation (plays when the element appears, and again on "Replay").
    val enter = remember(id) { Animatable(if (s.enter == EnterFx.NONE) 1f else 0f) }
    LaunchedEffect(id, s.enter, s.enterDelayMs, s.enterMs, s.enterCurve, replay, motionOn) {
        if (s.enter == EnterFx.NONE || !motionOn) { enter.snapTo(1f); return@LaunchedEffect }
        enter.snapTo(0f)
        delay((s.enterDelayMs * AbsMotionScale.scaleFactor).toLong())
        enter.animateTo(1f, tween(s.enterMs, easing = LinearEasing))
    }
    // Idle loop (only composed when one is set and motion is allowed).
    val idleOn = s.idle != IdleFx.NONE && pack.motion.idle && motionOn
    val phase: State<Float> = if (idleOn) {
        rememberInfiniteTransition(label = "abs_idle_$id").animateFloat(
            0f, 1f, infiniteRepeatable(tween(s.idlePeriodMs, easing = LinearEasing), RepeatMode.Restart), label = "phase",
        )
    } else remember { mutableFloatStateOf(0f) }

    val pal by ThemeEngine.palette.collectAsState()
    val needsLayer = s.movesOrLooks || s.enter != EnterFx.NONE || idleOn
    val hiddenNow = s.hidden && !editing

    var m: Modifier = Modifier
    if (editing) m = m.onGloballyPositioned { StudioEngine.register(id, label, it.boundsInRoot(), text) }
    if (s.z != 0) m = m.zIndex(s.z.toFloat())
    if (needsLayer) {
        m = m.graphicsLayer {
            val xf = StudioMotion.enter(s.enter, StudioMotion.eased(s.enterCurve, enter.value)) * StudioMotion.idle(s.idle, phase.value, s.idleAmount)
            translationX = (s.dx + xf.tx) * density
            translationY = (s.dy + xf.ty) * density
            scaleX = s.scale * xf.scale; scaleY = s.scale * xf.scale
            rotationZ = s.rotation + xf.rot
            rotationX = xf.rotX
            if (xf.rotX != 0f) cameraDistance = 12f * density
            alpha = (s.alpha * xf.alpha).coerceIn(0f, 1f) * (if (s.hidden) (if (editing) 0.25f else 0f) else 1f)
            val blurPx = (s.blur + xf.blur) * density
            if (Build.VERSION.SDK_INT >= 31) renderEffect = if (blurPx >= 0.5f) BlurEffect(blurPx, blurPx, TileMode.Decal) else null
            if (s.tint != null) compositingStrategy = CompositingStrategy.Offscreen
        }
    }
    s.tint?.let { t ->
        val c = when (t) { TColor.PRIMARY -> pal.primary; TColor.ACCENT -> pal.accent; TColor.BLACK -> Color.Black; TColor.WHITE -> Color.White }
        m = m.drawWithContent { drawContent(); drawRect(c, alpha = s.tintAmount, blendMode = BlendMode.SrcAtop) }
    }
    // Hidden elements don't take touches either.
    if (hiddenNow) m = m.pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
    }
    this.then(m)
}

/** Text drawn by the Text engine that the Director can also restyle (its effect is editable per element). */
@Composable
fun EditableText(
    id: String,
    label: String,
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    intro: TextEffect = TextEffect.NONE,
    loop: TextEffect = TextEffect.NONE,
    startDelayMs: Int = 0,
    onIntroDone: (() -> Unit)? = null,
) {
    val pack by StudioEngine.pack.collectAsState()
    val fx = pack.style(id).textFx
    AbsText(
        text, style, modifier.absEditable(id, label, text = true),
        intro = if (fx?.intro == true) fx else if (fx == TextEffect.NONE) TextEffect.NONE else intro,
        loop = if (fx?.loops == true) fx else if (fx == TextEffect.NONE) TextEffect.NONE else loop,
        startDelayMs = startDelayMs, onIntroDone = onIntroDone,
    )
}
