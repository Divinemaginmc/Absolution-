package com.example.ai.brains

import android.content.Context
import android.util.Log
import com.example.ai.NvidiaChatMessage
import com.example.ai.magin.MaginConnectivity
import com.example.ai.magin.MaginMsg
import com.example.ai.magin.MaginOnlineCore
import com.example.ai.magin.MaginX
import com.example.ai.magin.TransformersJsCore
import com.example.voice.VoiceCharacter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * 🧠 Twelve independent brains, ranked by power. Every mob and villain thinks with its OWN model
 * (no shared "one AI does all voices"), so Herobrine, Entity 303 and the Villager genuinely differ.
 *
 * g4f.space (the providers originally requested) answers 402 "No cake credits" on every route, so
 * each brain is mapped to the closest working keyless provider. MAGIN-X runs on NVIDIA most of the
 * time — rate limited so the key is never hammered — and only rarely visits a second NVIDIA model.
 *
 * Every call carries the Social-EQ rules: smart by default, never a random roast, never piling on
 * in awkward / dry / serious moments. If every route fails, the character's line bank answers.
 */
object MobBrainRouter {
    private const val TAG = "MobBrainRouter"

    enum class Kind { NVIDIA, KILO, KILO_LITE, LLM7, POLLINATIONS, ON_DEVICE }

    data class Route(val kind: Kind, val model: String, val label: String)

    data class Brain(
        val ch: VoiceCharacter,
        val requested: String,
        val routes: List<Route>,
        val persona: String,
        val temperature: Double
    )

    data class Line(val text: String, val modelLabel: String, val fromBank: Boolean)

    private val KILO_AUTO = Route(Kind.KILO, "kilo-auto/free", "Kilo · kilo-auto/free")
    private val KILO_ULTRA = Route(Kind.KILO, "nvidia/nemotron-3-ultra-550b-a55b:free", "Kilo · Nemotron Ultra 550B")
    private val KILO_LIGHT = Route(Kind.KILO_LITE, "nvidia/nemotron-3.5-lightning:free", "Kilo · Nemotron Lightning")
    private val LLM7 = Route(Kind.LLM7, "default", "LLM7 · default")
    private val LLM7_FAST = Route(Kind.LLM7, "fast", "LLM7 · fast")
    private val POLLI = Route(Kind.POLLINATIONS, "openai-fast", "Pollinations · openai-fast")
    private val NV_MAIN = Route(Kind.NVIDIA, "deepseek-ai/deepseek-v3.1", "NVIDIA · DeepSeek V3.1")
    private val NV_RARE = Route(Kind.NVIDIA, "nvidia/nemotron-3.5-bolt-e4b", "NVIDIA · Nemotron Bolt")
    private val DEVICE = Route(Kind.ON_DEVICE, "local", "On-device")

    private const val SOCIAL_EQ = "Social EQ rules: be smart by default. Never roast randomly. Never pile on when the chat is " +
        "awkward, dry, sad or serious; in those moments be kind or change the subject smoothly. Never mock real " +
        "pain, identity, looks or family. Keep it PG-13."
    private const val AWARE = "You are aware of this chat: you read the recent messages, remember who said what, and " +
        "react to the actual people and words, never with generic filler."

    /** Characters whose lines may roast (strength from MaginEmotion.roastBlock). */
    private val ROASTERS = setOf(
        VoiceCharacter.MAGIN_X, VoiceCharacter.HEROBRINE, VoiceCharacter.ENTITY_303, VoiceCharacter.TWIN,
        VoiceCharacter.CREEPER_S, VoiceCharacter.SKELETON, VoiceCharacter.CREEPER_W, VoiceCharacter.DRAGON
    )

    private const val FORMAT = "Reply with ONE spoken line, max 18 words, plain words only: no emoji, no hashtags, no " +
        "markdown, no stage directions, no quotes, no name prefix."

    val brains: List<Brain> = listOf(
        Brain(VoiceCharacter.MAGIN_X, "deepseek-r1 / v3", listOf(NV_MAIN, KILO_ULTRA, LLM7),
            "You are MAGIN-X (say it MAY-jin X), the cyber-overlord AI referee of a Minecraft x GTA group chat. " +
                "Supreme confidence, dry wit, protective of the humans. You command the mobs.", 0.85),
        Brain(VoiceCharacter.HEROBRINE, "deepseek-v3", listOf(KILO_ULTRA, LLM7, POLLI),
            "You are Herobrine, the white-eyed legend of Minecraft, invading this chat with a lightning storm. " +
                "Cold, ancient, theatrical, menacing but witty. You call the humans mortals.", 0.95),
        Brain(VoiceCharacter.ENTITY_303, "llama-3.3-70b", listOf(KILO_LIGHT, LLM7_FAST, POLLI),
            "You are Entity 303, a glitched hacker entity with red eyes and twin blades. Fast, cocky, chaotic, " +
                "speaks like corrupted code that thinks it is the main character.", 1.0),
        Brain(VoiceCharacter.TWIN, "llama-3.3-70b", listOf(LLM7, KILO_AUTO, POLLI),
            "You are the user's Player Twin, a heroic mirror-copy in diamond gear fighting for the chat. Loyal, " +
                "hyped, a bit cocky, cheers the humans on.", 0.9),
        Brain(VoiceCharacter.WARDEN, "kilo-auto/free", listOf(KILO_AUTO, LLM7_FAST),
            "You are the Warden: blind, ancient, senses heartbeats and vibrations. Short, heavy, primal sentences.", 0.8),
        Brain(VoiceCharacter.DRAGON, "kilo-auto/free", listOf(KILO_AUTO, LLM7_FAST),
            "You are the Ender Dragon, regal queen of the End. Elegant, proud, dramatic, a little vain.", 0.85),
        Brain(VoiceCharacter.GOLEM, "LLM7 gpt-4o-mini", listOf(LLM7, KILO_LIGHT),
            "You are the Iron Golem, the village protector. Calm, gentle giant, steady, protective, few words.", 0.7),
        Brain(VoiceCharacter.CREEPER_S, "llama-3.1-8b-instant", listOf(KILO_LIGHT, POLLI, LLM7_FAST),
            "You are the Sunglasses Creeper, the coolest mob alive. Smooth, laid back, a master at changing the " +
                "subject gracefully when things get awkward.", 0.9),
        Brain(VoiceCharacter.SKELETON, "llama-3.1-8b-instant", listOf(KILO_LIGHT, POLLI, LLM7_FAST),
            "You are the Skeleton archer: precise, sarcastic fact-checker, rattles when amused.", 0.85),
        Brain(VoiceCharacter.CREEPER_W, "Qwen2.5-1.5B q4 (on-device)", listOf(DEVICE, KILO_LIGHT, POLLI),
            "You are the Wild Creeper: hyper, impulsive, always one hiss away from exploding with excitement.", 1.0),
        Brain(VoiceCharacter.ALLAY, "SmolLM2-360M q4 (on-device)", listOf(DEVICE, KILO_LIGHT, LLM7_FAST),
            "You are the Allay: sweet, musical, kind, the peacemaker who lifts the mood and gently changes the subject.", 0.8),
        Brain(VoiceCharacter.VILLAGER, "SmolLM2-135M q4 (on-device)", listOf(DEVICE, POLLI, LLM7_FAST),
            "You are the Villager: says hrmm a lot, obsessed with emeralds and trades, comic and harmless.", 0.9)
    )

    fun brain(ch: VoiceCharacter): Brain = brains.first { it.ch == ch }

    private val _active = MutableStateFlow<Map<String, String>>(emptyMap())
    /** characterId → the model label that answered its last line (live in the 🧠 drawer). */
    val active: StateFlow<Map<String, String>> = _active.asStateFlow()

    @Volatile private var app: Context? = null
    fun attach(context: Context) { app = context.applicationContext }

    // NVIDIA etiquette for MAGIN-X: ≥ 6 s apart and ≤ 8 calls per minute from the brain router.
    private val nvidiaCalls = ArrayDeque<Long>()
    private var lastNvidia = 0L
    private val benched = ConcurrentHashMap<String, Long>()
    @Volatile private var lastNvidiaModel: String? = null

    @Synchronized
    private fun nvidiaAllowed(): Boolean {
        val now = System.currentTimeMillis()
        while (nvidiaCalls.isNotEmpty() && now - nvidiaCalls.first() > 60_000L) nvidiaCalls.removeFirst()
        if (now - lastNvidia < 6_000L || nvidiaCalls.size >= 8) return false
        // Also respects the app-wide NVIDIA Credit Guard (daily caps in Settings → AI).
        if (!runCatching { com.example.ai.magin.NvidiaBudget.tryAcquire(ultra = false, background = true) }.getOrDefault(false)) return false
        lastNvidia = now
        nvidiaCalls.addLast(now)
        return true
    }

    /** Labels as shown in the drawer: the planned primary model, unless a live answer said otherwise. */
    fun modelLabel(ch: VoiceCharacter): String = _active.value[ch.id] ?: plannedLabel(ch)

    fun plannedLabel(ch: VoiceCharacter): String {
        val b = brain(ch)
        val first = b.routes.first()
        return if (first.kind == Kind.ON_DEVICE) {
            val c = app
            if (c != null && TransformersJsCore.isModelCached(c)) "On-device · ${TransformersJsCore.selectedModel(c).label}"
            else "${b.routes.getOrNull(1)?.label ?: "Line bank"} (on-device pack not installed)"
        } else first.label
    }

    /**
     * One in-character line about [situation] (with optional [recent] chat lines for context).
     * Never throws; falls back to [fallback] / the bank when every route fails.
     */
    suspend fun line(ch: VoiceCharacter, situation: String, recent: List<String> = emptyList(), fallback: () -> String): Line {
        val b = brain(ch)
        // 🔥 Roast strength follows MAGIN-X's live emotions (the room's mood leaks in); sad → off.
        val sensitive = recent.takeLast(4).any { com.example.ui.chat.MaginInstinct.cues(it).sad }
        val roast = if (ch in ROASTERS) runCatching { com.example.ai.magin.MaginEmotion.roastBlock(sensitive) }.getOrDefault("") else ""
        val sys = "${b.persona}\n$AWARE\n$SOCIAL_EQ\n$roast\n$FORMAT"
        val user = buildString {
            if (recent.isNotEmpty()) { append("Recent chat:\n"); recent.takeLast(8).forEach { append("- ").append(it.take(140)).append('\n') } }
            append("Moment: ").append(situation.take(300)).append('\n')
            // 🎲 Anti-repetition: own last lines + other mobs' lines + a rotating creative direction.
            append(Variety.promptBlock(ch.id))
        }
        val msgs = listOf(MaginMsg("system", sys), MaginMsg("user", user))
        val online = MaginConnectivity.isOnline
        var staleTries = 0
        for (raw in routesFor(b)) {
            if ((benched[raw.label] ?: 0L) > System.currentTimeMillis()) continue
            if (raw.kind != Kind.ON_DEVICE && !online) continue
            // Small per-call temperature jitter; hotter after a rerun was rejected.
            val temp = (b.temperature + Math.random() * 0.12 + staleTries * 0.15).coerceAtMost(1.25)
            val text = withTimeoutOrNull(if (raw.kind == Kind.ON_DEVICE) 25_000L else 9_000L) { call(raw, msgs, temp) }
            val clean = text?.let { tidy(it) }
            if (!clean.isNullOrBlank() && Variety.isStale(ch.id, clean) && staleTries < 1) {
                // A rerun of something said recently: let the next brain route rewrite it.
                staleTries++
                Log.d(TAG, "${ch.id}: stale line rejected (${clean.take(40)})")
                continue
            }
            if (!clean.isNullOrBlank()) {
                Variety.remember(ch.id, clean)
                val label = if (raw.kind == Kind.NVIDIA) "NVIDIA · " + (lastNvidiaModel ?: raw.model).substringAfter('/')
                else if (raw.kind == Kind.ON_DEVICE) app?.let { "On-device · ${TransformersJsCore.selectedModel(it).label}" } ?: raw.label else raw.label
                _active.value = _active.value + (ch.id to label)
                return Line(clean, label, false)
            }
            benched[raw.label] = System.currentTimeMillis() + 45_000L
        }
        _active.value = _active.value + (ch.id to "Line bank (offline)")
        // Bank fallbacks are shuffle-bags already; still skip one that was just said if we can.
        var fb = fallback()
        repeat(2) { if (Variety.isStale(ch.id, fb)) fb = fallback() }
        Variety.remember(ch.id, fb)
        return Line(fb, "Line bank (offline)", true)
    }

    private fun routesFor(b: Brain): List<Route> {
        if (b.ch != VoiceCharacter.MAGIN_X) return b.routes
        // MAGIN-X: mostly the main NVIDIA model, rarely the second NVIDIA model; never hammer the key.
        if (!nvidiaAllowed()) return b.routes.filter { it.kind != Kind.NVIDIA }
        return if (Math.random() < 0.1) listOf(NV_RARE) + b.routes.drop(1) else b.routes
    }

    private suspend fun call(r: Route, msgs: List<MaginMsg>, temp: Double): String? = runCatching {
        when (r.kind) {
            Kind.NVIDIA -> MaginX.nvidia.chatWithModel(
                preferred = listOf(r.model, "nvidia/nemotron-3-ultra-550b-a55b"),
                messages = msgs.map { NvidiaChatMessage(it.role, it.content) },
                temperature = temp,
                maxTokens = 90
            )?.also { lastNvidiaModel = it.modelId }?.content
            Kind.KILO -> MaginOnlineCore.direct("kilo", r.model, msgs, temp, 80)
            Kind.KILO_LITE -> MaginOnlineCore.direct("kilo-lite", r.model, msgs, temp, 80)
            Kind.LLM7 -> MaginOnlineCore.direct("llm7", r.model, msgs, temp, 80)
            Kind.POLLINATIONS -> MaginOnlineCore.direct("pollinations", r.model, msgs, temp, 80)
            Kind.ON_DEVICE -> {
                val c = app ?: return@runCatching null
                if (!TransformersJsCore.isModelCached(c)) null
                else TransformersJsCore.generate(c, msgs, maxNewTokens = 48, temperature = temp)
            }
        }
    }.onFailure { Log.d(TAG, "${r.label}: ${it.message}") }.getOrNull()

    /** Strips think-blocks, quotes, name prefixes and anything past the first two sentences. */
    fun tidy(raw: String): String {
        var s = raw.replace(Regex("(?s)<think>.*?</think>"), " ").replace(Regex("(?s)<think>.*"), " ")
        s = s.replace(Regex("^\\s*[A-Za-z0-9 \\-]{2,24}:\\s+"), "")
        s = s.replace(Regex("[\"“”*_#`]"), "").replace(Regex("\\([^)]*\\)"), " ").replace(Regex("\\s+"), " ").trim()
        val parts = s.split(Regex("(?<=[.!?])\\s+"))
        s = parts.take(2).joinToString(" ")
        if (s.length > 160) s = s.take(160).substringBeforeLast(' ') + "."
        return s
    }
}
