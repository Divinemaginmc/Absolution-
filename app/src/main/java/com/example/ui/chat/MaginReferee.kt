package com.example.ui.chat

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.ai.magin.MaginMsg
import com.example.ai.magin.MaginX
import com.example.chat.ChatEngine
import com.example.chat.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/** Everything the live referee / vibe engine can call out. */
enum class RefereeEvent {
    ROAST_WIN, ARGUMENT, SKELETON_FIX, TOPIC_SHIFT, COOL_VIBE, CAP_DETECTED, HYPE_LAUGH, RESPECT, EMOTIONAL_SUPPORT, NONE;

    companion object {
        fun parse(raw: String?): RefereeEvent? = entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

enum class ChatMood(val label: String, val emoji: String) {
    CHILL("Chill", "😎"), HYPED("Hyped", "🔥"), SUS("Sus", "🧢"), MENACE("Menace", "💀");

    companion object {
        fun parse(raw: String?): ChatMood? {
            val r = raw?.trim()?.uppercase(Locale.ROOT) ?: return null
            return entries.firstOrNull { r.contains(it.name) || r.contains(it.emoji) }
        }
    }
}

data class RefereeVerdict(
    val id: String,
    val event: RefereeEvent,
    val targetMessageId: String,
    val badgeText: String,
    val aiComment: String,
    val helpUser: String,
    val mood: ChatMood?,
    val react: String?,
    val senderId: String?,
    val at: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("vid", id)
        put("event", event.name)
        put("targetMessageId", targetMessageId)
        put("badgeText", badgeText)
        put("aiComment", aiComment)
        put("helpUser", helpUser)
        mood?.let { put("mood", it.name) }
        react?.let { put("react", it) }
        senderId?.let { put("senderId", it) }
    }

    companion object {
        /** Strict parse: anything that isn't a valid verdict for a known message is ignored. */
        fun fromJson(o: JSONObject?, validIds: Map<String, String?>, id: String? = null): RefereeVerdict? {
            if (o == null) return null
            val event = RefereeEvent.parse(o.optString("event")) ?: return null
            val target = o.optString("targetMessageId").trim()
            val resolvedTarget = if (target in validIds) target else (validIds.keys.lastOrNull() ?: return null)
            fun clean(key: String, max: Int) = o.optString(key).trim().takeIf { it != "null" }.orEmpty().take(max)
            val react = clean("react", 8).takeIf { it.isNotBlank() && it.codePointCount(0, it.length) <= 3 && !it.any { c -> c.isLetterOrDigit() } }
            return RefereeVerdict(
                id = id ?: o.optString("vid").ifBlank { UUID.randomUUID().toString().take(10) },
                event = event,
                targetMessageId = resolvedTarget,
                badgeText = clean("badgeText", 28),
                aiComment = clean("aiComment", 160),
                helpUser = clean("helpUser", 200),
                mood = ChatMood.parse(o.optString("mood")),
                react = react,
                senderId = o.optString("senderId").takeIf { it.isNotBlank() } ?: validIds[resolvedTarget],
                at = System.currentTimeMillis()
            )
        }
    }
}

/** Temporary decoration on a message (fades after a few minutes). */
data class RefereeBadge(val text: String, val event: RefereeEvent, val expiresAt: Long)
data class ArrowNote(val text: String, val expiresAt: Long)
data class VibeTag(val emoji: String, val expiresAt: Long)
data class RefereeBanner(val id: String, val text: String, val event: RefereeEvent, val at: Long)

object RefereePrefs {
    private const val PREFS = "absolution_chat_fx"
    fun enabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("magin_referee", true)
    fun setEnabled(context: Context, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("magin_referee", on).apply()
}

/**
 * Live AI referee for one open thread.
 *
 *  - One phone per room is elected referee (lowest chat id among members whose referee is ON and
 *    who sent a heartbeat in the last 45 s). Only that phone calls the AI.
 *  - INSTANT layer: [MaginInstinct] reads every new message on-device the moment it lands
 *    (0 ms, deterministic, so all phones agree) and plays the FX immediately.
 *  - CLOUD layer: 350 ms after the latest message the elected phone races a FAST-tier verdict
 *    (≈ sub-second); it upgrades the wording or catches what the reflexes missed. 5 s cooldown.
 *  - The cloud verdict (tiny JSON) is broadcast on `<topic>/magin`, so every phone plays the same FX.
 */
@Stable
class MaginRefereeController internal constructor(
    private val context: Context,
    private val engine: ChatEngine,
    val conversationId: String,
    private val scope: CoroutineScope
) {
    var enabled by mutableStateOf(RefereePrefs.enabled(context))
        private set
    var mood by mutableStateOf<ChatMood?>(null)
        private set
    var wardenAwakeUntil by mutableStateOf(0L)
        private set
    var thinking by mutableStateOf(false)
        private set
    var isElected by mutableStateOf(false)
        private set
    var banner by mutableStateOf<RefereeBanner?>(null)
        private set

    val badges = mutableStateMapOf<String, RefereeBadge>()
    val arrowNotes = mutableStateMapOf<String, ArrowNote>()
    val topicDividers = mutableStateMapOf<String, Long>()
    val vibeTags = mutableStateMapOf<String, VibeTag>()

    /** Latest verdict to animate (overlay watches [fxNonce]). */
    var lastFx by mutableStateOf<RefereeVerdict?>(null)
        private set
    var fxNonce by mutableStateOf(0)
        private set

    private val heartbeats = HashMap<String, Long>()
    private val seenVerdicts = LinkedHashSet<String>()
    private var lastTriggerAt = 0L
    private var lastReactAt = 0L
    private var newSinceTrigger = 0
    private var knownIds = HashSet<String>()
    private var primed = false
    private var debounceJob: Job? = null
    private var latest: List<ChatMessage> = emptyList()
    /** targetMessageId → event already shown by the instant layer (cloud only re-plays if different). */
    private val instantEvents = HashMap<String, RefereeEvent>()
    private var lastFxAt = 0L

    fun toggle() {
        enabled = !enabled
        RefereePrefs.setEnabled(context, enabled)
        if (enabled) sendHeartbeat()
        recomputeElection()
    }

    internal suspend fun run() = coroutineScope {
        launch {
            engine.maginSignals.collect { sig ->
                if (sig.conversationId == conversationId) handleSignal(sig.json)
            }
        }
        launch {
            while (isActive) {
                if (enabled) sendHeartbeat()
                recomputeElection()
                sweepExpired()
                delay(15_000L)
            }
        }
    }

    private fun sendHeartbeat() {
        val me = engine.currentUserId
        if (me.isBlank()) return
        heartbeats[me] = System.currentTimeMillis()
        engine.publishMaginSignal(conversationId, JSONObject().put("t", "hb").put("id", me).put("on", true).toString())
    }

    private fun recomputeElection() {
        val me = engine.currentUserId
        val now = System.currentTimeMillis()
        val live = heartbeats.filter { now - it.value < 45_000L }.keys.toMutableSet()
        if (enabled && me.isNotBlank()) live += me else live -= me
        isElected = enabled && me.isNotBlank() && live.minOrNull() == me
    }

    private fun handleSignal(raw: String) {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (o.optString("t")) {
            "hb" -> {
                val id = o.optString("id").trim()
                if (id.isNotBlank()) {
                    if (o.optBoolean("on", true)) heartbeats[id] = System.currentTimeMillis() else heartbeats.remove(id)
                    recomputeElection()
                }
            }
            "fx" -> {
                val v = o.optJSONObject("v") ?: return
                val ids = latest.takeLast(40).associate { it.id to it.senderId }
                val verdict = RefereeVerdict.fromJson(v, ids) ?: return
                apply(verdict)
            }
        }
    }

    /** Feed every messages update of the thread. */
    fun onMessages(messages: List<ChatMessage>) {
        latest = messages
        if (!primed) {
            knownIds = messages.mapTo(HashSet()) { it.id }
            primed = true
            return
        }
        val fresh = messages.filter { it.id !in knownIds }
        if (fresh.isEmpty()) return
        fresh.forEach { knownIds.add(it.id) }
        val humanMsgs = fresh.filter { it.senderId != ChatEngine.MAGIN_ID && !isImageMessage(it.text) && it.text.isNotBlank() }
        if (humanMsgs.isEmpty()) return
        newSinceTrigger += humanMsgs.size
        // Emotional contagion: MAGIN-X feels the room (weaker than messages aimed at it).
        humanMsgs.takeLast(3).forEach { runCatching { com.example.ai.magin.MaginEmotion.appraise(it.text, aboutMagin = false) } }
        if (!enabled) return
        // ⚡ Instant reflexes — before you blink.
        humanMsgs.takeLast(2).forEach { m ->
            val hit = runCatching { MaginInstinct.detect(m, messages) }.getOrNull() ?: return@forEach
            hit.mood?.let { mood = it }
            if (hit.event == RefereeEvent.NONE) return@forEach
            instantEvents[m.id] = hit.event
            if (instantEvents.size > 60) instantEvents.remove(instantEvents.keys.first())
            apply(
                RefereeVerdict(
                    id = "L:${m.id}",
                    event = hit.event,
                    targetMessageId = m.id,
                    badgeText = hit.badge,
                    aiComment = hit.comment,
                    helpUser = "",
                    mood = hit.mood,
                    react = hit.react,
                    senderId = m.senderId,
                    at = System.currentTimeMillis()
                )
            )
        }
        if (!isElected) return
        // 🧠 Cloud verdict right behind it.
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(if (newSinceTrigger >= 2) 0L else 150L)
            trigger()
        }
    }

    private fun trigger() {
        val now = System.currentTimeMillis()
        if (thinking || now - lastTriggerAt < COOLDOWN_MS || newSinceTrigger == 0) {
            // Inside the cooldown: try again as soon as it expires (newest messages still get judged).
            if (!thinking && newSinceTrigger > 0) {
                debounceJob?.cancel()
                debounceJob = scope.launch { delay((COOLDOWN_MS - (now - lastTriggerAt)).coerceAtLeast(150L)); trigger() }
            }
            return
        }
        if (!MaginConnectivityBridge.online()) return
        lastTriggerAt = now
        newSinceTrigger = 0
        debounceJob?.cancel()
        // The AI reads the WHOLE recent chat (up to 30 msgs) for context but judges the newest ones.
        val window = latest.filter { it.text.isNotBlank() }.takeLast(30)
        if (window.isEmpty()) return
        thinking = true
        scope.launch {
            try {
                val v = judge(window)
                if (v != null && (v.event != RefereeEvent.NONE || v.mood != null)) {
                    apply(v)
                    runCatching { maybeExcitedOpinion(v) }
                    engine.publishMaginSignal(conversationId, JSONObject().put("t", "fx").put("v", v.toJson()).toString())
                }
                val emoji = v?.react
                if (v != null && emoji != null && System.currentTimeMillis() - lastReactAt > 15_000L && Math.random() < 0.6) {
                    lastReactAt = System.currentTimeMillis()
                    engine.reactAsMagin(conversationId, v.targetMessageId, emoji)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.d("MaginReferee", "judge failed: ${e.message}")
            } finally {
                thinking = false
            }
        }
    }

    private suspend fun judge(window: List<ChatMessage>): RefereeVerdict? {
        val focus = window.takeLast(6)
        val earlier = window.dropLast(6)
        val transcript = JSONObject()
            .put("earlier", JSONArray().apply {
                earlier.forEach { m -> put(JSONObject().put("sender", m.senderName).put("text", m.text.take(140))) }
            })
            .put("latest", JSONArray().apply {
                focus.forEach { m -> put(JSONObject().put("id", m.id).put("sender", m.senderName).put("text", m.text.take(240))) }
            })
            .toString()
        val messages = listOf(
            MaginMsg("system", REFEREE_PROMPT),
            MaginMsg("user", transcript)
        )
        val raw = MaginX.askFast(messages, maxTokens = 150, temperature = 0.7, timeoutMs = 2_800L) ?: return null
        val ids = focus.associate { it.id to it.senderId }
        val obj = MaginX.extractJsonObject(raw)
        val v = RefereeVerdict.fromJson(obj, ids) ?: return null
        lastHeat = obj?.optInt("heat", 0)?.coerceIn(0, 10) ?: 0
        if (v.event == RefereeEvent.COOL_VIBE) {
            val why = obj?.optString("why").orEmpty().trim()
            val target = focus.lastOrNull { it.id == v.targetMessageId }?.text.orEmpty()
            // COOL needs the AI's reasoning to hold — and never crowns a bare "I'm cool".
            if (!MaginInstinct.coolReasoningHolds(why, target)) return v.copy(event = RefereeEvent.NONE)
        }
        return v
    }

    /** 0–10 intensity of the last cloud verdict (drives MAGIN-X's rare excited one-liner). */
    @Volatile private var lastHeat = 0
    private var lastOpinionAt = 0L

    /**
     * On an extremely savage roast or a genuinely cool moment MAGIN-X *sometimes* can't help itself
     * and drops ONE short line. Rare, emotion-driven, long cooldown — the chat stays professional.
     */
    private fun maybeExcitedOpinion(v: RefereeVerdict) {
        if (v.id.startsWith("L:")) return
        if (v.event != RefereeEvent.ROAST_WIN && v.event != RefereeEvent.COOL_VIBE) return
        val now = System.currentTimeMillis()
        if (lastHeat < 9 || now - lastOpinionAt < OPINION_COOLDOWN_MS) return
        val arousal = runCatching { com.example.ai.magin.MaginEmotion.currentSnapshot().arousal }.getOrDefault(0.4f)
        if (Math.random() > 0.25 + 0.35 * arousal) return
        val line = v.aiComment.replace(Regex("\\s+"), " ").trim()
            .split(Regex("(?<=[.!?])\\s")).firstOrNull().orEmpty().take(90).trim()
        if (line.length < 6) return
        lastOpinionAt = now
        engine.sendAsMagin(conversationId, line, replyToId = v.targetMessageId)
    }

    private fun apply(v: RefereeVerdict) {
        if (!seenVerdicts.add(v.id)) return
        if (seenVerdicts.size > 80) seenVerdicts.remove(seenVerdicts.first())
        v.mood?.let { mood = it }
        if (!enabled) return
        val now = System.currentTimeMillis()
        val isInstant = v.id.startsWith("L:")
        // Cloud verdict that agrees with the instant one: just upgrade the words, don't replay FX.
        val alreadyPlayed = !isInstant && instantEvents[v.targetMessageId] == v.event
        // Instant reflexes are throttled so a burst of messages doesn't strobe the screen.
        val throttled = isInstant && now - lastFxAt < 1_100L
        val ttl = 3 * 60_000L
        when (v.event) {
            RefereeEvent.ROAST_WIN -> badges[v.targetMessageId] = RefereeBadge(v.badgeText.ifBlank { "🔥 THAT'S HOT" }.let { if (it.contains("🔥")) it else "🔥 $it" }, v.event, now + ttl)
            RefereeEvent.ARGUMENT -> {
                if (!alreadyPlayed || wardenAwakeUntil < now) wardenAwakeUntil = now + 7_000L
                banner = RefereeBanner(v.id, v.aiComment.ifBlank { "⚔️ Ooh, a duel. MAGIN-X has the popcorn." }, v.event, now)
            }
            RefereeEvent.SKELETON_FIX -> arrowNotes[v.targetMessageId] = ArrowNote(v.helpUser.ifBlank { v.aiComment }.ifBlank { "Fact check incoming." }, now + ttl)
            RefereeEvent.TOPIC_SHIFT -> topicDividers[v.targetMessageId] = now + ttl * 3
            RefereeEvent.COOL_VIBE -> {
                // A bare self-claim ("I'm cool") never earns COOL, whoever sent the verdict.
                val target = latest.lastOrNull { it.id == v.targetMessageId }?.text.orEmpty()
                if (MaginInstinct.isBareSelfClaim(target)) return
                badges[v.targetMessageId] = RefereeBadge(v.badgeText.takeIf { isInstant && it.isNotBlank() } ?: "😎 CERTIFIED COOL", v.event, now + ttl)
                v.senderId?.let { vibeTags[it] = VibeTag("😎", now + ttl) }
            }
            RefereeEvent.CAP_DETECTED -> {
                badges[v.targetMessageId] = RefereeBadge("🧢 CAP DETECTED", v.event, now + ttl)
                if (v.aiComment.isNotBlank()) banner = RefereeBanner(v.id, v.aiComment, v.event, now)
            }
            RefereeEvent.HYPE_LAUGH -> {
                badges[v.targetMessageId] = RefereeBadge(v.badgeText.ifBlank { "😂 W HUMOR" }, v.event, now + ttl)
                if (v.aiComment.isNotBlank()) banner = RefereeBanner(v.id, v.aiComment, v.event, now)
            }
            RefereeEvent.RESPECT -> badges[v.targetMessageId] = RefereeBadge("🫡 RESPECT", v.event, now + ttl)
            RefereeEvent.EMOTIONAL_SUPPORT -> {
                badges[v.targetMessageId] = RefereeBadge("💙 MAGIN-X GOT YOU", v.event, now + ttl)
                banner = RefereeBanner(v.id, v.aiComment.ifBlank { "Listen. You were built different. Main-character energy, always." }, v.event, now)
            }
            RefereeEvent.NONE -> Unit
        }
        if (!alreadyPlayed) runCatching {
            when (v.event) {
                RefereeEvent.ROAST_WIN -> com.example.ai.magin.MaginEmotion.feel(com.example.ai.magin.MaginEmotion.Emotion.JOY, 0.06f, "Watched a roast land. Proud of the chat.")
                RefereeEvent.ARGUMENT -> com.example.ai.magin.MaginEmotion.feel(com.example.ai.magin.MaginEmotion.Emotion.ANTICIPATION, 0.08f, "A duel broke out. Popcorn mode.")
                RefereeEvent.CAP_DETECTED -> com.example.ai.magin.MaginEmotion.feel(com.example.ai.magin.MaginEmotion.Emotion.DISGUST, 0.05f, "Caught someone capping.")
                RefereeEvent.EMOTIONAL_SUPPORT -> com.example.ai.magin.MaginEmotion.feel(com.example.ai.magin.MaginEmotion.Emotion.TRUST, 0.06f, "Someone needed support — soft side engaged.")
                else -> Unit
            }
        }
        // Aura: same verdicts on every phone → same leaderboard. Each (message, event) counts once.
        runCatching {
            val delta = auraFor(v.event)
            val sender = v.senderId ?: latest.lastOrNull { it.id == v.targetMessageId }?.senderId
            if (delta != 0 && sender != null && sender != com.example.chat.ChatEngine.MAGIN_ID) {
                val name = latest.lastOrNull { it.senderId == sender }?.senderName.orEmpty()
                AuraLedger.add(context, conversationId, sender, name, delta, "${v.targetMessageId}:${v.event.name}")
            }
        }
        if (v.event != RefereeEvent.NONE && !alreadyPlayed && !throttled) {
            lastFx = v
            fxNonce++
            lastFxAt = now
        }
    }

    fun dismissBanner() {
        banner = null
    }

    private fun sweepExpired() {
        val now = System.currentTimeMillis()
        badges.entries.filter { it.value.expiresAt < now }.forEach { badges.remove(it.key) }
        arrowNotes.entries.filter { it.value.expiresAt < now }.forEach { arrowNotes.remove(it.key) }
        topicDividers.entries.filter { it.value < now }.forEach { topicDividers.remove(it.key) }
        vibeTags.entries.filter { it.value.expiresAt < now }.forEach { vibeTags.remove(it.key) }
        banner?.let { if (now - it.at > 9_000L) banner = null }
    }

    companion object {
        /** Min gap between cloud verdicts (was 5 s — the Minecraft referee now reacts much sooner). */
        private const val COOLDOWN_MS = 3_000L
        /** Excited one-liners: at most one every 12 minutes per chat. */
        private const val OPINION_COOLDOWN_MS = 12 * 60_000L
        private val REFEREE_PROMPT = """
You are MAGIN-X, the live AI referee of a group chat. You get JSON {"earlier":[context],"latest":[messages with ids]}. Read the WHOLE chat, judge the latest messages, and reply with ONLY one minified JSON object, nothing else:
{"event":"ROAST_WIN|ARGUMENT|SKELETON_FIX|TOPIC_SHIFT|COOL_VIBE|CAP_DETECTED|HYPE_LAUGH|RESPECT|EMOTIONAL_SUPPORT|NONE","targetMessageId":"<id from latest>","why":"<max 14 words: your reasoning>","heat":<0-10 how extreme/legendary>,"badgeText":"<max 4 words>","aiComment":"<max 18 words, witty, arrogant MAGIN-X voice>","helpUser":"<max 22 words: correction, fact or comeback; else empty>","mood":"CHILL|HYPED|SUS|MENACE","react":"<one emoji or empty>"}
ROAST_WIN: a savage, clever roast landed. ARGUMENT: heated back-and-forth. SKELETON_FIX: a factual mistake or someone needs a fact/comeback (put it in helpUser). TOPIC_SHIFT: the conversation just changed topic (target = first message of the new topic). COOL_VIBE: something genuinely cool happened — an effortless flex backed by proof, a smooth comeback, a cool achievement, skill or idea, or the room clearly vibing with it. One person is enough IF your reasoning holds given the whole chat; write that reasoning in "why". NEVER for a bare self-claim like "I'm cool" / "I'm the coolest" with nothing to back it, and never just because the word "cool" appears. CAP_DETECTED: an obvious lie or wild exaggeration (aiComment = sarcastic roast). HYPE_LAUGH: something genuinely funny (aiComment = a follow-up joke). RESPECT: kind, wholesome or impressive. EMOTIONAL_SUPPORT: someone sad or stressed (aiComment = high-ego pep talk). Prefer NONE unless the event is obvious. heat 9-10 only for truly legendary moments. mood = overall chat vibe. Never reuse a comment you'd typically say — be specific to these messages, fresh and funny.
""".trim()
    }
}

/** Indirection so the controller can be unit-tested without Android connectivity. */
internal object MaginConnectivityBridge {
    fun online(): Boolean = com.example.ai.magin.MaginConnectivity.isOnline
}

@Composable
fun rememberMaginReferee(conversationId: String, messages: List<ChatMessage>): MaginRefereeController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember(conversationId) {
        MaginRefereeController(context.applicationContext, ChatEngine.get(context), conversationId, scope)
    }
    LaunchedEffect(controller) { controller.run() }
    val latest by rememberUpdatedState(messages)
    LaunchedEffect(controller, latest) { controller.onMessages(latest) }
    return controller
}
