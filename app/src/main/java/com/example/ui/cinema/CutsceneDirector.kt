package com.example.ui.cinema

/**
 * 🎬 Decides WHEN a cutscene may play (pure logic, unit-tested; no Android here).
 *
 * Rules (docs/CUTSCENE_PLAN.md):
 *  - Settings → Cinema: OFF (none) · BIG (big moments + mob micro-cuts, spaced out) · MAX (everything, tighter).
 *  - Big moments (ambush, kills, the Twin getting beaten, defeat, MVP…) need ≥ [BIG_GAP_MS] since the last
 *    cut ended; if one is playing they wait in a single "next" slot instead of being lost.
 *  - Mob micro-cuts need ≥ 20 s (MAX) / 45 s (BIG) since the last cut, never the same kind twice in a row
 *    and never the same kind within [MICRO_REPEAT_MS]. While a cut plays, micro-cuts are simply dropped.
 *  - Social EQ freeze (sad / awkward / serious): nothing plays.
 *  - Keyboard rule: never steal the screen while someone is typing. Big moments wait for the keyboard to
 *    close (up to [PENDING_TTL_MS]); micro-cuts are dropped.
 */
class CutsceneDirector(private val clock: () -> Long = System::currentTimeMillis) {

    enum class Mode { OFF, BIG, MAX }
    enum class Decision { PLAY, DEFER, DROP }

    /** One cutscene request; [extra] carries the JS spec fields (name, dmg, hpFrom/To/Max, text, twin…). */
    data class Cut(
        val kind: String,
        val big: Boolean,
        val seed: Int,
        val a: String = "",
        val b: String = "",
        val extra: Map<String, Any> = emptyMap(),
        val at: Long = 0L
    )

    var mode: Mode = Mode.BIG
    /** Room is in a Social-EQ freeze (sad / awkward / serious talk). */
    var frozenUntil: Long = 0L
    var keyboardOpen: Boolean = false

    private var playing: Cut? = null
    private var playingSince = 0L
    private var lastEnd = 0L
    private var lastKind = ""
    private val microSeen = HashMap<String, Long>()
    var pending: Cut? = null
        private set
    /** Cuts actually started (for the debug HUD and tests). */
    var started = 0
        private set

    val isPlaying: Boolean get() = playing != null

    private fun microGap() = if (mode == Mode.MAX) 20_000L else 45_000L

    /** Should [cut] play now? PLAY marks it as playing (call [onEnded] when the stage reports cinemaEnd). */
    fun request(cut: Cut): Decision {
        val now = clock()
        val c = if (cut.at == 0L) cut.copy(at = now) else cut
        val d = decide(c, now)
        when (d) {
            Decision.PLAY -> markPlaying(c, now)
            Decision.DEFER -> if (pending == null || (c.big && pending?.big != true)) pending = c
            Decision.DROP -> Unit
        }
        return d
    }

    private fun decide(c: Cut, now: Long): Decision {
        if (mode == Mode.OFF) return Decision.DROP
        if (now < frozenUntil) return Decision.DROP
        expireStuck(now)
        if (c.big) {
            if (playing != null || keyboardOpen) return Decision.DEFER
            if (lastEnd > 0 && now - lastEnd < BIG_GAP_MS) return Decision.DEFER
            return Decision.PLAY
        }
        // micro-cut
        if (playing != null || keyboardOpen) return Decision.DROP
        if (lastEnd > 0 && now - lastEnd < microGap()) return Decision.DROP
        if (c.kind == lastKind) return Decision.DROP
        microSeen[c.kind]?.let { if (now - it < MICRO_REPEAT_MS) return Decision.DROP }
        return Decision.PLAY
    }

    private fun markPlaying(c: Cut, now: Long) {
        playing = c; playingSince = now; lastKind = c.kind; started++
        if (!c.big) microSeen[c.kind] = now
        if (pending === c) pending = null
    }

    /** A cut that never reported its end (renderer reset, chat closed) frees the slot after [STUCK_MS]. */
    private fun expireStuck(now: Long) {
        if (playing != null && now - playingSince > STUCK_MS) { playing = null; lastEnd = playingSince }
    }

    /** The stage finished (or the user skipped). */
    fun onEnded() {
        if (playing == null) return
        playing = null
        lastEnd = clock()
    }

    /**
     * Called on cinemaEnd, keyboard close and a slow tick: returns the waiting big moment when it may go now
     * (and marks it playing), drops it once it's older than [PENDING_TTL_MS].
     */
    fun pollPending(): Cut? {
        val p = pending ?: return null
        val now = clock()
        if (now - p.at > PENDING_TTL_MS || mode == Mode.OFF || now < frozenUntil) { pending = null; return null }
        expireStuck(now)
        if (playing != null || keyboardOpen) return null
        if (lastEnd > 0 && now - lastEnd < BIG_GAP_MS) return null
        pending = null
        markPlaying(p, now)
        return p
    }

    /** Leaving the chat / a new battle: forget everything. */
    fun reset() {
        playing = null; pending = null; lastEnd = 0L; lastKind = ""; microSeen.clear()
    }

    companion object {
        const val BIG_GAP_MS = 6_000L
        const val MICRO_REPEAT_MS = 120_000L
        const val PENDING_TTL_MS = 20_000L
        const val STUCK_MS = 20_000L

        /** Kinds in assets/cinema/cutscene.js (kept in sync by CutsceneDirectorTest). */
        val BIG_KINDS = setOf("ambush", "killSkeleton", "killDragon", "beatTwin", "doubleTeam", "transform", "stagger", "twinDown", "defeat", "mvp", "escape")
        val MICRO_KINDS = setOf("golem", "warden", "creeper", "shades", "allay", "villager", "dragon", "skeleton", "wolf", "ultimate", "rally", "ghost")

        /** Player-HP thresholds (fractions of max) that trigger "villain beats up the Twin". */
        val HP_MARKS = listOf(0.75, 0.5, 0.25)

        /** Which HP mark (if any) a hit from [from] to [to] of [max] crosses; 0 HP is the twinDown scene instead. */
        fun crossedMark(from: Int, to: Int, max: Int): Double? {
            if (max <= 0 || to <= 0 || to >= from) return null
            return HP_MARKS.firstOrNull { m -> from > max * m && to <= max * m }
        }

        /** Same seed on every phone in the room: derived from the siege op id. */
        fun seedOf(sid: String): Int = (sid.hashCode() and 0x7fffffff).coerceAtLeast(1)

        /** The siege op id starts with the publish time in base 36; old replayed ops never trigger cuts. */
        fun sidTime(sid: String): Long = sid.substringBefore('-').toLongOrNull(36) ?: 0L
    }
}
