package com.example.engine.studio

import com.example.engine.text.TextEffect
import com.example.engine.transition.CurvePreset
import com.example.engine.transition.Easings
import com.example.engine.transition.TColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * Absolution Director (Theme engine admin level): the data it edits. Pure Kotlin, JVM unit-tested.
 * Every editable UI element has an id; an [ElementStyle] overrides its placement, look and motion.
 * A [StudioPack] is the whole design (all elements + Motion Lab + welcome), which the owner can publish.
 */

/** How an element arrives when it appears. */
enum class EnterFx(val label: String) {
    NONE("None"), FADE("Fade"), RISE("Rise"), DROP("Drop"), POP("Pop"), SLIDE_LEFT("Slide ←"), SLIDE_RIGHT("Slide →"),
    ZOOM("Zoom"), BLUR_IN("Blur in"), FLIP("Flip"), SWING("Swing");
}

/** A loop that keeps playing while the element is on screen. */
enum class IdleFx(val label: String) {
    NONE("None"), FLOAT("Float"), PULSE("Pulse"), BREATHE("Breathe"), SWAY("Sway"), SPIN("Spin"), WOBBLE("Wobble"), BLINK("Blink");
}

/** A transform in dp / degrees, composed onto the element's graphics layer. */
data class Xf(
    val alpha: Float = 1f, val tx: Float = 0f, val ty: Float = 0f, val scale: Float = 1f,
    val rot: Float = 0f, val rotX: Float = 0f, val rotY: Float = 0f, val blur: Float = 0f,
) {
    operator fun times(o: Xf) = Xf(alpha * o.alpha, tx + o.tx, ty + o.ty, scale * o.scale, rot + o.rot, rotX + o.rotX, rotY + o.rotY, blur + o.blur)
    companion object { val ID = Xf() }
}

data class ElementStyle(
    // Placement (dp, ×, degrees)
    val dx: Float = 0f, val dy: Float = 0f, val scale: Float = 1f, val rotation: Float = 0f,
    // Look
    val alpha: Float = 1f, val hidden: Boolean = false, val z: Int = 0,
    val tint: TColor? = null, val tintAmount: Float = 0.35f, val blur: Float = 0f,
    // Motion
    val enter: EnterFx = EnterFx.NONE, val enterDelayMs: Int = 0, val enterMs: Int = 520, val enterCurve: CurvePreset = CurvePreset.DELUXE,
    val idle: IdleFx = IdleFx.NONE, val idleAmount: Float = 0.5f, val idlePeriodMs: Int = 2400,
    // Text engine (only for elements drawn with AbsText)
    val textFx: TextEffect? = null,
) {
    val isDefault: Boolean get() = this == DEFAULT
    val movesOrLooks: Boolean get() = dx != 0f || dy != 0f || scale != 1f || rotation != 0f || alpha != 1f || hidden || tint != null || blur > 0f

    fun clamped() = copy(
        dx = dx.coerceIn(-600f, 600f), dy = dy.coerceIn(-1200f, 1200f), scale = scale.coerceIn(0.2f, 4f),
        rotation = ((rotation + 540f) % 360f) - 180f, alpha = alpha.coerceIn(0f, 1f), z = z.coerceIn(-9, 9),
        tintAmount = tintAmount.coerceIn(0f, 1f), blur = blur.coerceIn(0f, 24f),
        enterDelayMs = enterDelayMs.coerceIn(0, 3000), enterMs = enterMs.coerceIn(80, 2500),
        idleAmount = idleAmount.coerceIn(0f, 1f), idlePeriodMs = idlePeriodMs.coerceIn(300, 8000),
    )

    companion object { val DEFAULT = ElementStyle() }
}

/** Animation engine admin controls. [speed] scales every animation in the app (2 = twice as fast). */
data class MotionLab(
    val speed: Float = 1f,
    val idle: Boolean = true,
    /** 3D stage frame cap: 0 = follow quality tier. */
    val stageFps: Int = 0,
    val textFx: Boolean = true,
) {
    fun clamped() = copy(speed = speed.coerceIn(0.25f, 3f), stageFps = if (stageFps in STAGE_FPS) stageFps else 0)
    /** Compose MotionDurationScale factor (durations are multiplied by it). */
    val durationScale: Float get() = 1f / speed.coerceIn(0.25f, 3f)
    companion object { val STAGE_FPS = listOf(0, 30, 45, 60, 90, 120) }
}

enum class WelcomeLength(val label: String, val scale: Float) { SHORT("Short", 0.7f), NORMAL("Normal", 1f), LONG("Long", 1.35f) }

data class WelcomeConfig(
    val titleIntro: TextEffect = TextEffect.SPLIT_RISE,
    val titleLoop: TextEffect = TextEffect.CHROME,
    val greetFx: TextEffect = TextEffect.SCRAMBLE,
    val length: WelcomeLength = WelcomeLength.NORMAL,
    val editorIntro: Boolean = true,
)

data class StudioPack(
    val elements: Map<String, ElementStyle> = emptyMap(),
    val motion: MotionLab = MotionLab(),
    val welcome: WelcomeConfig = WelcomeConfig(),
) {
    fun style(id: String): ElementStyle = elements[id] ?: ElementStyle.DEFAULT
    fun with(id: String, s: ElementStyle): StudioPack {
        val c = s.clamped()
        return copy(elements = if (c.isDefault) elements - id else elements + (id to c))
    }
    val editedCount: Int get() = elements.size
}

/** Pure animation maths for element motion. All functions return identity at the end / at amount 0. */
object StudioMotion {
    fun enter(fx: EnterFx, t: Float): Xf {
        if (fx == EnterFx.NONE || t >= 1f) return Xf.ID
        val c = t.coerceIn(0f, 1.3f)
        val inv = 1f - c
        val a = t.coerceIn(0f, 1f).let { (it * 1.6f).coerceAtMost(1f) }
        return when (fx) {
            EnterFx.NONE -> Xf.ID
            EnterFx.FADE -> Xf(alpha = t.coerceIn(0f, 1f))
            EnterFx.RISE -> Xf(alpha = a, ty = 36f * inv)
            EnterFx.DROP -> Xf(alpha = a, ty = -48f * inv)
            EnterFx.POP -> Xf(alpha = a, scale = 0.4f + 0.6f * c)
            EnterFx.SLIDE_LEFT -> Xf(alpha = a, tx = 90f * inv)
            EnterFx.SLIDE_RIGHT -> Xf(alpha = a, tx = -90f * inv)
            EnterFx.ZOOM -> Xf(alpha = a, scale = 1.6f - 0.6f * c)
            EnterFx.BLUR_IN -> Xf(alpha = a, blur = 18f * inv.coerceAtLeast(0f), scale = 1.06f - 0.06f * c)
            EnterFx.FLIP -> Xf(alpha = if (c < 0.5f) c * 2f else 1f, rotX = 90f * inv)
            EnterFx.SWING -> Xf(alpha = a, rot = -14f * inv, ty = 12f * inv)
        }
    }

    /** [phase] = seconds × speed / period, any real number; [amount] 0–1. */
    fun idle(fx: IdleFx, phase: Float, amount: Float): Xf {
        if (fx == IdleFx.NONE || amount <= 0f) return Xf.ID
        val s = sin(phase * 2f * PI.toFloat())
        return when (fx) {
            IdleFx.NONE -> Xf.ID
            IdleFx.FLOAT -> Xf(ty = -8f * amount * s)
            IdleFx.PULSE -> Xf(scale = 1f + 0.08f * amount * abs(s))
            IdleFx.BREATHE -> Xf(scale = 1f + 0.035f * amount * s, alpha = 1f - 0.18f * amount * (0.5f + 0.5f * s))
            IdleFx.SWAY -> Xf(rot = 6f * amount * s)
            IdleFx.SPIN -> Xf(rot = ((phase * amount) % 1f) * 360f)
            IdleFx.WOBBLE -> Xf(rot = 3f * amount * sin(phase * 4f * PI.toFloat()), scale = 1f + 0.03f * amount * s)
            IdleFx.BLINK -> Xf(alpha = 1f - amount * 0.7f * (if ((phase % 1f + 1f) % 1f < 0.12f) 1f else 0f))
        }
    }

    /** Eased enter progress for raw t (0–1) with the element's curve. */
    fun eased(curve: CurvePreset, t: Float): Float = Easings.cubicBezier(t, curve.x1, curve.y1, curve.x2, curve.y2)
}

/** Undo / redo stack (CapCut-style), capped. */
class History<T>(private val limit: Int = 80) {
    private val undo = ArrayDeque<T>()
    private val redo = ArrayDeque<T>()
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()

    /** Record [before] as an undo point (call before applying a change). */
    fun record(before: T) {
        if (undo.lastOrNull() == before) return
        undo.addLast(before)
        while (undo.size > limit) undo.removeFirst()
        redo.clear()
    }

    fun undo(current: T): T? = undo.removeLastOrNull()?.also { redo.addLast(current) }
    fun redo(current: T): T? = redo.removeLastOrNull()?.also { undo.addLast(current) }
    fun clear() { undo.clear(); redo.clear() }
}

/** Text codec for prefs / clipboard / publishing. Unknown keys are ignored, bad values fall back. */
object StudioCodec {
    private const val HEADER = "absolution-studio-pack/1"

    fun cleanId(id: String) = id.lowercase().filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }.take(48)

    fun encodeStyle(s: ElementStyle): String {
        val d = ElementStyle.DEFAULT
        val parts = mutableListOf<String>()
        fun f(k: String, v: Float, dv: Float) { if (v != dv) parts += "$k=$v" }
        fun i(k: String, v: Int, dv: Int) { if (v != dv) parts += "$k=$v" }
        f("dx", s.dx, d.dx); f("dy", s.dy, d.dy); f("sc", s.scale, d.scale); f("rot", s.rotation, d.rotation)
        f("a", s.alpha, d.alpha); if (s.hidden) parts += "hid=1"; i("z", s.z, d.z)
        s.tint?.let { parts += "tint=${it.name}" }; f("ta", s.tintAmount, d.tintAmount); f("bl", s.blur, d.blur)
        if (s.enter != d.enter) parts += "in=${s.enter.name}"; i("ind", s.enterDelayMs, d.enterDelayMs); i("inms", s.enterMs, d.enterMs)
        if (s.enterCurve != d.enterCurve) parts += "inc=${s.enterCurve.name}"
        if (s.idle != d.idle) parts += "idle=${s.idle.name}"; f("ida", s.idleAmount, d.idleAmount); i("idp", s.idlePeriodMs, d.idlePeriodMs)
        s.textFx?.let { parts += "tx=${it.name}" }
        return parts.joinToString(";")
    }

    fun decodeStyle(raw: String): ElementStyle {
        val m = raw.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }.toMap()
        val d = ElementStyle.DEFAULT
        fun f(k: String, dv: Float) = m[k]?.toFloatOrNull()?.takeIf { it.isFinite() } ?: dv
        fun i(k: String, dv: Int) = m[k]?.toIntOrNull() ?: dv
        return ElementStyle(
            dx = f("dx", d.dx), dy = f("dy", d.dy), scale = f("sc", d.scale), rotation = f("rot", d.rotation),
            alpha = f("a", d.alpha), hidden = m["hid"] == "1", z = i("z", d.z),
            tint = TColor.entries.firstOrNull { it.name == m["tint"] }, tintAmount = f("ta", d.tintAmount), blur = f("bl", d.blur),
            enter = EnterFx.entries.firstOrNull { it.name == m["in"] } ?: d.enter, enterDelayMs = i("ind", d.enterDelayMs), enterMs = i("inms", d.enterMs),
            enterCurve = CurvePreset.entries.firstOrNull { it.name == m["inc"] } ?: d.enterCurve,
            idle = IdleFx.entries.firstOrNull { it.name == m["idle"] } ?: d.idle, idleAmount = f("ida", d.idleAmount), idlePeriodMs = i("idp", d.idlePeriodMs),
            textFx = TextEffect.parse(m["tx"]),
        ).clamped()
    }

    fun encode(p: StudioPack): String = buildString {
        appendLine(HEADER)
        val m = p.motion
        appendLine("motion=speed=${m.speed};idle=${m.idle};fps=${m.stageFps};text=${m.textFx}")
        val w = p.welcome
        appendLine("welcome=ti=${w.titleIntro.name};tl=${w.titleLoop.name};gr=${w.greetFx.name};len=${w.length.name};ed=${w.editorIntro}")
        p.elements.toSortedMap().forEach { (id, s) -> appendLine("el:${cleanId(id)}=${encodeStyle(s)}") }
    }.trimEnd()

    /** Returns null if [raw] isn't a studio pack at all. */
    fun decode(raw: String?): StudioPack? {
        val lines = raw?.trim()?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() } ?: return null
        if (lines.firstOrNull() != HEADER) return null
        var motion = MotionLab(); var welcome = WelcomeConfig(); val els = LinkedHashMap<String, ElementStyle>()
        fun kv(s: String) = s.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        for (l in lines.drop(1)) {
            when {
                l.startsWith("motion=") -> kv(l.removePrefix("motion=")).let { m ->
                    motion = MotionLab(
                        speed = m["speed"]?.toFloatOrNull() ?: 1f, idle = m["idle"]?.toBooleanStrictOrNull() ?: true,
                        stageFps = m["fps"]?.toIntOrNull() ?: 0, textFx = m["text"]?.toBooleanStrictOrNull() ?: true,
                    ).clamped()
                }
                l.startsWith("welcome=") -> kv(l.removePrefix("welcome=")).let { m ->
                    val d = WelcomeConfig()
                    welcome = WelcomeConfig(
                        titleIntro = TextEffect.parse(m["ti"])?.takeIf { it.intro || it == TextEffect.NONE } ?: d.titleIntro,
                        titleLoop = TextEffect.parse(m["tl"])?.takeIf { it.loops || it == TextEffect.NONE } ?: d.titleLoop,
                        greetFx = TextEffect.parse(m["gr"]) ?: d.greetFx,
                        length = WelcomeLength.entries.firstOrNull { it.name == m["len"] } ?: d.length,
                        editorIntro = m["ed"]?.toBooleanStrictOrNull() ?: d.editorIntro,
                    )
                }
                l.startsWith("el:") -> {
                    val eq = l.indexOf('=')
                    if (eq > 3) {
                        val id = cleanId(l.substring(3, eq))
                        val s = decodeStyle(l.substring(eq + 1))
                        if (id.isNotEmpty() && !s.isDefault) els[id] = s
                    }
                }
            }
        }
        return StudioPack(els, motion, welcome)
    }
}
