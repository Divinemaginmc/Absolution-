package com.example.siege

import android.content.Context
import android.util.Log
import com.example.ai.brains.MobBrainRouter
import com.example.ai.magin.MaginEmotion
import com.example.chat.ChatEngine
import com.example.chat.ChatMessage
import com.example.ui.chat.MaginInstinct
import com.example.ui.chat.MobStage
import com.example.ui.chat.VibeScanner
import com.example.ui.chat.isImageMessage
import com.example.voice.VoiceCharacter
import com.example.voice.VoiceQueueManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

/**
 * ⚔️ SIEGE: Herobrine and Entity 303 ambush the chat the INSTANT hype or tension peaks.
 *
 *  - The elected referee phone is the director: it grades every human message, decides beats and
 *    broadcasts each op on `<topic>/magin` as `{"t":"siege",…}`. Every phone (director included)
 *    applies the same ops, so the whole room sees the same ambush, HP bars and dead mobs.
 *  - Permadeath: the ambush slays the Skeleton (Entity 303) and the Ender Dragon (Herobrine).
 *    They stay dead across restarts until the villains FORFEIT (HP 0, the chat cools for 4 min of
 *    active chat, or 30 min of silence). Then the golden resurrection. No 24 h cap.
 *  - Social EQ: sad / awkward / serious moments freeze ambushes and attacks, and the Allay or the
 *    Sunglasses Creeper changes the subject gracefully.
 */
object SiegeEngine {
    private const val TAG = "SiegeEngine"
    private const val HP_MAX = 1000

    enum class Grade(val dmg: Int) { MID(10), CAP(0), COOL(40), REAL(70), SAVAGE(90), GODLIKE(200) }

    /** Room state (persisted per conversation). */
    class Room(val conv: String) {
        var phase = "peace" // peace | battle
        var seed = 0
        var startedAt = 0L
        var hpH = HP_MAX
        var hpE = HP_MAX
        var slainSk = false
        var slainDr = false
        var lastAmbushAt = 0L
        var lastMsgAt = 0L
        var lowSince = 0L
        var freezeUntil = 0L
        var beatCount = 0
        val seenSid = LinkedHashSet<String>()
        val graded = LinkedHashSet<String>()
        var primed = false

        fun toJson(): JSONObject = JSONObject().put("phase", phase).put("seed", seed).put("startedAt", startedAt)
            .put("hpH", hpH).put("hpE", hpE).put("sk", slainSk).put("dr", slainDr).put("lastAmbushAt", lastAmbushAt)
            .put("lastMsgAt", lastMsgAt).put("lowSince", lowSince)

        fun read(o: JSONObject) {
            phase = o.optString("phase", "peace"); seed = o.optInt("seed"); startedAt = o.optLong("startedAt")
            hpH = o.optInt("hpH", HP_MAX); hpE = o.optInt("hpE", HP_MAX); slainSk = o.optBoolean("sk"); slainDr = o.optBoolean("dr")
            lastAmbushAt = o.optLong("lastAmbushAt"); lastMsgAt = o.optLong("lastMsgAt"); lowSince = o.optLong("lowSince")
        }
    }

    data class Hud(val conv: String, val on: Boolean, val hpH: Int, val hpE: Int, val slainSk: Boolean, val slainDr: Boolean)

    private val _hud = MutableStateFlow<Hud?>(null)
    /** Boss bars + slain chips for the open chat (null = peace). */
    val hud: StateFlow<Hud?> = _hud.asStateFlow()

    @Volatile private var app: Context? = null
    private val rooms = HashMap<String, Room>()
    private var current: String? = null
    private var publisher: ((String, String) -> Unit)? = null
    private val bg by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    fun attach(context: Context) {
        app = context.applicationContext
        MobBrainRouter.attach(context)
    }

    // ================================================================== lifecycle (MaginRefereeController)

    fun open(context: Context, conv: String, publish: (String, String) -> Unit) {
        attach(context)
        current = conv
        publisher = publish
        val r = room(conv)
        // Ask the director for the live state (latecomers join mid-siege in sync).
        publish(conv, sig("hello").toString())
        resync(r)
    }

    fun close(conv: String) {
        if (current == conv) {
            current = null
            _hud.value = null
            VoiceQueueManager.stopAll()
        }
    }

    /** The stage WebView just became ready / visible: push the open chat's siege state to it. */
    fun onStageReady() { current?.let { resync(room(it)) } }

    fun twinChanged(p: TwinProfile) {
        if (current != null) MobStage.siege(JSONObject().put("op", "twin").put("twin", p.toJson()))
    }

    // ================================================================== room signals

    fun onSignal(conv: String, o: JSONObject, elected: Boolean) {
        val r = room(conv)
        when (o.optString("op")) {
            "hello" -> if (elected && (r.phase == "battle" || r.slainSk || r.slainDr)) {
                publish(conv, sig("state").put("st", r.toJson()))
            }
            "state" -> {
                val st = o.optJSONObject("st") ?: return
                if (!dedupe(r, o)) return
                if (st.optLong("startedAt") == r.startedAt && r.phase == st.optString("phase")) return
                r.read(st); save(r); resync(r)
            }
            else -> if (dedupe(r, o)) apply(r, o)
        }
    }

    private fun dedupe(r: Room, o: JSONObject): Boolean {
        val sid = o.optString("sid")
        if (sid.isBlank()) return true
        if (!r.seenSid.add(sid)) return false
        while (r.seenSid.size > 200) r.seenSid.remove(r.seenSid.first())
        return true
    }

    // ================================================================== director (elected phone)

    /**
     * Every scanner beat of the open chat (peak or not). Only the [elected] phone directs; the others
     * simply follow the broadcast ops.
     */
    fun onBeat(conv: String, beat: VibeScanner.Beat?, messages: List<ChatMessage>, elected: Boolean) {
        val ctx = app ?: return
        val r = room(conv)
        val humans = messages.filter { it.senderId != ChatEngine.MAGIN_ID && it.text.isNotBlank() && !isImageMessage(it.text) }
        if (!r.primed) { humans.takeLast(40).forEach { r.graded.add(it.id) }; r.primed = true; return }
        val fresh = humans.filter { r.graded.add(it.id) }
        while (r.graded.size > 400) r.graded.remove(r.graded.first())
        if (fresh.isEmpty()) return
        val now = System.currentTimeMillis()
        r.lastMsgAt = now
        if (!elected) { save(r); return }
        val intensity = SiegePrefs.intensity(ctx)
        val reading = beat?.reading ?: VibeScanner.Reading.CALM

        // 🧠 Social EQ first: sad / awkward / serious → freeze + graceful subject change.
        val last = fresh.last()
        val cues = MaginInstinct.cues(last.text)
        if (cues.sad || isAwkward(last.text, humans)) {
            val wasFrozen = r.freezeUntil > now
            r.freezeUntil = now + 3 * 60_000L
            if (!wasFrozen) smoothChange(conv, r, sad = cues.sad, humans)
            save(r); return
        }
        if (r.freezeUntil > now) { save(r); return }

        if (r.phase == "battle") {
            battleBeat(conv, r, fresh, humans, beat, reading, now)
        } else if (intensity > SiegePrefs.OFF && now - r.lastAmbushAt >= SiegePrefs.ambushGapMs(intensity)) {
            if (shouldAmbush(beat, reading)) startAmbush(conv, r, humans, now)
        }
        save(r)
    }

    /** 15 s heartbeat from the controller: cool-down / idle forfeit checks. */
    fun tick(conv: String, elected: Boolean) {
        if (!elected) return
        val r = room(conv)
        if (r.phase != "battle") return
        val now = System.currentTimeMillis()
        val idle = r.lastMsgAt > 0 && now - r.lastMsgAt > 30 * 60_000L
        val bored = r.lowSince > 0 && now - r.lowSince > 4 * 60_000L
        if (idle || bored) publishApply(conv, r, sig("forfeit").put("why", if (idle) "idle" else "bored"))
    }

    private fun shouldAmbush(beat: VibeScanner.Beat?, reading: VibeScanner.Reading): Boolean {
        val emo = runCatching { MaginEmotion.currentSnapshot().arousal }.getOrDefault(0f)
        val meter = (reading.tension * 100f) + (reading.momentum * 60f) + (reading.humor * 40f) + (emo.coerceAtLeast(0f) * 30f)
        val hypeMode = emo > 0.85f
        val peak = beat?.peak?.kind
        val peakHit = peak == VibeScanner.PeakKind.ROAST_EXCHANGE || peak == VibeScanner.PeakKind.HYPE_STREAK ||
            peak == VibeScanner.PeakKind.BETRAYAL || peak == VibeScanner.PeakKind.KNOCKOUT
        return meter >= 80f || hypeMode || peakHit || beat?.tier == VibeScanner.Tier.FIVE_STAR
    }

    private fun startAmbush(conv: String, r: Room, humans: List<ChatMessage>, now: Long) {
        val o = sig("ambush").put("seed", Random.nextInt(1, 1_000_000)).put("at", now)
        publishApply(conv, r, o)
        val recent = humans.takeLast(6).map { "${it.senderName}: ${it.text}" }
        // Instant bank lines (no waiting on a network), then the brains upgrade the follow-ups.
        say(conv, r, VoiceCharacter.HEROBRINE, Lines.pick(Lines.AMBUSH_HB), ai = false)
        brainSay(conv, r, VoiceCharacter.ENTITY_303, "You just ambushed this chat and slashed the Skeleton to bones. Taunt them.", recent, Lines.SLAY_SK)
        brainSay(conv, r, VoiceCharacter.MAGIN_X, "Herobrine and Entity 303 just invaded and killed the Skeleton and the Ender Dragon. Rally the humans: every great message damages the villains.", recent, Lines.MAGIN_RALLY)
    }

    private fun battleBeat(
        conv: String, r: Room, fresh: List<ChatMessage>, humans: List<ChatMessage>,
        beat: VibeScanner.Beat?, reading: VibeScanner.Reading, now: Long
    ) {
        r.beatCount++
        // Cool-down timer (tension < 0.25 for 4 minutes of active chat → villains get bored).
        if (reading.tension < 0.25f && reading.humor < 0.3f) { if (r.lowSince == 0L) r.lowSince = now } else r.lowSince = 0L
        val recent = humans.takeLast(6).map { "${it.senderName}: ${it.text}" }
        for (m in fresh) {
            val g = grade(m, humans, beat?.peak)
            val alive = listOfNotNull("herobrine".takeIf { r.hpH > 0 }, "e303".takeIf { r.hpE > 0 })
            if (alive.isEmpty()) break
            if (g == Grade.CAP) {
                val who = alive.last()
                publishApply(conv, r, sig("heal").put("who", who).put("amt", 20).put("id", m.id))
                publishApply(conv, r, sig("hit").put("grade", "CAP").put("dmg", 0).put("id", m.id).put("target", who))
                if (Random.nextInt(3) == 0) say(conv, r, VoiceCharacter.ENTITY_303, Lines.pick(Lines.CAP_HEAL))
                continue
            }
            val target = if (alive.size == 2) (if (r.hpH >= r.hpE) "herobrine" else "e303") else alive.first()
            val from = if (g == Grade.GODLIKE) "magin" else "twin"
            publishApply(conv, r, sig("hit").put("grade", g.name).put("dmg", g.dmg).put("id", m.id).put("target", target).put("from", from))
            when (g) {
                Grade.GODLIKE -> brainSay(conv, r, VoiceCharacter.MAGIN_X, "${m.senderName} just landed a legendary message: \"${m.text.take(120)}\". It hit the villains for 200. Hype it.", recent, Lines.MAGIN_GODLIKE)
                Grade.SAVAGE, Grade.REAL -> if (Random.nextInt(3) == 0) {
                    val ch = if (target == "e303") VoiceCharacter.ENTITY_303 else VoiceCharacter.HEROBRINE
                    say(conv, r, ch, Lines.pick(if (ch == VoiceCharacter.HEROBRINE) Lines.HURT_HB else Lines.HURT_E3))
                } else if (Random.nextInt(4) == 0) say(conv, r, VoiceCharacter.TWIN, Lines.pick(Lines.TWIN_CHEER))
                else -> Unit
            }
        }
        if (r.hpH <= 0 && r.hpE <= 0) {
            publishApply(conv, r, sig("forfeit").put("why", "defeat"))
            return
        }
        // Villains strike back every few beats, aimed at a recent bubble, never at a sad one.
        if (r.beatCount % 3 == 0) {
            val alive = listOfNotNull("herobrine".takeIf { r.hpH > 0 }, "e303".takeIf { r.hpE > 0 })
            val target = humans.takeLast(4).lastOrNull { !MaginInstinct.cues(it.text).sad } ?: return
            val who = alive.randomOrNull() ?: return
            publishApply(conv, r, sig("attack").put("who", who).put("id", target.id))
            if (Random.nextInt(2) == 0) {
                val ch = if (who == "e303") VoiceCharacter.ENTITY_303 else VoiceCharacter.HEROBRINE
                brainSay(conv, r, ch, "You attack ${target.senderName}'s message: \"${target.text.take(100)}\". One cocky line (playful, not cruel).", recent,
                    if (ch == VoiceCharacter.HEROBRINE) Lines.ATTACK_HB else Lines.ATTACK_E3)
            }
        }
    }

    /** Graceful subject change by the Allay (sad) or the Sunglasses Creeper (awkward / dry). */
    private fun smoothChange(conv: String, r: Room, sad: Boolean, humans: List<ChatMessage>) {
        val ch = if (sad) VoiceCharacter.ALLAY else VoiceCharacter.CREEPER_S
        val situation = if (sad) "Someone in the chat seems down. Be warm and kind, no jokes at anyone's expense, gently lift the mood."
        else "The chat just went awkward or a joke flopped. Smoothly and kindly change the subject to something fun, without mocking anyone."
        brainSay(conv, r, ch, situation, humans.takeLast(5).map { "${it.senderName}: ${it.text}" }, if (sad) Lines.ALLAY_KIND else Lines.CREEPER_SMOOTH)
    }

    // ================================================================== grading (deterministic per message)

    private val AWKWARD = Regex("(^|\\s)(awkward|cringe|not funny|that's not funny|bro what|wtf\\?|uhh+|umm+|😐|😬|🫤|\\.\\.\\.)(\\s|$)", RegexOption.IGNORE_CASE)
    private val SERIOUS = Regex("\\b(died|passed away|funeral|hospital|cancer|divorce|suicid|self harm|abuse|emergency|depress)", RegexOption.IGNORE_CASE)

    fun isAwkward(text: String, recent: List<ChatMessage>): Boolean {
        val t = text.trim()
        if (SERIOUS.containsMatchIn(t)) return true
        if (AWKWARD.containsMatchIn(" $t ")) return true
        // A bombed joke: a joke attempt followed by two dry one-word replies from others.
        val tail = recent.takeLast(3)
        return tail.size == 3 && MaginInstinct.cues(tail[0].text).let { it.laugh || it.roast } &&
            tail.drop(1).all { it.senderId != tail[0].senderId && it.text.trim().lowercase(Locale.ROOT) in DRY }
    }

    private val DRY = setOf("ok", "k", "okay", "oh", "bruh", "hm", "hmm", ".", "...", "sure", "right", "lol ok", "mhm", "kk")

    fun grade(m: ChatMessage, recent: List<ChatMessage>, peak: VibeScanner.Peak?): Grade {
        val c = MaginInstinct.cues(m.text)
        val t = m.text.trim()
        val words = t.split(Regex("\\s+")).size
        return when {
            c.cap -> Grade.CAP
            peak?.kind == VibeScanner.PeakKind.KNOCKOUT && peak.targetId == m.id -> Grade.GODLIKE
            c.roast && words >= 12 && (c.laugh || c.hype) -> Grade.GODLIKE
            (c.roast && (c.laugh || c.argue)) || (peak?.kind == VibeScanner.PeakKind.ROAST_EXCHANGE && peak.targetId == m.id) -> Grade.SAVAGE
            c.roast || c.betray || (c.hype && words >= 6) -> Grade.REAL
            c.laugh || c.hype || c.cool || c.respect -> Grade.COOL
            else -> Grade.MID
        }
    }

    // ================================================================== apply (every phone)

    private fun apply(r: Room, o: JSONObject) {
        val ctx = app
        val onScreen = current == r.conv
        when (o.optString("op")) {
            "ambush" -> {
                r.phase = "battle"; r.seed = o.optInt("seed", 7); r.startedAt = o.optLong("at", System.currentTimeMillis())
                r.lastAmbushAt = r.startedAt; r.hpH = HP_MAX; r.hpE = HP_MAX; r.slainSk = true; r.slainDr = true; r.lowSince = 0L; r.beatCount = 0
                if (onScreen && ctx != null) {
                    val intensity = SiegePrefs.intensity(ctx)
                    MobStage.siege(JSONObject().put("op", "ambush").put("seed", r.seed).put("intensity", intensity)
                        .put("quality", SiegePrefs.quality(intensity)).put("twin", TwinProfile.load(ctx).toJson()))
                }
            }
            "hit" -> {
                val dmg = o.optInt("dmg").coerceAtLeast(0)
                if (o.optString("target") == "e303") r.hpE = (r.hpE - dmg).coerceAtLeast(0) else r.hpH = (r.hpH - dmg).coerceAtLeast(0)
                if (onScreen) {
                    MobStage.siege(JSONObject(o.toString()).apply { remove("t"); remove("sid") })
                    MobStage.siege(JSONObject().put("op", "hp").put("herobrine", r.hpH).put("e303", r.hpE))
                }
            }
            "heal" -> {
                val amt = o.optInt("amt", 20)
                if (o.optString("who") == "e303") r.hpE = (r.hpE + amt).coerceAtMost(HP_MAX) else r.hpH = (r.hpH + amt).coerceAtMost(HP_MAX)
                if (onScreen) MobStage.siege(JSONObject().put("op", "heal").put("who", o.optString("who")).put("amt", amt))
            }
            "attack" -> if (onScreen) MobStage.siege(JSONObject().put("op", "attack").put("who", o.optString("who")).put("id", o.optString("id")))
            "forfeit" -> {
                r.phase = "peace"; r.slainSk = false; r.slainDr = false; r.lowSince = 0L
                if (onScreen) MobStage.siege(JSONObject().put("op", "forfeit"))
                if (onScreen) {
                    VoiceQueueManager.say(VoiceCharacter.HEROBRINE, Lines.pick(Lines.FORFEIT_HB), VoiceQueueManager.Priority.CINEMATIC)
                    VoiceQueueManager.say(VoiceCharacter.MAGIN_X, Lines.pick(Lines.RESURRECT), VoiceQueueManager.Priority.CINEMATIC)
                }
            }
            "say" -> if (onScreen) {
                val ch = VoiceCharacter.entries.firstOrNull { it.id == o.optString("who") } ?: return
                val text = o.optString("text").take(240)
                if (text.isNotBlank()) VoiceQueueManager.say(ch, text, VoiceQueueManager.Priority.CINEMATIC)
            }
        }
        save(r)
        if (onScreen) pushHud(r)
    }

    /** The stage reports the moment a mob actually dies (sync for the voice of the killer). */
    fun onStageSlain(id: String) {
        val conv = current ?: return
        val r = room(conv)
        if (r.phase != "battle") return
        if (id == "dragon") VoiceQueueManager.say(VoiceCharacter.HEROBRINE, Lines.pick(Lines.SLAY_DR), VoiceQueueManager.Priority.CINEMATIC)
    }

    private fun resync(r: Room) {
        if (current != r.conv) return
        val ctx = app ?: return
        if (r.phase == "battle") {
            val intensity = SiegePrefs.intensity(ctx)
            MobStage.siege(JSONObject().put("op", "sync").put("seed", r.seed).put("quality", SiegePrefs.quality(intensity))
                .put("hp", JSONObject().put("herobrine", r.hpH).put("e303", r.hpE))
                .put("skeleton", r.slainSk).put("dragon", r.slainDr).put("twin", TwinProfile.load(ctx).toJson()))
        } else {
            MobStage.siege(JSONObject().put("op", "slain").put("skeleton", r.slainSk).put("dragon", r.slainDr))
        }
        pushHud(r)
    }

    private fun pushHud(r: Room) {
        _hud.value = if (r.phase == "battle" || r.slainSk || r.slainDr) Hud(r.conv, r.phase == "battle", r.hpH, r.hpE, r.slainSk, r.slainDr) else null
    }

    /** Permadeath gate for the Kotlin side (WorldDirector buttons, referee performances…). */
    fun canAct(conv: String?, mob: String): Boolean {
        val r = conv?.let { room(it) } ?: return true
        return when (mob) {
            "skeleton" -> !r.slainSk
            "dragon" -> !r.slainDr
            else -> true
        }
    }

    // ================================================================== voices

    private fun say(conv: String, r: Room, ch: VoiceCharacter, text: String, ai: Boolean = false) {
        if (text.isBlank()) return
        publishApply(conv, r, sig("say").put("who", ch.id).put("text", text).put("ai", ai))
    }

    /** Director AI line from the character's OWN brain (bank fallback), broadcast so everyone hears it. */
    private fun brainSay(conv: String, r: Room, ch: VoiceCharacter, situation: String, recent: List<String>, bank: List<String>) {
        bg.launch {
            val line = runCatching { MobBrainRouter.line(ch, situation, recent) { Lines.pick(bank) } }
                .onFailure { Log.d(TAG, "brain ${ch.id}: ${it.message}") }
                .getOrNull()?.text ?: Lines.pick(bank)
            say(conv, r, ch, line, ai = true)
        }
    }

    // ================================================================== plumbing

    private var sidCounter = 0
    private fun sig(op: String): JSONObject =
        JSONObject().put("t", "siege").put("op", op).put("sid", "${System.currentTimeMillis().toString(36)}-${Random.nextInt(1 shl 20).toString(36)}-${sidCounter++}")

    private fun publish(conv: String, o: JSONObject) { runCatching { publisher?.invoke(conv, o.toString()) } }

    /** Apply locally right away (zero latency), then broadcast (receivers dedupe by sid). */
    private fun publishApply(conv: String, r: Room, o: JSONObject) {
        r.seenSid.add(o.optString("sid"))
        apply(r, o)
        publish(conv, o)
    }

    private fun room(conv: String): Room = rooms.getOrPut(conv) {
        Room(conv).also { r ->
            val ctx = app ?: return@also
            runCatching { SiegePrefs.prefs(ctx).getString("st_$conv", null)?.let { r.read(JSONObject(it)) } }
        }
    }

    private fun save(r: Room) {
        val ctx = app ?: return
        runCatching { SiegePrefs.prefs(ctx).edit().putString("st_${r.conv}", r.toJson().toString()).apply() }
    }
}
