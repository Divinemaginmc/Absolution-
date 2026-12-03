package com.example.ui.cinema

import android.content.Context
import android.util.Log
import com.example.ai.brains.MobBrainRouter
import com.example.ui.chat.MobStage
import com.example.voice.VoiceCharacter
import com.example.voice.VoiceQueueManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Settings → Cinema. */
object CinemaPrefs {
    val LABELS = listOf("Off", "Big moments + mobs", "Max")
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("absolution_cinema", Context.MODE_PRIVATE)
    fun mode(c: Context): CutsceneDirector.Mode =
        CutsceneDirector.Mode.entries.getOrElse(prefs(c).getInt("mode", 1)) { CutsceneDirector.Mode.BIG }
    fun setMode(c: Context, m: CutsceneDirector.Mode) { prefs(c).edit().putInt("mode", m.ordinal).apply(); CutsceneRuntime.director.mode = m }
}

/**
 * 🎬 Runtime glue: SiegeEngine hooks → [CutsceneDirector] → `window.Cinema` (assets/cinema/cutscene.js),
 * plus the voices (each mob's own Groq brain writes the line, the bank covers offline / budget) and the
 * stage cues (cinemaStart / cinemaEnd) that drive tap-to-skip.
 *
 * The cut itself is seeded by the siege op id, so everyone in the room sees the same scene; skipping only
 * affects your phone.
 */
object CutsceneRuntime {
    private const val TAG = "Cutscene"
    val director = CutsceneDirector()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var app: Context? = null

    private val _playing = MutableStateFlow(false)
    /** True from play → cinemaEnd: the chat is covered, every touch on the stage = skip. */
    val playing: StateFlow<Boolean> = _playing

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        director.mode = CinemaPrefs.mode(context)
        // Slow tick: a big moment waiting for the keyboard / the gap gets its turn.
        scope.launch { while (true) { delay(1_000L); pump() } }
    }

    /** Someone is typing (draft not empty). Sending (draft cleared) lets a waiting big moment through. */
    fun setKeyboard(open: Boolean) {
        if (director.keyboardOpen == open) return
        director.keyboardOpen = open
        if (!open) pump()
    }

    fun setFrozenUntil(t: Long) { director.frozenUntil = t }

    /** Ask for a cutscene. Old replayed siege ops (> 15 s) never play. */
    fun request(cut: CutsceneDirector.Cut, sid: String = "") {
        if (app == null || !MobStage.isActive) return
        if (sid.isNotBlank()) {
            val t = CutsceneDirector.sidTime(sid)
            if (t > 0 && System.currentTimeMillis() - t > 15_000L) return
        }
        when (director.request(cut)) {
            CutsceneDirector.Decision.PLAY -> start(cut)
            else -> Unit
        }
    }

    private fun pump() { director.pollPending()?.let { start(it) } }

    private fun start(cut: CutsceneDirector.Cut) {
        app?.let { com.example.engine.cinema.LineBank.init(it) }
        val beats = CutsceneLines.script(cut.kind, cut.a, cut.b, (cut.extra["name"] as? String).orEmpty())
        val o = JSONObject().put("op", "play").put("kind", cut.kind).put("seed", cut.seed).put("talk", beats.size)
        if (cut.a.isNotBlank()) o.put("a", cut.a)
        if (cut.b.isNotBlank()) o.put("b", cut.b)
        cut.extra.forEach { (k, v) -> o.put(k, v) }
        if (!o.has("twin")) app?.let { c -> runCatching { o.put("twin", com.example.siege.TwinProfile.load(c).toJson()) } }
        _playing.value = true
        val token = ++playToken; gotStart = false
        o.put("tok", token)
        MobStage.cinema(o)
        speak(beats)
        // Watchdogs: never leave the chat covered / touches swallowed if the stage goes quiet.
        scope.launch {
            delay(4_000L); if (token == playToken && !gotStart && _playing.value) { Log.w(TAG, "no cinemaStart for ${cut.kind}"); release() }
            delay(16_000L); if (token == playToken && _playing.value) { Log.w(TAG, "no cinemaEnd for ${cut.kind}"); MobStage.cinema(JSONObject().put("op", "stop")); release() }
        }
    }
    @Volatile private var playToken = 0
    @Volatile private var gotStart = false
    private fun release() { _playing.value = false; director.onEnded() }

    /** Lines are written now, while the opening shots play, and arrive in time for the talk phase. */
    private fun speak(beats: List<CutsceneLines.Beat>) {
        if (beats.isEmpty()) return
        scope.launch {
            beats.forEach { b ->
                val ch = VoiceCharacter.entries.firstOrNull { it.id == b.who } ?: return@forEach
                val text = withTimeoutOrNull(3_500L) {
                    runCatching { MobBrainRouter.line(ch, b.situation) { b.bank.random() }.text }.getOrNull()
                } ?: b.bank.random()
                if (!_playing.value) return@launch // skipped before the line was ready
                VoiceQueueManager.say(ch, text.take(160), VoiceQueueManager.Priority.CINEMATIC)
            }
        }
    }

    /** Stage cues from cutscene.js. */
    fun onCue(kind: String, id: String) {
        // id = "<kind>#<token>": a late cue from an older (stopped) cut must not release the current one.
        val tok = id.substringAfterLast('#', "").toIntOrNull()
        if (tok != null && tok != playToken) return
        when (kind) {
            "cinemaStart" -> { gotStart = true; _playing.value = true }
            "cinemaEnd" -> { release(); pump() }
        }
    }

    /** Any tap on the stage during a cut (local only). */
    fun skip() {
        if (!_playing.value) return
        MobStage.cinema(JSONObject().put("op", "skip"))
    }

    /** Leaving the chat / new battle. */
    fun stop() {
        if (_playing.value) MobStage.cinema(JSONObject().put("op", "stop"))
        _playing.value = false
        director.reset()
    }

    fun newBattle() { stop(); MobStage.cinema(JSONObject().put("op", "reset")) }

    /** /cutscene cheat: play [kind] right now (bypasses the gaps, not Settings → Off). */
    fun force(kind: String, villain: String = "herobrine", name: String = ""): Boolean {
        val big = kind in CutsceneDirector.BIG_KINDS
        if (!big && kind !in CutsceneDirector.MICRO_KINDS) return false
        if (director.mode == CutsceneDirector.Mode.OFF) return false
        if (_playing.value) stop()
        director.reset()
        val cut = CutsceneDirector.Cut(kind, big, (System.nanoTime() and 0x7fffffff).toInt().coerceAtLeast(1), a = villain, b = "herobrine",
            extra = buildMap { if (name.isNotBlank()) put("name", name); if (kind == "beatTwin") { put("hpFrom", 80); put("hpTo", 58); put("hpMax", 100) } })
        val kb = director.keyboardOpen
        director.keyboardOpen = false // the cheat was just sent
        val d = director.request(cut)
        director.keyboardOpen = kb
        if (d == CutsceneDirector.Decision.PLAY) start(cut) else Log.d(TAG, "force $kind → $d")
        return d == CutsceneDirector.Decision.PLAY
    }
}
