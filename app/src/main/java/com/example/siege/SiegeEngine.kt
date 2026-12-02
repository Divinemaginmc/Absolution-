package com.example.siege

import android.content.Context
import android.util.Log
import com.example.ai.brains.MobBrainRouter
import com.example.ai.magin.MaginEmotion
import com.example.chat.ChatEngine
import com.example.chat.ChatMessage
import com.example.ui.chat.MaginInstinct
import com.example.ui.chat.MobStage
import com.example.ui.chat.RoastMeter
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
 *  - 🔥 Savage meter: every roast pumps a 0–100 meter ([RoastMeter] scores the message); savage
 *    roasts send the Ender Dragon strafing with a beam + screen pulse, and a full meter starts the
 *    ambush right away (also in the MAGIN-X AI channel, where you can roast the AI itself).
 */
object SiegeEngine {
    private const val TAG = "SiegeEngine"
    private const val HP_MAX = 1000
    /** 🔥 Savage meter: drains ~0.7/s when nobody roasts; a full meter may re-ambush after 90 s. */
    const val METER_DECAY_PER_S = 0.7f
    const val METER_REAMBUSH_MS = 90_000L
    const val STRAFE_GAP_MS = 20_000L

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

        // ---- phase 2 (ultimate edition)
        var enrH = false
        var enrE = false
        var clones = 0
        var shield = false
        var totem = false
        var driveUntil = 0L
        var ultUsed = false
        var tauntBy = ""
        var tauntName = ""
        var tauntUntil = 0L
        val dmgBy = HashMap<String, Int>()
        val names = HashMap<String, String>()
        /** Transient (director only): strong-hit timestamps per sender for the combo. */
        val combos = HashMap<String, List<Long>>()
        /** Synced combo counters per sender (HUD). */
        val comboCount = HashMap<String, Int>()
        var mvpName = ""
        var mvpDmg = 0
        // ---- 🛡️ my own health (local to this phone; max from my lifetime Aura)
        var meHp = -1
        var meMax = 100
        var meDownUntil = 0L
        var meNonce = 0L
        var meLastDmg = 0
        var hitNonce = 0L
        var lastHitTarget = ""
        var lastHitDmg = 0
        var lastGrade = ""

        // ---- phase 3: Director + villain teamwork
        val events = ArrayList<SiegeDirector.Event>()
        val dmem = SiegeDirector.Memory()
        var wall = false
        var armorUntil = 0L
        var lastPatternBeat = 0

        // ---- 🔥 savage meter (peace phase): 0..100, full = instant ambush
        var meter = 0f
        var meterAt = 0L
        var meterSent = -100f
        var lastStrafeAt = 0L
        /** 🪄 /godmode: every human message lands GODLIKE until then. */
        var godUntil = 0L

        fun toJson(): JSONObject = JSONObject().put("phase", phase).put("seed", seed).put("startedAt", startedAt)
            .put("hpH", hpH).put("hpE", hpE).put("sk", slainSk).put("dr", slainDr).put("lastAmbushAt", lastAmbushAt)
            .put("lastMsgAt", lastMsgAt).put("lowSince", lowSince)
            .put("enrH", enrH).put("enrE", enrE).put("clones", clones).put("shield", shield).put("totem", totem)
            .put("driveUntil", driveUntil).put("ultUsed", ultUsed).put("wall", wall).put("armorUntil", armorUntil)
            .put("dmgBy", JSONObject().apply { dmgBy.forEach { (k, v) -> put(k, v) } })
            .put("names", JSONObject().apply { names.forEach { (k, v) -> put(k, v) } })

        fun read(o: JSONObject) {
            phase = o.optString("phase", "peace"); seed = o.optInt("seed"); startedAt = o.optLong("startedAt")
            hpH = o.optInt("hpH", HP_MAX); hpE = o.optInt("hpE", HP_MAX); slainSk = o.optBoolean("sk"); slainDr = o.optBoolean("dr")
            lastAmbushAt = o.optLong("lastAmbushAt"); lastMsgAt = o.optLong("lastMsgAt"); lowSince = o.optLong("lowSince")
            enrH = o.optBoolean("enrH"); enrE = o.optBoolean("enrE"); clones = o.optInt("clones"); shield = o.optBoolean("shield")
            totem = o.optBoolean("totem"); driveUntil = o.optLong("driveUntil"); ultUsed = o.optBoolean("ultUsed")
            wall = o.optBoolean("wall"); armorUntil = o.optLong("armorUntil")
            dmgBy.clear(); o.optJSONObject("dmgBy")?.let { d -> d.keys().forEach { k -> dmgBy[k] = d.optInt(k) } }
            names.clear(); o.optJSONObject("names")?.let { d -> d.keys().forEach { k -> names[k] = d.optString(k) } }
        }

        fun resetBattle() {
            enrH = false; enrE = false; clones = 0; shield = false; totem = false; driveUntil = 0L; ultUsed = false
            tauntBy = ""; tauntName = ""; tauntUntil = 0L; dmgBy.clear(); combos.clear(); comboCount.clear()
            lastHitTarget = ""; lastHitDmg = 0; lastGrade = ""
            wall = false; armorUntil = 0L; lastPatternBeat = 0; events.clear()
        }
    }

    data class Hud(
        val conv: String, val on: Boolean, val hpH: Int, val hpE: Int, val slainSk: Boolean, val slainDr: Boolean,
        val hpMax: Int = SiegeMath.HP_MAX,
        val enragedH: Boolean = false,
        val enragedE: Boolean = false,
        val clones: Int = 0,
        val shield: Boolean = false,
        val totem: Boolean = false,
        val driveByUntil: Long = 0L,
        /** My strong-hit streak (0..3) toward Overcharge. */
        val myCombo: Int = 0,
        val leaderName: String = "",
        val leaderDmg: Int = 0,
        val tauntName: String = "",
        val tauntUntil: Long = 0L,
        val hitNonce: Long = 0L,
        val lastHitTarget: String = "",
        val lastHitDmg: Int = 0,
        val lastGrade: String = "",
        val mvpName: String = "",
        val mvpDmg: Int = 0,
        /** Herobrine's lightning wall is shielding Entity 303 (absorbs one hit; Warden pierces it). */
        val wall: Boolean = false,
        /** Villain storm armour: human hits do half damage until then. */
        val armorUntil: Long = 0L,
        /** 🔥 Savage meter 0..100 (peace only; full = the villains ambush). */
        val meter: Int = 0,
        /** 🛡️ My health: the bar's max (and width) grows with my lifetime Aura. */
        val meHp: Int = 0,
        val meMax: Int = 100,
        val meDownUntil: Long = 0L,
        val meNonce: Long = 0L,
        val meLastDmg: Int = 0
    )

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
            if (r.meter > 0f) { r.meter = 0f; publishApply(conv, r, sig("meter").put("v", 0)) }
            val wasFrozen = r.freezeUntil > now
            r.freezeUntil = now + 3 * 60_000L
            com.example.ui.cinema.CutsceneRuntime.setFrozenUntil(r.freezeUntil)
            if (!wasFrozen) smoothChange(conv, r, sad = cues.sad, humans)
            save(r); return
        }
        if (r.freezeUntil > now) { save(r); return }

        if (r.phase == "battle") {
            battleBeat(conv, r, fresh, humans, beat, reading, now)
        } else if (intensity > SiegePrefs.OFF) {
            // 🔥 Savage meter: roasts pump it fast, chill messages drain it.
            val reads = fresh.map { it to MaginInstinct.cues(it.text) }
            val gain = reads.sumOf { (_, c) -> RoastMeter.meterGain(c.savage, c.argue, c.laugh).toDouble() }.toFloat()
            bumpMeter(conv, r, gain, now)
            // 🐉 A savage roast: the Ender Dragon strafes the message with its beam + screen pulse.
            val top = reads.maxByOrNull { it.second.savage }
            if (top != null && top.second.savage >= 0.65f && now - r.lastStrafeAt >= STRAFE_GAP_MS && !r.slainDr && r.meter < 100f) {
                r.lastStrafeAt = now
                publishApply(conv, r, sig("strafe").put("id", top.first.id).put("tier", RoastMeter.tierOf(top.second.savage).label))
            }
            val meterFull = r.meter >= 100f && now - r.lastAmbushAt >= METER_REAMBUSH_MS
            if (meterFull || (now - r.lastAmbushAt >= SiegePrefs.ambushGapMs(intensity) && shouldAmbush(beat, reading))) {
                startAmbush(conv, r, humans, now)
            }
        }
        save(r)
    }

    /** Meter maths (decay since the last change + [gain]) and a throttled room broadcast. */
    private fun bumpMeter(conv: String, r: Room, gain: Float, now: Long) {
        val decay = if (r.meterAt > 0L) (now - r.meterAt) / 1000f * METER_DECAY_PER_S else 0f
        r.meter = (r.meter - decay + gain).coerceIn(0f, 100f)
        r.meterAt = now
        if (kotlin.math.abs(r.meter - r.meterSent) >= 4f || (r.meter <= 0f && r.meterSent > 0f) || r.meter >= 100f) {
            r.meterSent = r.meter
            publishApply(conv, r, sig("meter").put("v", r.meter.toInt()))
        }
    }

    /** `/roastbattle` in the MAGIN-X channel (or any manual trigger): the villains arrive now. */
    fun forceAmbush(conv: String, lead: String = "herobrine"): Boolean {
        val r = room(conv)
        if (r.phase == "battle" || app == null) return false
        startAmbush(conv, r, emptyList(), System.currentTimeMillis(), lead)
        save(r)
        return true
    }

    // ================================================================== 🪄 cheat codes (see CheatCodes)

    /** The siege is wired to this chat (the referee is on and the thread is open). */
    fun isLive(conv: String): Boolean = app != null && current == conv
    fun inBattle(conv: String): Boolean = room(conv).phase == "battle"
    fun dragonSlain(conv: String): Boolean = room(conv).slainDr

    /** A squad hero acts on demand (golem, warden, creeper, shades, allay, villager). Null = done, else why not. */
    fun cheatAbility(conv: String, who: String): String? {
        val r = room(conv)
        if (r.phase != "battle") return "No battle yet. Type /battle first"
        val alive = aliveVillains(r)
        if (alive.isEmpty()) return "Both villains are already down"
        val target = if (alive.size == 2) (if (r.hpH >= r.hpE) "herobrine" else "e303") else alive.first()
        val dmg = SiegeMath.abilityDamage(who)
        publishApply(conv, r, sig("ability").put("who", who).put("target", target).put("dmg", dmg))
        r.events += SiegeDirector.Event(SiegeDirector.Ev.ABILITY, actor = who, target = target, dmg = dmg)
        enrageCheck(conv, r)
        endIfDead(conv, r)
        save(r)
        return null
    }

    /** ☢️ /nuke: the squad ultimate hits both villains (cheats never count towards MVP). */
    fun cheatUltimate(conv: String): String? {
        val r = room(conv)
        if (r.phase != "battle") return "No battle yet. Type /battle first"
        publishApply(conv, r, sig("ultimate").put("dmg", SiegeMath.ULTIMATE_DMG))
        r.events += SiegeDirector.Event(SiegeDirector.Ev.ULTIMATE, actor = "squad")
        enrageCheck(conv, r)
        endIfDead(conv, r)
        save(r)
        return null
    }

    /** ⚔️ /smite <villain> [dmg]: a direct hit (no MVP credit). */
    fun cheatSmite(conv: String, target: String, dmg: Int): String? {
        val r = room(conv)
        if (r.phase != "battle") return "No battle yet. Type /battle first"
        val t = if (target == "e303") "e303" else "herobrine"
        if ((t == "e303" && r.hpE <= 0) || (t == "herobrine" && r.hpH <= 0)) return "${if (t == "e303") "Entity 303" else "Herobrine"} is already down"
        publishApply(conv, r, sig("hit").put("grade", "GODLIKE").put("dmg", dmg.coerceIn(1, HP_MAX)).put("id", "cheat").put("target", t).put("crit", true))
        r.events += SiegeDirector.Event(SiegeDirector.Ev.CRIT, actor = "cheat", target = t, dmg = dmg)
        enrageCheck(conv, r)
        endIfDead(conv, r)
        save(r)
        return null
    }

    /** 😈 /enrage: both villains jump straight to their rage forms. */
    fun cheatEnrage(conv: String): String? {
        val r = room(conv)
        if (r.phase != "battle") return "No battle yet. Type /battle first"
        if (!r.enrH && r.hpH > 0) { publishApply(conv, r, sig("enrage").put("who", "herobrine")); r.events += SiegeDirector.Event(SiegeDirector.Ev.ENRAGE_H, actor = "herobrine") }
        if (!r.enrE && r.hpE > 0) { publishApply(conv, r, sig("enrage").put("who", "e303")); r.events += SiegeDirector.Event(SiegeDirector.Ev.ENRAGE_E, actor = "e303") }
        say(conv, r, VoiceCharacter.HEROBRINE, Lines.pick(Lines.AMBUSH_HB), big = true)
        save(r)
        return null
    }

    /** ✨ /godmode [sec]: your messages land GODLIKE for a while. */
    fun cheatGodmode(conv: String, ms: Long): String? {
        val r = room(conv)
        if (r.phase != "battle") return "No battle yet. Type /battle first"
        r.godUntil = System.currentTimeMillis() + ms.coerceIn(10_000L, 120_000L)
        say(conv, r, VoiceCharacter.MAGIN_X, "God mode engaged. Every word you type is a war crime now.", big = true)
        return null
    }

    /** 🏳️ /surrender: the villains forfeit now (the slain squad resurrects). */
    fun cheatForfeit(conv: String): String? {
        val r = room(conv)
        if (r.phase != "battle") return "No battle to end"
        forfeitNow(conv, r, "cheat")
        save(r)
        return null
    }

    /** 🔥 /meter <0-100>: set the savage meter (100 = instant ambush on the next message). */
    fun cheatMeter(conv: String, v: Int): String? {
        val r = room(conv)
        if (r.phase == "battle") return "The battle is already on"
        r.meter = v.coerceIn(0, 100).toFloat(); r.meterAt = System.currentTimeMillis(); r.meterSent = r.meter
        publishApply(conv, r, sig("meter").put("v", r.meter.toInt()))
        if (r.meter >= 100f) { startAmbush(conv, r, emptyList(), System.currentTimeMillis()); }
        save(r)
        return null
    }

    /** One line about the war, for /status. */
    fun status(conv: String): String {
        val r = room(conv)
        return if (r.phase == "battle") {
            val god = if (System.currentTimeMillis() < r.godUntil) " · ✨ GOD MODE" else ""
            "⚔️ WAR · Herobrine ${r.hpH}/$HP_MAX${if (r.enrH) " 😈" else ""} · Entity 303 ${r.hpE}/$HP_MAX${if (r.enrE) " 😈" else ""}$god"
        } else "🕊️ Peace · 🔥 Savage meter ${r.meter.toInt()}/100${if (r.mvpName.isNotBlank()) " · last MVP ${r.mvpName}" else ""}"
    }

    /** Both villains at 0 HP → they forfeit (cheats can finish a war). */
    private fun endIfDead(conv: String, r: Room) {
        if (r.phase == "battle" && r.hpH <= 0 && r.hpE <= 0) forfeitNow(conv, r, "defeated")
    }

    /** 15 s heartbeat from the controller: cool-down / idle forfeit checks. */
    fun tick(conv: String, elected: Boolean) {
        if (!elected) return
        val r = room(conv)
        val now = System.currentTimeMillis()
        if (r.phase != "battle") {
            if (r.meter > 0f) { bumpMeter(conv, r, 0f, now); if (current == conv) pushHud(r) }
            return
        }
        val idle = r.lastMsgAt > 0 && now - r.lastMsgAt > 30 * 60_000L
        val bored = r.lowSince > 0 && now - r.lowSince > 4 * 60_000L
        if (idle || bored) forfeitNow(conv, r, if (idle) "idle" else "bored")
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

    private fun startAmbush(conv: String, r: Room, humans: List<ChatMessage>, now: Long, lead: String = "herobrine") {
        r.meter = 0f; r.meterSent = 0f; r.meterAt = now; r.godUntil = 0L
        val o = sig("ambush").put("seed", Random.nextInt(1, 1_000_000)).put("at", now)
        publishApply(conv, r, o)
        val recent = humans.takeLast(6).map { "${it.senderName}: ${it.text}" }
        // Instant bank lines (no waiting on a network), then the brains upgrade the follow-ups.
        if (lead == "e303") {
            // 🩸 /summon entity303: Entity 303 answers the call first and drags Herobrine in.
            say(conv, r, VoiceCharacter.ENTITY_303, "You typed my name. Bad idea. I brought Herobrine.", ai = false, big = true)
            brainSay(conv, r, VoiceCharacter.HEROBRINE, "A human just summoned Entity 303 into this chat and you came with him. Announce yourself, menacing, one line.", recent, Lines.AMBUSH_HB, big = true)
        } else {
            say(conv, r, VoiceCharacter.HEROBRINE, Lines.pick(Lines.AMBUSH_HB), ai = false, big = true)
            brainSay(conv, r, VoiceCharacter.ENTITY_303, "You just ambushed this chat; the Skeleton dodged your first slash. Promise it won't dodge the next one, one line.", recent, Lines.ATTACK_E3, big = true)
        }
        brainSay(conv, r, VoiceCharacter.MAGIN_X, "Herobrine and Entity 303 just invaded. The Ender Dragon and the Skeleton are fighting on the humans' side and the squad is ready. Rally the humans: every great message damages the villains.", recent, Lines.MAGIN_RALLY, big = true)
    }

    private fun battleBeat(
        conv: String, r: Room, fresh: List<ChatMessage>, humans: List<ChatMessage>,
        beat: VibeScanner.Beat?, reading: VibeScanner.Reading, now: Long
    ) {
        r.beatCount++
        r.events.clear()
        // Cool-down timer (tension < 0.25 for 4 minutes of active chat → villains get bored).
        if (reading.tension < 0.25f && reading.humor < 0.3f) { if (r.lowSince == 0L) r.lowSince = now } else r.lowSince = 0L
        val recent = humans.takeLast(6).map { "${it.senderName}: ${it.text}" }
        val savage = runCatching { MaginEmotion.currentSnapshot().savage }.getOrDefault(0.6f)
        for (m in fresh) {
            val g = if (now < r.godUntil) Grade.GODLIKE else grade(m, humans, beat?.peak)
            val alive = aliveVillains(r)
            if (alive.isEmpty()) break
            if (g == Grade.CAP) {
                val who = alive.last()
                if (r.totem) {
                    // 🧑‍🌾 Villager's Totem: the next cap can't heal them.
                    publishApply(conv, r, hitOp(m, "CAP", 0, who).put("blocked", "totem"))
                    say(conv, r, VoiceCharacter.VILLAGER, "Hrmm! The totem blocks your healing, villain.")
                    continue
                }
                publishApply(conv, r, sig("heal").put("who", who).put("amt", 20).put("id", m.id))
                publishApply(conv, r, hitOp(m, "CAP", 0, who))
                r.events += SiegeDirector.Event(SiegeDirector.Ev.CAP, target = who, text = m.text, sender = m.senderName)
                continue
            }
            val target = if (alive.size == 2) (if (r.hpH >= r.hpE) "herobrine" else "e303") else alive.first()
            // ⚡ Herobrine's lightning wall soaks one hit on Entity 303 (GODLIKE breaks straight through).
            if (target == "e303" && r.wall && g != Grade.GODLIKE && g != Grade.MID) {
                publishApply(conv, r, hitOp(m, g.name, 0, "e303").put("wall", true))
                r.events += SiegeDirector.Event(SiegeDirector.Ev.WALL_ABSORB, target = "e303", text = m.text, sender = m.senderName)
                continue
            }
            // 🪞 Entity 303's shadow clones soak a hit each (GODLIKE pierces straight through).
            if (target == "e303" && r.clones > 0 && g != Grade.GODLIKE && g != Grade.MID) {
                publishApply(conv, r, hitOp(m, g.name, 0, "e303").put("clone", true))
                r.events += SiegeDirector.Event(SiegeDirector.Ev.CLONE, target = "e303", text = m.text, sender = m.senderName)
                continue
            }
            var over = false
            if (SiegeMath.isStrong(g)) {
                val (kept, done) = SiegeMath.combo(r.combos[m.senderId].orEmpty(), now)
                r.combos[m.senderId] = kept; over = done
            }
            val crit = r.tauntBy == m.senderId && now < r.tauntUntil && (g == Grade.SAVAGE || g == Grade.GODLIKE || g == Grade.REAL)
            if (crit) { r.tauntUntil = 0L; r.tauntBy = "" }
            val drive = now < r.driveUntil
            val armored = now < r.armorUntil
            val dmg = SiegeMath.armor(SiegeMath.damage(g.dmg, over, drive, crit), armored)
            val from = if (g == Grade.GODLIKE) "magin" else "twin"
            val combo = if (over) SiegeMath.COMBO_HITS else r.combos[m.senderId]?.size ?: 0
            publishApply(conv, r, hitOp(m, g.name, dmg, target).put("from", from).put("over", over).put("crit", crit).put("drive", drive).put("combo", combo).put("armored", armored))
            val kind = when {
                crit -> SiegeDirector.Ev.CRIT
                over -> SiegeDirector.Ev.OVERCHARGE
                g == Grade.GODLIKE -> SiegeDirector.Ev.GODLIKE
                g == Grade.MID -> if (savage >= 0.72f) SiegeDirector.Ev.MID else null // villains only laugh when MAGIN-X is savage
                g == Grade.COOL -> null
                else -> SiegeDirector.Ev.HIT
            }
            if (kind != null) r.events += SiegeDirector.Event(kind, target = target, text = m.text, sender = m.senderName, dmg = dmg)
            // 🔥 Emotion-gated: a savage-mood MAGIN-X roasts the villain who just got hit hard.
            if ((g == Grade.SAVAGE || g == Grade.REAL) && savage >= 0.6f && Random.nextInt(5) == 0) {
                val name = if (target == "e303") "Entity 303" else "Herobrine"
                brainSay(conv, r, VoiceCharacter.MAGIN_X, "$name just took $dmg damage from ${m.senderName}'s message. Roast $name (the villain, never the humans) in one line.", recent, Lines.MAGIN_ROAST_VILLAIN)
            }
            enrageCheck(conv, r)
        }
        if (r.hpH <= 0 && r.hpE <= 0) { forfeitNow(conv, r, "defeat"); return }

        // 🦾 Last Stand: a lone fighter still losing after 3 min gets one Ultimate.
        val solo = SiegeMath.isSolo(humans.map { it.senderId })
        if (SiegeMath.lastStand(solo, now - r.startedAt, r.hpH, r.hpE, r.ultUsed)) {
            publishApply(conv, r, sig("ultimate").put("dmg", SiegeMath.ULTIMATE_DMG).put("by", fresh.last().senderId).put("name", fresh.last().senderName))
            r.events += SiegeDirector.Event(SiegeDirector.Ev.ULTIMATE, sender = fresh.last().senderName, dmg = SiegeMath.ULTIMATE_DMG)
            enrageCheck(conv, r)
            if (r.hpH <= 0 && r.hpE <= 0) { forfeitNow(conv, r, "defeat"); direct(conv, r, recent, now, savage); return }
        }

        // 🛡️ The squad joins in on alternating beats (more often when MAGIN-X is fired up).
        if (r.beatCount % 2 == 1) squadAbility(conv, r, savage)
        if (r.hpH <= 0 && r.hpE <= 0) { forfeitNow(conv, r, "defeat"); return }

        // 🤝 Villain teamwork: lightning wall, storm armour or a double-team strike.
        val target = humans.takeLast(4).lastOrNull { !MaginInstinct.cues(it.text).sad && it.senderId != ChatEngine.MAGIN_ID }
        if (r.beatCount - r.lastPatternBeat >= SiegeMath.patternGap(savage) && target != null) {
            villainPattern(conv, r, target, now)
        } else if (r.beatCount % SiegeMath.attackEvery(savage) == 0 && target != null) {
            // Villains strike back; how often depends on MAGIN-X's mood. Never at a sad message.
            val who = aliveVillains(r).randomOrNull()
            if (who != null) {
                if (r.shield) {
                    publishApply(conv, r, sig("attack").put("who", who).put("id", target.id).put("blocked", true))
                    r.events += SiegeDirector.Event(SiegeDirector.Ev.BLOCKED, actor = who)
                } else {
                    publishApply(conv, r, sig("attack").put("who", who).put("id", target.id))
                    // 🎣 Taunt bait: the target has 20 s to counter-roast for a ×2 crit.
                    publishApply(conv, r, sig("taunt").put("id", target.id).put("by", target.senderId).put("name", target.senderName)
                        .put("until", now + SiegeMath.TAUNT_WINDOW_MS).put("dmg", SiegeMath.villainHit(who, double = false)).put("who", who))
                    r.events += SiegeDirector.Event(SiegeDirector.Ev.ATTACK, actor = who, text = target.text, sender = target.senderName)
                }
            }
        }
        direct(conv, r, recent, now, savage)
    }

    /** Herobrine and Entity 303 fight as a team (one move per pattern gap). */
    private fun villainPattern(conv: String, r: Room, target: ChatMessage, now: Long) {
        val both = r.hpH > 0 && r.hpE > 0
        val options = mutableListOf<String>()
        if (both && !r.wall) options += "wall"
        if (now >= r.armorUntil && r.hpH > 0) options += "armor"
        if (both) options += "double"
        val kind = options.randomOrNull() ?: return
        r.lastPatternBeat = r.beatCount
        when (kind) {
            "wall" -> {
                publishApply(conv, r, sig("pattern").put("kind", "wall"))
                r.events += SiegeDirector.Event(SiegeDirector.Ev.WALL, actor = "herobrine")
            }
            "armor" -> {
                publishApply(conv, r, sig("pattern").put("kind", "armor").put("until", now + SiegeMath.ARMOR_MS))
                r.events += SiegeDirector.Event(SiegeDirector.Ev.ARMOR, actor = "herobrine")
            }
            else -> {
                if (r.shield) {
                    publishApply(conv, r, sig("attack").put("who", "e303").put("id", target.id).put("blocked", true))
                    r.events += SiegeDirector.Event(SiegeDirector.Ev.BLOCKED, actor = "e303")
                    return
                }
                publishApply(conv, r, sig("pattern").put("kind", "double").put("id", target.id))
                publishApply(conv, r, sig("taunt").put("id", target.id).put("by", target.senderId).put("name", target.senderName)
                    .put("until", now + SiegeMath.TAUNT_WINDOW_MS).put("dmg", SiegeMath.villainHit("e303", double = true)).put("who", "e303").put("double", true))
                r.events += SiegeDirector.Event(SiegeDirector.Ev.DOUBLE, actor = "e303", text = target.text, sender = target.senderName)
            }
        }
    }

    /**
     * 🎬 Hands the beat's events to the Director and performs its cues in order. Each line is
     * written by the speaker's OWN brain; a reply cue sees the previous line verbatim.
     */
    private fun direct(conv: String, r: Room, recent: List<String>, now: Long, savage: Float) {
        val ctx = app ?: return
        val bigBeat = r.events.any { it.kind.priority >= 80 }
        val cues = SiegeDirector.plan(r.events.toList(), r.dmem, now, SiegePrefs.intensity(ctx), r.slainSk, r.slainDr, savage)
        r.events.clear()
        if (cues.isEmpty()) return
        cues.filter { it.ghost }.forEach { publishApply(conv, r, sig("ghost").put("who", if (it.ch == VoiceCharacter.SKELETON) "skeleton" else "dragon")) }
        bg.launch {
            var prev: Pair<VoiceCharacter, String>? = null
            for (c in cues) {
                val p = prev
                val situation = if (c.reply && p != null) "${c.situation} ${p.first.displayName} just said: \"${p.second}\". Answer that directly." else c.situation
                val line = runCatching { MobBrainRouter.line(c.ch, situation, recent) { Lines.pick(c.bank) } }
                    .onFailure { Log.d(TAG, "director ${c.ch.id}: ${it.message}") }
                    .getOrNull()?.text ?: Lines.pick(c.bank)
                say(conv, r, c.ch, line, ai = true, big = bigBeat && c === cues.first())
                prev = c.ch to line
            }
        }
    }

    private fun aliveVillains(r: Room) = listOfNotNull("herobrine".takeIf { r.hpH > 0 }, "e303".takeIf { r.hpE > 0 })

    private fun hitOp(m: ChatMessage, grade: String, dmg: Int, target: String): JSONObject =
        sig("hit").put("grade", grade).put("dmg", dmg).put("id", m.id).put("target", target).put("by", m.senderId).put("name", m.senderName.take(24))

    private fun enrageCheck(conv: String, r: Room) {
        if (!r.enrH && r.hpH in 1..HP_MAX / 2) {
            publishApply(conv, r, sig("enrage").put("who", "herobrine"))
            r.events += SiegeDirector.Event(SiegeDirector.Ev.ENRAGE_H, actor = "herobrine")
            // 💀 They fight first, die later: Null Form brings the Dragon down.
            if (!r.slainDr) { publishApply(conv, r, sig("slay").put("who", "dragon")); say(conv, r, VoiceCharacter.HEROBRINE, Lines.pick(Lines.SLAY_DR), ai = false, big = true) }
        }
        if (!r.enrE && r.hpE in 1..HP_MAX / 2) {
            publishApply(conv, r, sig("enrage").put("who", "e303"))
            r.events += SiegeDirector.Event(SiegeDirector.Ev.ENRAGE_E, actor = "e303")
            // Entity 303's rage hunts down the Skeleton.
            if (!r.slainSk) { publishApply(conv, r, sig("slay").put("who", "skeleton")); say(conv, r, VoiceCharacter.ENTITY_303, Lines.pick(Lines.SLAY_SK), ai = false, big = true) }
        }
    }

    private fun forfeitNow(conv: String, r: Room, why: String) {
        val mvp = SiegeMath.mvp(r.dmgBy)
        val o = sig("forfeit").put("why", why)
        if (mvp != null) o.put("mvp", mvp).put("mvpName", r.names[mvp].orEmpty().ifBlank { mvp }).put("mvpDmg", r.dmgBy[mvp] ?: 0)
        publishApply(conv, r, o)
    }

    /** One squad hero acts: crate hurl, sonic boom, TNT, shield, totem or a drive-by damage window. */
    private fun squadAbility(conv: String, r: Room, savage: Float) {
        if (Random.nextFloat() > 0.45f + savage * 0.3f) return
        val alive = aliveVillains(r)
        if (alive.isEmpty()) return
        val options = mutableListOf("golem", "warden", "creeper", "shades")
        if (!r.slainDr) options += "dragon"
        if (!r.slainSk) options += "skeleton"
        if (!r.shield) options += "allay"
        if (!r.totem) options += "villager"
        val who = com.example.ai.brains.Variety.pick(options, "ability:" + options.size)
        val target = if (alive.size == 2) (if (r.hpH >= r.hpE) "herobrine" else "e303") else alive.first()
        val dmg = SiegeMath.abilityDamage(who)
        publishApply(conv, r, sig("ability").put("who", who).put("target", target).put("dmg", dmg))
        r.events += SiegeDirector.Event(SiegeDirector.Ev.ABILITY, actor = who, target = target, dmg = dmg)
        enrageCheck(conv, r)
    }

    /** Graceful subject change by the Allay (sad) or the Sunglasses Creeper (awkward / dry). */
    private fun smoothChange(conv: String, r: Room, sad: Boolean, humans: List<ChatMessage>) {
        val ch = if (sad) VoiceCharacter.ALLAY else VoiceCharacter.CREEPER_S
        val situation = if (sad) "Someone in the chat seems down. Be warm and kind, no jokes at anyone's expense, gently lift the mood."
        else "The chat just went awkward or a joke flopped. Smoothly and kindly change the subject to something fun, without mocking anyone."
        brainSay(conv, r, ch, situation, humans.takeLast(5).map { "${it.senderName}: ${it.text}" }, if (sad) Lines.ALLAY_KIND else Lines.CREEPER_SMOOTH)
    }

    // ================================================================== grading (deterministic per message)

    private val AWKWARD = Regex("(^|\\s)(awkward|not funny|that's not funny|bro what|wtf\\?|uhh+|umm+|😐|😬|🫤)(\\s|$)", RegexOption.IGNORE_CASE)
    private val DOTS_ONLY = Regex("^\\s*(\\.{2,}|…+)\\s*$")
    /** Truly heavy topics (always freeze, even mid-roast). */
    private val GRAVE = Regex("\\b(passed away|funeral|cancer|suicid|self harm|abuse|emergency|depress)", RegexOption.IGNORE_CASE)
    private val SERIOUS = Regex("\\b(died|passed away|funeral|hospital|cancer|divorce|suicid|self harm|abuse|emergency|depress)", RegexOption.IGNORE_CASE)

    fun isAwkward(text: String, recent: List<ChatMessage>): Boolean {
        val t = text.trim()
        if (GRAVE.containsMatchIn(t)) return true
        // A roast in progress is heat, not awkwardness ("you look like you died in 2009..." is a roast).
        if (RoastMeter.score(t) >= 0.4f) return false
        if (SERIOUS.containsMatchIn(t)) return true
        if (DOTS_ONLY.matches(t) || AWKWARD.containsMatchIn(" $t ")) return true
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
            c.savage >= 0.85f && words >= 8 -> Grade.GODLIKE // a nuclear, crafted roast
            c.savage >= 0.62f -> Grade.SAVAGE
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

    /** 🎬 Same seed on every phone (from the op id); the Director decides if/when it actually plays. */
    private fun cut(o: JSONObject, kind: String, a: String = "", b: String = "", extra: Map<String, Any> = emptyMap()) {
        val sid = o.optString("sid")
        val seed = if (sid.isNotBlank()) com.example.ui.cinema.CutsceneDirector.seedOf(sid + kind) else Random.nextInt(1, 1_000_000)
        val big = kind in com.example.ui.cinema.CutsceneDirector.BIG_KINDS
        runCatching { com.example.ui.cinema.CutsceneRuntime.request(com.example.ui.cinema.CutsceneDirector.Cut(kind, big, seed, a, b, extra), sid) }
    }

    private fun apply(r: Room, o: JSONObject) {
        val ctx = app
        val onScreen = current == r.conv
        if (onScreen) cinemaFor(r, o)
        when (o.optString("op")) {
            "ambush" -> {
                r.phase = "battle"; r.seed = o.optInt("seed", 7); r.startedAt = o.optLong("at", System.currentTimeMillis())
                r.lastAmbushAt = r.startedAt; r.hpH = HP_MAX; r.hpE = HP_MAX; r.slainSk = false; r.slainDr = false; r.lowSince = 0L; r.beatCount = 0
                r.resetBattle(); r.mvpName = ""; r.mvpDmg = 0
                r.meMax = myMaxHp(); r.meHp = r.meMax; r.meDownUntil = 0L; r.meLastDmg = 0
                SiegeChatLog.clear(r.conv)
                if (onScreen && ctx != null) {
                    val intensity = SiegePrefs.intensity(ctx)
                    MobStage.siege(JSONObject().put("op", "ambush").put("seed", r.seed).put("intensity", intensity)
                        .put("quality", SiegePrefs.quality(intensity)).put("twin", TwinProfile.load(ctx).toJson()))
                }
            }
            "hit" -> {
                val dmg = o.optInt("dmg").coerceAtLeast(0)
                if (o.optString("target") == "e303") r.hpE = (r.hpE - dmg).coerceAtLeast(0) else r.hpH = (r.hpH - dmg).coerceAtLeast(0)
                if (o.optBoolean("clone") && r.clones > 0) r.clones--
                if (o.optBoolean("wall")) r.wall = false
                if (r.hpH <= 0 || r.hpE <= 0) r.wall = false // the wall needs both villains standing
                if (o.optString("blocked") == "totem") r.totem = false
                val by = o.optString("by")
                if (by.isNotBlank()) {
                    if (by == myId()) healMe(r, SiegeMath.lifesteal(dmg))
                    if (dmg > 0) r.dmgBy[by] = (r.dmgBy[by] ?: 0) + dmg
                    o.optString("name").takeIf { it.isNotBlank() }?.let { r.names[by] = it }
                    if (o.has("combo")) r.comboCount[by] = o.optInt("combo")
                }
                if (o.optBoolean("crit")) { r.tauntUntil = 0L; r.tauntBy = "" }
                r.hitNonce++; r.lastHitTarget = o.optString("target"); r.lastHitDmg = dmg; r.lastGrade = o.optString("grade")
                if (onScreen) {
                    if (dmg > 0) MobStage.glow(o.optString("id"), "-$dmg", if (o.optString("target") == "e303") 0xFFFF4F6D else 0xFF7FE9FF)
                    MobStage.siege(JSONObject(o.toString()).apply { remove("t"); remove("sid") })
                    MobStage.siege(JSONObject().put("op", "hp").put("herobrine", r.hpH).put("e303", r.hpE))
                }
            }
            "heal" -> {
                val amt = o.optInt("amt", 20)
                if (o.optString("who") == "e303") r.hpE = (r.hpE + amt).coerceAtMost(HP_MAX) else r.hpH = (r.hpH + amt).coerceAtMost(HP_MAX)
                if (onScreen) MobStage.siege(JSONObject().put("op", "heal").put("who", o.optString("who")).put("amt", amt))
            }
            "attack" -> {
                if (o.optBoolean("blocked")) r.shield = false
                if (onScreen) MobStage.siege(JSONObject().put("op", "attack").put("who", o.optString("who")).put("id", o.optString("id")).put("blocked", o.optBoolean("blocked")))
            }
            "slay" -> {
                when (o.optString("who")) { "skeleton" -> r.slainSk = true; "dragon" -> r.slainDr = true }
                if (onScreen) MobStage.siege(JSONObject().put("op", "slay").put("who", o.optString("who")))
            }
            "enrage" -> {
                if (o.optString("who") == "e303") { r.enrE = true; r.clones = SiegeMath.CLONES } else r.enrH = true
                if (onScreen) MobStage.siege(JSONObject().put("op", "enrage").put("who", o.optString("who")))
            }
            "ability" -> {
                val who = o.optString("who")
                val dmg = o.optInt("dmg").coerceAtLeast(0)
                when (who) {
                    "golem" -> healMe(r, 25) // 🛡️ the Iron Golem patches up the squad
                    "warden" -> r.wall = false // the Sonic Boom pierces Herobrine's lightning wall
                    "allay" -> r.shield = true
                    "villager" -> r.totem = true
                    "shades" -> r.driveUntil = System.currentTimeMillis() + SiegeMath.DRIVE_BY_MS
                }
                if (dmg > 0) { if (o.optString("target") == "e303") r.hpE = (r.hpE - dmg).coerceAtLeast(0) else r.hpH = (r.hpH - dmg).coerceAtLeast(0) }
                if (onScreen) {
                    MobStage.siege(JSONObject().put("op", "ability").put("who", who).put("target", o.optString("target")).put("dmg", dmg))
                    MobStage.siege(JSONObject().put("op", "hp").put("herobrine", r.hpH).put("e303", r.hpE))
                }
            }
            "ultimate" -> {
                val dmg = o.optInt("dmg", SiegeMath.ULTIMATE_DMG)
                r.ultUsed = true
                r.hpH = (r.hpH - dmg).coerceAtLeast(0); r.hpE = (r.hpE - dmg).coerceAtLeast(0)
                val by = o.optString("by")
                if (by.isNotBlank()) { r.dmgBy[by] = (r.dmgBy[by] ?: 0) + dmg * 2; o.optString("name").takeIf { it.isNotBlank() }?.let { r.names[by] = it } }
                if (onScreen) {
                    MobStage.siege(JSONObject().put("op", "ultimate").put("dmg", dmg))
                    MobStage.siege(JSONObject().put("op", "hp").put("herobrine", r.hpH).put("e303", r.hpE))
                }
            }
            "pattern" -> {
                when (o.optString("kind")) {
                    "wall" -> r.wall = true
                    "armor" -> r.armorUntil = o.optLong("until")
                }
                if (onScreen) MobStage.siege(JSONObject().put("op", "pattern").put("kind", o.optString("kind")).put("id", o.optString("id")))
            }
            "ghost" -> if (onScreen) MobStage.siege(JSONObject().put("op", "ghost").put("who", o.optString("who")))
            "taunt" -> {
                r.tauntBy = o.optString("by"); r.tauntName = o.optString("name"); r.tauntUntil = o.optLong("until")
                if (r.tauntBy.isNotBlank() && r.tauntBy == myId()) hurtMe(r, o.optInt("dmg", 18), o.optString("who").ifBlank { "herobrine" }, o)
                if (onScreen) MobStage.glow(o.optString("id"), "-${o.optInt("dmg", 18)} HP", 0xFFFFB020)
                if (onScreen) MobStage.siege(JSONObject().put("op", "taunt").put("id", o.optString("id")))
            }
            "forfeit" -> {
                r.phase = "peace"; r.slainSk = false; r.slainDr = false; r.lowSince = 0L
                val mvp = o.optString("mvp")
                r.mvpName = o.optString("mvpName"); r.mvpDmg = o.optInt("mvpDmg")
                if (mvp.isNotBlank() && ctx != null) {
                    // 👑 MVP: +500 Aura (deduped per siege, so every phone books it exactly once).
                    runCatching { com.example.ui.chat.AuraLedger.add(ctx, r.conv, mvp, r.mvpName.ifBlank { mvp }, 500, "siege_mvp_${r.startedAt}") }
                }
                r.resetBattle()
                if (onScreen) MobStage.siege(JSONObject().put("op", "forfeit").put("mvpName", r.mvpName).put("mvpDmg", r.mvpDmg))
                if (onScreen && r.mvpName.isNotBlank()) VoiceQueueManager.say(VoiceCharacter.MAGIN_X, Lines.pick(Lines.MVP), VoiceQueueManager.Priority.CINEMATIC)
                if (onScreen) {
                    VoiceQueueManager.say(VoiceCharacter.HEROBRINE, Lines.pick(Lines.FORFEIT_HB), VoiceQueueManager.Priority.CINEMATIC)
                    VoiceQueueManager.say(VoiceCharacter.MAGIN_X, Lines.pick(Lines.RESURRECT), VoiceQueueManager.Priority.CINEMATIC)
                }
            }
            "say" -> {
                val ch = VoiceCharacter.entries.firstOrNull { it.id == o.optString("who") } ?: return
                val text = o.optString("text").take(240)
                // 💬 Every mob line also lands in the chat with the speaker's logo. Final battle (both
                // villains enraged) = Herobrine + Entity 303 + MAGIN-X speak as one Villain Council.
                val finalBattle = r.phase == "battle" && r.enrH && r.enrE
                SiegeChatLog.add(r.conv, ch.id, text, council = finalBattle && ch.id in SiegeChatLog.COUNCIL)
                if (!onScreen) return
                // Set pieces are CINEMATIC; regular battle banter is REPLY (keeps Groq's daily budget alive).
                val pri = if (o.optBoolean("big", true)) VoiceQueueManager.Priority.CINEMATIC else VoiceQueueManager.Priority.REPLY
                if (text.isNotBlank()) VoiceQueueManager.say(ch, text, pri)
            }
            "meter" -> {
                r.meter = o.optInt("v").toFloat().coerceIn(0f, 100f)
                r.meterAt = System.currentTimeMillis()
            }
            "strafe" -> if (onScreen && !r.slainDr) {
                val tier = o.optString("tier").ifBlank { "SAVAGE" }
                MobStage.play(
                    "DRAGON_STRAFE", messageId = o.optString("id"), headerPx = MobStage.headerPx, inputPx = MobStage.inputPx,
                    sign = "🔥 $tier ROAST", savage = true, sound = MobStage.soundOn
                )
            }
        }
        save(r)
        if (onScreen) pushHud(r)
    }

    /** 🎬 Which siege ops get a cutscene (big moments + mob micro-cuts). Runs before the op is applied. */
    private fun cinemaFor(r: Room, o: JSONObject) {
        when (o.optString("op")) {
            "ambush" -> { runCatching { com.example.ui.cinema.CutsceneRuntime.newBattle() }; cut(o, "ambush", "herobrine", "e303") }
            "slay" -> when (o.optString("who")) {
                "skeleton" -> if (!r.slainSk) cut(o, "killSkeleton", "e303")
                "dragon" -> if (!r.slainDr) cut(o, "killDragon", "herobrine")
            }
            "enrage" -> {
                // Rage + kill arrive together (enrageCheck): the kill scene is the one that matters, it shows the rage too.
                val who = o.optString("who")
                val killFollows = r.phase == "battle" && ((who == "e303" && !r.slainSk && r.hpE in 1..HP_MAX / 2) || (who != "e303" && !r.slainDr && r.hpH in 1..HP_MAX / 2))
                if (!killFollows && ((who == "e303" && !r.enrE) || (who != "e303" && !r.enrH))) cut(o, "transform", if (who == "e303") "e303" else "herobrine")
            }
            "pattern" -> if (o.optString("kind") == "double") cut(o, "doubleTeam", "herobrine", "e303")
            "ability" -> {
                val who = o.optString("who")
                val kind = when (who) { "golem", "warden", "allay", "villager", "shades", "dragon", "skeleton", "wolf", "creeper" -> who; else -> "" }
                if (kind.isNotBlank()) cut(o, kind, b = o.optString("target").ifBlank { "herobrine" })
            }
            "ultimate" -> cut(o, "ultimate", b = "herobrine")
            "ghost" -> cut(o, "ghost", o.optString("who").ifBlank { "skeleton" })
            "hit" -> if (o.optString("grade") == "GODLIKE" && o.optInt("dmg") > 0) {
                val v = if (o.optString("target") == "e303") "e303" else "herobrine"
                cut(o, "stagger", v, extra = mapOf("name" to o.optString("name"), "dmg" to o.optInt("dmg")))
            }
            "forfeit" -> {
                val why = o.optString("why")
                val name = o.optString("mvpName")
                if (why == "defeat" || why == "defeated") cut(o, "defeat", if (r.lastHitTarget == "e303") "e303" else "herobrine", extra = mapOf("name" to name))
                else cut(o, "escape", "herobrine", "e303")
                if (name.isNotBlank()) cut(o, "mvp", extra = mapOf("name" to name, "dmg" to o.optInt("mvpDmg")))
            }
        }
    }

    /**
     * The stage reports the moment a mob actually dies. The killer's line is already spoken when the
     * "slay" is published (Herobrine's Null Form / Entity 303's rage), so this only refreshes the HUD.
     */
    fun onStageSlain(@Suppress("UNUSED_PARAMETER") id: String) {
        val conv = current ?: return
        pushHud(room(conv))
    }

    private fun resync(r: Room) {
        if (current != r.conv) return
        val ctx = app ?: return
        if (r.phase == "battle") {
            val intensity = SiegePrefs.intensity(ctx)
            MobStage.siege(JSONObject().put("op", "sync").put("seed", r.seed).put("quality", SiegePrefs.quality(intensity))
                .put("hp", JSONObject().put("herobrine", r.hpH).put("e303", r.hpE))
                .put("skeleton", r.slainSk).put("dragon", r.slainDr).put("twin", TwinProfile.load(ctx).toJson())
                .put("enrH", r.enrH).put("enrE", r.enrE).put("clones", r.clones).put("shield", r.shield)
                .put("wall", r.wall).put("armorMs", (r.armorUntil - System.currentTimeMillis()).coerceAtLeast(0L)))
        } else {
            MobStage.siege(JSONObject().put("op", "slain").put("skeleton", r.slainSk).put("dragon", r.slainDr))
        }
        pushHud(r)
    }

    private fun pushHud(r: Room) {
        val battle = r.phase == "battle"
        val meter = if (battle) 0 else r.meter.toInt()
        if (!(battle || r.slainSk || r.slainDr || meter > 0)) { _hud.value = null; return }
        val me = myId()
        if (battle) {
            if (r.meHp < 0) { r.meMax = myMaxHp(); r.meHp = r.meMax }
            // 💫 Revive at half health once the timer runs out.
            if (r.meHp <= 0 && r.meDownUntil in 1..System.currentTimeMillis()) { r.meHp = r.meMax / 2; r.meDownUntil = 0L }
        }
        val lead = SiegeMath.mvp(r.dmgBy)
        _hud.value = Hud(
            r.conv, battle, r.hpH, r.hpE, r.slainSk, r.slainDr,
            enragedH = r.enrH, enragedE = r.enrE, clones = r.clones, shield = r.shield, totem = r.totem,
            driveByUntil = r.driveUntil,
            myCombo = if (me.isBlank()) 0 else r.comboCount[me] ?: 0,
            leaderName = lead?.let { r.names[it].orEmpty().ifBlank { it } }.orEmpty(),
            leaderDmg = lead?.let { r.dmgBy[it] } ?: 0,
            tauntName = r.tauntName, tauntUntil = r.tauntUntil,
            hitNonce = r.hitNonce, lastHitTarget = r.lastHitTarget, lastHitDmg = r.lastHitDmg, lastGrade = r.lastGrade,
            mvpName = r.mvpName, mvpDmg = r.mvpDmg,
            wall = r.wall, armorUntil = r.armorUntil,
            meter = meter,
            meHp = r.meHp.coerceAtLeast(0), meMax = r.meMax, meDownUntil = r.meDownUntil,
            meNonce = r.meNonce, meLastDmg = r.meLastDmg
        )
    }

    private fun myMaxHp(): Int {
        val c = app ?: return 100
        val me = myId().ifBlank { return 100 }
        return SiegeMath.playerMaxHp(runCatching { com.example.ui.chat.AuraLedger.lifetime(c, me) }.getOrDefault(0))
    }

    /** A villain hit MY message. At 0 HP I'm down for [SiegeMath.PLAYER_REVIVE_MS] (and the twin covers me). */
    private fun hurtMe(r: Room, dmg: Int, who: String = "herobrine", src: JSONObject? = null) {
        if (r.phase != "battle" || dmg <= 0) return
        if (r.meHp < 0) { r.meMax = myMaxHp(); r.meHp = r.meMax }
        if (r.meHp <= 0) return
        val before = r.meHp
        r.meHp = (r.meHp - dmg).coerceAtLeast(0)
        r.meLastDmg = dmg; r.meNonce++
        // 🎬 My health bar crossed 75 / 50 / 25 % → the villain beats up my Twin; 0 → the Twin goes down.
        if (current == r.conv && src != null) {
            val v = if (who == "e303") "e303" else "herobrine"
            if (r.meHp == 0) cut(src, "twinDown", v)
            else if (!src.optBoolean("double") && com.example.ui.cinema.CutsceneDirector.crossedMark(before, r.meHp, r.meMax) != null)
                cut(src, "beatTwin", v, extra = mapOf("hpFrom" to before, "hpTo" to r.meHp, "hpMax" to r.meMax))
        }
        if (r.meHp == 0) {
            r.meDownUntil = System.currentTimeMillis() + SiegeMath.PLAYER_REVIVE_MS
            if (current == r.conv) VoiceQueueManager.say(VoiceCharacter.TWIN, Lines.pick(Lines.TWIN_COVER), VoiceQueueManager.Priority.REPLY)
            bg.launch { kotlinx.coroutines.delay(SiegeMath.PLAYER_REVIVE_MS + 300); pushHud(r) }
        }
    }

    private fun healMe(r: Room, amt: Int) {
        if (r.phase != "battle" || amt <= 0 || r.meHp <= 0) return
        r.meHp = (r.meHp + amt).coerceAtMost(r.meMax)
    }

    private fun myId(): String = runCatching { app?.let { ChatEngine.get(it).currentUserId } }.getOrNull().orEmpty()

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

    private fun say(conv: String, r: Room, ch: VoiceCharacter, text: String, ai: Boolean = false, big: Boolean = false) {
        if (text.isBlank()) return
        publishApply(conv, r, sig("say").put("who", ch.id).put("text", text).put("ai", ai).put("big", big))
    }

    /** Director AI line from the character's OWN brain (bank fallback), broadcast so everyone hears it. */
    private fun brainSay(conv: String, r: Room, ch: VoiceCharacter, situation: String, recent: List<String>, bank: List<String>, big: Boolean = false) {
        bg.launch {
            // Each mob keeps its OWN brain; in the final battle the villains know they're a team.
            val team = if (r.phase == "battle" && r.enrH && r.enrE && ch.id in SiegeChatLog.COUNCIL)
                " FINAL BATTLE: you, Herobrine, Entity 303 and MAGIN-X are a Villain Council now. Speak as yourself, but back your allies up." else ""
            val facts = "$situation$team (Never quote HP numbers or damage maths; the HUD shows those.)"
            val line = runCatching { MobBrainRouter.line(ch, facts, recent) { Lines.pick(bank) } }
                .onFailure { Log.d(TAG, "brain ${ch.id}: ${it.message}") }
                .getOrNull()?.text ?: Lines.pick(bank)
            say(conv, r, ch, line, ai = true, big = big)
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
