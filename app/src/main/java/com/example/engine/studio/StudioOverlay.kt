package com.example.engine.studio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.text.AbsFonts
import com.example.engine.text.TextEffect
import com.example.engine.theme.AbsPalette
import com.example.engine.theme.ThemeEngine
import com.example.engine.transition.CurvePreset
import com.example.engine.transition.TColor
import com.example.engine.ui.NotchCutShape
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class Tool(val label: String) { MOVE("Move"), STYLE("Style"), ANIMATE("Animate"), TEXT("Text"), LAYERS("Layers") }

/** On-screen box of an element after its override (rotation ignored for hit-testing). */
private fun shownRect(r: StudioEngine.Registered, s: ElementStyle, density: Float): Rect {
    val c = r.bounds.center + Offset(s.dx * density, s.dy * density)
    val w = r.bounds.width * s.scale; val h = r.bounds.height * s.scale
    return Rect(c.x - w / 2f, c.y - h / 2f, c.x + w / 2f, c.y + h / 2f)
}

/**
 * The live editor, drawn above the whole app while the owner edits. Put it last in the root Box.
 * Tap = select (smallest element under the finger), drag = move, pinch = scale, twist = rotate,
 * corner handles = scale, top handle = rotate, double-tap = reset placement. Snaps to the screen centre
 * lines, 0°/±90° and 100 % with a haptic tick.
 */
@Composable
fun StudioOverlay() {
    val admin by StudioEngine.admin.collectAsState()
    LaunchedEffect(admin) { StudioEngine.refreshEffective() }
    val editing by StudioEngine.editing.collectAsState()
    AnimatedVisibility(editing, enter = fadeIn(tween(220)), exit = fadeOut(tween(160))) { EditorSurface() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorSurface() {
    val p by ThemeEngine.palette.collectAsState()
    val pack by StudioEngine.pack.collectAsState()
    val reg by StudioEngine.registry.collectAsState()
    val sel by StudioEngine.selected.collectAsState()
    val pass by StudioEngine.passThrough.collectAsState()
    val canUndo by StudioEngine.canUndo.collectAsState()
    val canRedo by StudioEngine.canRedo.collectAsState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val slop = LocalViewConfiguration.current.touchSlop
    var tool by remember { mutableStateOf<Tool?>(Tool.MOVE) }
    var guideX by remember { mutableStateOf(false) }
    var guideY by remember { mutableStateOf(false) }
    val regNow by rememberUpdatedState(reg)
    val packNow by rememberUpdatedState(pack)
    val selNow by rememberUpdatedState(sel)

    // Back: deselect first, then leave the editor.
    BackHandler { if (sel != null) StudioEngine.select(null) else StudioEngine.stopEditing() }

    fun hit(pos: Offset): String? = regNow.values
        .filter { shownRect(it, packNow.style(it.id), density).contains(pos) }
        .minByOrNull { shownRect(it, packNow.style(it.id), density).let { r -> r.width * r.height } }?.id

    Box(Modifier.fillMaxSize().testTag("director_overlay")) {
        // ── Gesture surface: select / move / pinch / twist ────────────────────────────────────────
        if (!pass) {
            Box(
                Modifier.fillMaxSize().pointerInput(density) {
                    var lastTapAt = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val hitId = hit(down.position)
                        if (hitId != selNow) {
                            StudioEngine.select(hitId)
                            if (hitId != null) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        val id = hitId ?: return@awaitEachGesture
                        var moved = 0f
                        var began = false
                        var snapX = false; var snapY = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.none { it.pressed }) break
                            val pan = ev.calculatePan(); val zoom = ev.calculateZoom(); val rot = ev.calculateRotation()
                            moved += pan.getDistance() + abs(zoom - 1f) * 100f + abs(rot)
                            if (moved < slop && ev.changes.size < 2) continue
                            if (!began) { StudioEngine.beginGesture(); began = true }
                            ev.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                            val r = regNow[id] ?: break
                            StudioEngine.editStyle(id, record = false) { s0 ->
                                var s = s0.copy(dx = s0.dx + pan.x / density, dy = s0.dy + pan.y / density, scale = s0.scale * zoom, rotation = s0.rotation + rot)
                                // Snap the element's centre to the screen centre lines.
                                val screenW = size.width.toFloat(); val screenH = size.height.toFloat()
                                val cx = r.bounds.center.x + s.dx * density; val cy = r.bounds.center.y + s.dy * density
                                val nx = abs(cx - screenW / 2f) < 7 * density; val ny = abs(cy - screenH / 2f) < 7 * density
                                if (nx) s = s.copy(dx = (screenW / 2f - r.bounds.center.x) / density)
                                if (ny) s = s.copy(dy = (screenH / 2f - r.bounds.center.y) / density)
                                if (nx && !snapX || ny && !snapY) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                snapX = nx; snapY = ny
                                if (abs(s.rotation) < 3f) s = s.copy(rotation = 0f)
                                if (abs(s.scale - 1f) < 0.025f) s = s.copy(scale = 1f)
                                s
                            }
                            guideX = snapX; guideY = snapY
                        }
                        guideX = false; guideY = false
                        if (!began) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapAt < 300 && hitId == selNow) {
                                StudioEngine.editStyle(id) { it.copy(dx = 0f, dy = 0f, scale = 1f, rotation = 0f) }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            lastTapAt = now
                        }
                    }
                },
            )
        }

        // ── Guides, outlines, selection box ───────────────────────────────────────────────────────
        val selReg = sel?.let { reg[it] }
        val selStyle = sel?.let { pack.style(it) } ?: ElementStyle()
        val box = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
        val pop = remember { Animatable(0f) }
        var lastSel by remember { mutableStateOf<String?>(null) }
        val target = selReg?.let { shownRect(it, selStyle, density) }
        LaunchedEffect(target, sel) {
            if (target == null) return@LaunchedEffect
            if (sel != lastSel || box.value == Rect.Zero) {
                val from = if (box.value == Rect.Zero) target.inflate(24 * density) else box.value
                box.snapTo(from)
                lastSel = sel
                pop.snapTo(0f)
                coroutineScope {
                    launch { pop.animateTo(1f, spring(0.55f, Spring.StiffnessMediumLow)) }
                    box.animateTo(target, spring(0.78f, Spring.StiffnessMedium))
                }
            } else box.snapTo(target)
        }
        val dash = rememberInfiniteTransition(label = "dash").animateFloat(0f, 24f, infiniteRepeatable(tween(900), RepeatMode.Restart), label = "d")
        Canvas(Modifier.fillMaxSize()) {
            // Every editable element: a faint dashed outline, like layer bounds in an editor.
            if (!pass) reg.values.forEach { r ->
                if (r.id == sel) return@forEach
                val rr = shownRect(r, pack.style(r.id), density)
                drawRect(Color.White.copy(alpha = 0.28f), rr.topLeft, rr.size, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f))))
            }
            if (guideX) drawLine(p.accent, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.5f * density)
            if (guideY) drawLine(p.accent, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.5f * density)
            if (selReg != null && box.value != Rect.Zero) {
                val b = box.value
                rotate(selStyle.rotation, pivot = b.center) {
                    drawRect(p.primary.copy(alpha = 0.10f), b.topLeft, b.size)
                    drawRect(p.primary, b.topLeft, b.size, style = Stroke(2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), dash.value)))
                    val hs = 9f * density * pop.value
                    listOf(b.topLeft, b.topRight, b.bottomLeft, b.bottomRight).forEach { c ->
                        drawRect(Color.White, Offset(c.x - hs / 2, c.y - hs / 2), Size(hs, hs))
                        drawRect(p.primary, Offset(c.x - hs / 2, c.y - hs / 2), Size(hs, hs), style = Stroke(2f))
                    }
                    val top = Offset(b.center.x, b.top)
                    drawLine(p.primary, top, top - Offset(0f, 26f * density * pop.value), 2f)
                    drawCircle(Color.White, 8f * density * pop.value, top - Offset(0f, 30f * density * pop.value))
                    drawCircle(p.primary, 8f * density * pop.value, top - Offset(0f, 30f * density * pop.value), style = Stroke(2f))
                }
            }
        }

        // ── Handles (scale corners + rotate knob) ─────────────────────────────────────────────────
        if (!pass && selReg != null && box.value != Rect.Zero) {
            val b = box.value
            val rad = Math.toRadians(selStyle.rotation.toDouble())
            fun rotated(o: Offset): Offset {
                val d = o - b.center
                return b.center + Offset((d.x * cos(rad) - d.y * sin(rad)).toFloat(), (d.x * sin(rad) + d.y * cos(rad)).toFloat())
            }
            val id = selReg.id
            val baseDiag = hypot(selReg.bounds.width, selReg.bounds.height) / 2f
            listOf(b.topLeft, b.topRight, b.bottomLeft, b.bottomRight).forEach { corner ->
                Handle(rotated(corner), density, "scale") { pos ->
                    val d = hypot(pos.x - b.center.x, pos.y - b.center.y)
                    StudioEngine.editStyle(id, record = false) { it.copy(scale = (d / baseDiag).let { s -> if (abs(s - 1f) < 0.03f) 1f else s }) }
                }
            }
            Handle(rotated(Offset(b.center.x, b.top - 30f * density)), density, "rotate") { pos ->
                val ang = Math.toDegrees(atan2((pos.x - b.center.x).toDouble(), -(pos.y - b.center.y).toDouble())).toFloat()
                val snapped = listOf(0f, 90f, -90f, 180f, -180f).firstOrNull { abs(ang - it) < 4f } ?: ang
                StudioEngine.editStyle(id, record = false) { it.copy(rotation = snapped) }
            }
            // Name chip above the box.
            Box(Modifier.offset { IntOffset(b.left.roundToInt(), (b.top - 66f * density).roundToInt().coerceAtLeast(0)) }) {
                Text(
                    "${selReg.label} · ${(selStyle.scale * 100).roundToInt()}% · ${selStyle.rotation.roundToInt()}°",
                    style = chip(inkOn(p.primary)),
                    modifier = Modifier.background(p.primary, NotchCutShape(4.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }

        // ── Top bar ───────────────────────────────────────────────────────────────────────────────
        val blink = rememberInfiniteTransition(label = "rec").animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "b")
        Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(10.dp).fillMaxWidth()
                .background(Color(0xE60A0A10), NotchCutShape(10.dp)).border(1.dp, p.primary.copy(alpha = 0.6f), NotchCutShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).graphicsLayer { alpha = blink.value }.background(Color(0xFFFF3B3B), CircleShape))
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(if (pass) "USING APP" else "LIVE EDIT", style = chip(Color.White).copy(fontSize = 12.sp, letterSpacing = 1.5.sp))
                Text(
                    if (pass) "Switch screens, then tap EDIT" else sel?.let { reg[it]?.label } ?: "Tap anything to select it",
                    style = TextStyle(fontFamily = AbsFonts.Body, fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f)), maxLines = 1,
                )
            }
            TopBtn("↶", canUndo, p, "dir_undo") { StudioEngine.undo() }
            TopBtn("↷", canRedo, p, "dir_redo") { StudioEngine.redo() }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.background(p.primary, NotchCutShape(6.dp)).clickable { StudioEngine.stopEditing() }.padding(horizontal = 12.dp, vertical = 7.dp).testTag("dir_done"),
            ) { Text("DONE ✓", style = chip(inkOn(p.primary))) }
        }

        // ── Bottom: panel + toolbar ───────────────────────────────────────────────────────────────
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
            val showPanel = tool != null && !pass && (sel != null || tool == Tool.LAYERS)
            AnimatedVisibility(
                showPanel,
                enter = slideInVertically(spring(0.82f, Spring.StiffnessMediumLow)) { it / 2 } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(120)),
            ) {
                Box(
                    Modifier.fillMaxWidth().heightIn(max = 300.dp).background(Color(0xF20B0B12), NotchCutShape(12.dp))
                        .border(1.dp, p.line, NotchCutShape(12.dp)).padding(12.dp),
                ) {
                    AnimatedContent(
                        targetState = tool,
                        transitionSpec = { (fadeIn(tween(180)) + slideInVertically(tween(260)) { it / 6 }) togetherWith fadeOut(tween(90)) },
                        label = "tool",
                    ) { t ->
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val id = sel
                            val s = id?.let { pack.style(it) } ?: ElementStyle()
                            when (t) {
                                Tool.MOVE -> if (id != null) MovePanel(id, s, p)
                                Tool.STYLE -> if (id != null) StylePanel(id, s, p)
                                Tool.ANIMATE -> if (id != null) AnimatePanel(id, s, p)
                                Tool.TEXT -> if (id != null) TextPanel(id, s, p, reg[id]?.text == true)
                                Tool.LAYERS -> LayersPanel(reg, pack, sel, p)
                                null -> {}
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().background(Color(0xF20B0B12), RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(26.dp))
                    .horizontalScroll(rememberScrollState()).padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (pass) {
                    ToolBtn("✎ EDIT", true, p, "dir_edit") { StudioEngine.setPassThrough(false) }
                } else {
                    Tool.entries.forEach { t ->
                        ToolBtn(t.label.uppercase(), tool == t, p, "tool_${t.name}") { tool = if (tool == t) null else t }
                    }
                    ToolBtn("☝ USE APP", false, p, "dir_use_app") { StudioEngine.setPassThrough(true) }
                }
                ToolBtn("▶ REPLAY", false, p, "dir_replay") { StudioEngine.replay() }
            }
        }
    }
}

@Composable
private fun Handle(at: Offset, density: Float, tag: String, onDrag: (Offset) -> Unit) {
    val half = 18f * density
    var pos by remember { mutableStateOf(at) }
    val atNow by rememberUpdatedState(at)
    val dragNow by rememberUpdatedState(onDrag)
    Box(
        Modifier
            .offset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
            .size(36.dp)
            .testTag("handle_$tag")
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { StudioEngine.beginGesture(); pos = atNow }) { change, drag ->
                    change.consume(); pos += drag; dragNow(pos)
                }
            },
    )
}

private fun inkOn(c: Color) = if (c.luminance() > 0.45f) Color(0xFF0B0B10) else Color.White
private fun chip(c: Color) = TextStyle(fontFamily = AbsFonts.Hud, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.5.sp, color = c)

@Composable
private fun TopBtn(t: String, enabled: Boolean, p: AbsPalette, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clickable(enabled = enabled, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(t, style = TextStyle(fontSize = 18.sp, color = if (enabled) Color.White else Color.White.copy(alpha = 0.3f))) }
}

@Composable
private fun ToolBtn(t: String, on: Boolean, p: AbsPalette, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.background(if (on) p.primary else Color.Transparent, RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp).testTag(tag),
    ) { Text(t, style = chip(if (on) inkOn(p.primary) else Color.White)) }
}

@Composable
private fun Pick(t: String, on: Boolean, p: AbsPalette, onClick: () -> Unit) {
    Box(
        Modifier.background(if (on) p.primary else Color.White.copy(alpha = 0.10f), NotchCutShape(5.dp)).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp),
    ) { Text(t, style = chip(if (on) inkOn(p.primary) else Color.White)) }
}

/** Slider whose whole drag is one undo step. */
@Composable
private fun EditSlider(title: String, shown: String, v: Float, range: ClosedFloatingPointRange<Float>, p: AbsPalette, onChange: (Float) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = chip(Color.White.copy(alpha = 0.7f)), modifier = Modifier.width(74.dp))
        Slider(
            value = v.coerceIn(range.start, range.endInclusive),
            onValueChange = { if (!dragging) { StudioEngine.beginGesture(); dragging = true }; onChange(it) },
            onValueChangeFinished = { dragging = false },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = p.primary, activeTrackColor = p.primary, inactiveTrackColor = Color.White.copy(alpha = 0.15f)),
            modifier = Modifier.weight(1f).height(28.dp),
        )
        Text(shown, style = chip(Color.White), modifier = Modifier.width(52.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MovePanel(id: String, s: ElementStyle, p: AbsPalette) {
    EditSlider("X", "${s.dx.roundToInt()} dp", s.dx, -300f..300f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(dx = v) } }
    EditSlider("Y", "${s.dy.roundToInt()} dp", s.dy, -600f..600f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(dy = v) } }
    EditSlider("SCALE", "${(s.scale * 100).roundToInt()}%", s.scale, 0.2f..3f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(scale = v) } }
    EditSlider("ROTATE", "${s.rotation.roundToInt()}°", s.rotation, -180f..180f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(rotation = v) } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pick("←", false, p) { StudioEngine.editStyle(id) { it.copy(dx = it.dx - 2f) } }
        Pick("↑", false, p) { StudioEngine.editStyle(id) { it.copy(dy = it.dy - 2f) } }
        Pick("↓", false, p) { StudioEngine.editStyle(id) { it.copy(dy = it.dy + 2f) } }
        Pick("→", false, p) { StudioEngine.editStyle(id) { it.copy(dx = it.dx + 2f) } }
        Pick("FLIP 180°", false, p) { StudioEngine.editStyle(id) { it.copy(rotation = it.rotation + 180f) } }
        Pick("RESET PLACEMENT", false, p) { StudioEngine.editStyle(id) { it.copy(dx = 0f, dy = 0f, scale = 1f, rotation = 0f) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StylePanel(id: String, s: ElementStyle, p: AbsPalette) {
    EditSlider("OPACITY", "${(s.alpha * 100).roundToInt()}%", s.alpha, 0f..1f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(alpha = v) } }
    EditSlider("BLUR", "${s.blur.roundToInt()} dp", s.blur, 0f..24f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(blur = v) } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pick(if (s.hidden) "👁 SHOW" else "🚫 HIDE", s.hidden, p) { StudioEngine.editStyle(id) { it.copy(hidden = !it.hidden) } }
        Pick("LAYER −", false, p) { StudioEngine.editStyle(id) { it.copy(z = it.z - 1) } }
        Text("Z ${s.z}", style = chip(Color.White), modifier = Modifier.padding(5.dp))
        Pick("LAYER +", false, p) { StudioEngine.editStyle(id) { it.copy(z = it.z + 1) } }
    }
    Text("TINT", style = chip(Color.White.copy(alpha = 0.7f)))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pick("NONE", s.tint == null, p) { StudioEngine.editStyle(id) { it.copy(tint = null) } }
        TColor.entries.forEach { c -> Pick(c.label.uppercase(), s.tint == c, p) { StudioEngine.editStyle(id) { it.copy(tint = c) } } }
    }
    if (s.tint != null) EditSlider("STRENGTH", "${(s.tintAmount * 100).roundToInt()}%", s.tintAmount, 0f..1f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(tintAmount = v) } }
    Pick("RESET ELEMENT", false, p) { StudioEngine.resetElement(id) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatePanel(id: String, s: ElementStyle, p: AbsPalette) {
    Text("ENTER", style = chip(Color.White.copy(alpha = 0.7f)))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EnterFx.entries.forEach { e -> Pick(e.label, s.enter == e, p) { StudioEngine.editStyle(id) { it.copy(enter = e) }; StudioEngine.replay() } }
    }
    if (s.enter != EnterFx.NONE) {
        EditSlider("DELAY", "${s.enterDelayMs} ms", s.enterDelayMs.toFloat(), 0f..2000f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(enterDelayMs = (v / 10).roundToInt() * 10) } }
        EditSlider("DURATION", "${s.enterMs} ms", s.enterMs.toFloat(), 80f..2000f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(enterMs = (v / 10).roundToInt() * 10) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CurvePreset.entries.forEach { c -> Pick(c.label, s.enterCurve == c, p) { StudioEngine.editStyle(id) { it.copy(enterCurve = c) }; StudioEngine.replay() } }
        }
    }
    Text("IDLE LOOP", style = chip(Color.White.copy(alpha = 0.7f)))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        IdleFx.entries.forEach { e -> Pick(e.label, s.idle == e, p) { StudioEngine.editStyle(id) { it.copy(idle = e) } } }
    }
    if (s.idle != IdleFx.NONE) {
        EditSlider("AMOUNT", "${(s.idleAmount * 100).roundToInt()}%", s.idleAmount, 0f..1f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(idleAmount = v) } }
        EditSlider("PERIOD", "${s.idlePeriodMs} ms", s.idlePeriodMs.toFloat(), 300f..6000f, p) { v -> StudioEngine.editStyle(id, false) { it.copy(idlePeriodMs = (v / 50).roundToInt() * 50) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextPanel(id: String, s: ElementStyle, p: AbsPalette, isText: Boolean) {
    if (!isText) {
        Text("This element isn't drawn by the Text engine, so it has no text effects. Titles in the welcome intro and the Director are.", style = TextStyle(fontFamily = AbsFonts.Body, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)))
        return
    }
    Text("TEXT EFFECT", style = chip(Color.White.copy(alpha = 0.7f)))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pick("DEFAULT", s.textFx == null, p) { StudioEngine.editStyle(id) { it.copy(textFx = null) } }
        TextEffect.entries.forEach { e -> Pick(e.label, s.textFx == e, p) { StudioEngine.editStyle(id) { it.copy(textFx = e) }; StudioEngine.replay() } }
    }
}

@Composable
private fun LayersPanel(reg: Map<String, StudioEngine.Registered>, pack: StudioPack, sel: String?, p: AbsPalette) {
    Text("LAYERS ON THIS SCREEN", style = chip(Color.White.copy(alpha = 0.7f)))
    reg.values.sortedWith(compareByDescending<StudioEngine.Registered> { pack.style(it.id).z }.thenByDescending { it.bounds.top }).forEach { r ->
        val s = pack.style(r.id)
        Row(
            Modifier.fillMaxWidth().background(if (r.id == sel) p.primary.copy(alpha = 0.25f) else Color.Transparent, NotchCutShape(5.dp))
                .clickable { StudioEngine.select(r.id) }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).background(if (s.isDefault) Color.Transparent else p.accent, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(r.label, style = chip(Color.White), modifier = Modifier.weight(1f))
            if (s.enter != EnterFx.NONE || s.idle != IdleFx.NONE) Text("◆ ", style = chip(p.accent))
            Text(if (s.hidden) "🚫" else "👁", modifier = Modifier.clickable { StudioEngine.editStyle(r.id) { it.copy(hidden = !it.hidden) } }.padding(4.dp))
        }
    }
    if (reg.isEmpty()) Text("Nothing editable on this screen yet.", style = TextStyle(fontFamily = AbsFonts.Body, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f)))
}

