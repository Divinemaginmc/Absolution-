package com.example.ui.chat

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * MAGIN-X Live Cheer & Commentary: every activity / emotion / GTA moment drops ONE punchy,
 * high-ego toast (and, if enabled, MAGIN-X says it out loud in a deep voice).
 *
 * Rules so it never clouds the chat: 4.5 s global cooldown (GTA finishers + manual Director
 * triggers bypass it), never the same line twice in a row of 14, the banner auto-hides in 4 s.
 */
object MaginCheer {
    data class Line(val id: Long, val text: String, val tone: Tone, val at: Long)
    enum class Tone { CHEER, ROAST, SCANNER, GOLD, DRY }

    private const val PREFS = "absolution_chat_fx"
    private val _line = MutableStateFlow<Line?>(null)
    val line: StateFlow<Line?> = _line.asStateFlow()

    @Volatile private var app: Context? = null
    @Volatile private var lastAt = 0L
    private val recent = ArrayDeque<String>()
    private var seq = 0L

    fun attach(context: Context) { app = context.applicationContext }

    fun bannerOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("cheer_banner", true)
    fun setBannerOn(context: Context, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("cheer_banner", on).apply()
    fun voiceOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("cheer_voice", false)
    fun setVoiceOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("cheer_voice", on).apply()
        if (on) Voice.warm(context) else Voice.stop()
    }

    /** An explicit line (scanner commentary, AI one-liner…). [force] skips the cooldown. */
    fun say(text: String, tone: Tone = Tone.CHEER, force: Boolean = false) {
        val t = text.replace(Regex("\\s+"), " ").trim().take(120)
        if (t.isBlank()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastAt < 4_500L) return
        val c = app
        if (c != null && !bannerOn(c) && !voiceOn(c)) return
        lastAt = now
        track(t)
        _line.value = Line(++seq, t, tone, now)
        if (c != null && voiceOn(c)) Voice.speak(c, t)
    }

    fun dismiss() { _line.value = null }

    /** Speak a line in MAGIN-X's deep voice right now (AR battle commentary, trailer…), no banner. */
    fun speak(context: Context, text: String) = Voice.speak(context, text)

    /** An activity just fired on the mob stage (event name as MobStage knows it). */
    fun onActivity(event: String, sign: String?) {
        val key = event.uppercase(Locale.ROOT)
        val pool = POOLS[key] ?: return
        val force = key in FORCED
        val tone = when (key) {
            "GTA_PURSUIT", "SIRENS", "HELI_SPOTLIGHT", "GOLEM_CHASE" -> Tone.SCANNER
            "MISSION_PASSED", "GTA_FINISHER", "VICTORY" -> Tone.GOLD
            "ROAST_WIN", "GTA_WASTED", "CAP_DETECTED" -> Tone.ROAST
            "LOWRIDER", "GTA_CRUISE" -> Tone.DRY
            else -> Tone.CHEER
        }
        say(pick(pool), tone, force)
    }

    fun pick(pool: List<String>): String {
        val fresh = pool.filter { it !in recent }
        return (fresh.ifEmpty { pool }).random()
    }

    private fun track(t: String) {
        recent.addLast(t)
        while (recent.size > 14) recent.removeFirst()
    }

    private val FORCED = setOf("GTA_FINISHER", "MISSION_PASSED", "GTA_WASTED")

    val POOLS: Map<String, List<String>> = mapOf(
        "LOWRIDER" to listOf(
            "Two Stars of mild chaos. The Creeper insisted on the lowrider.",
            "Cruising speed. This chat is barely a misdemeanor.",
            "Hydraulics engaged. Your banter, sadly, isn't.",
            "Low and slow, like the IQ in here. I'm kidding. Mostly.",
            "Minecart lowrider on patrol. I designed the suspension, obviously."
        ),
        "GTA_PURSUIT" to listOf(
            "Dispatch: suspects escalating in chat sector seven. All units respond.",
            "10-4, three stars. Iron Golem is in pursuit. Creeper is NOT cooperating.",
            "Air support overhead. Nobody move. Especially you.",
            "Code red, roast in progress. MAGIN-X has the chopper.",
            "Be advised: verbal assault with a deadly comeback. Requesting backup."
        ),
        "SIRENS" to listOf("Lights on. Somebody in here is about to get booked.", "Sirens. I'm not the police — I'm worse. I'm accurate."),
        "HELI_SPOTLIGHT" to listOf("Spotlight on the guilty. You know who you are.", "Chopper eyes on every bubble. Smile for the evidence."),
        "GOLEM_CHASE" to listOf("Golem's chasing the Creeper. Classic Tuesday.", "Run, Creeper. The Golem never skips leg day."),
        "CREEPER_HISS" to listOf("Ssssss… that's the sound of a friendship about to explode.", "Creeper detected. Something in this chat is about to blow up."),
        "GTA_WASTED" to listOf("WASTED. Respawn at the hospital, with your dignity sold separately.", "That bubble just got deleted from the food chain."),
        "MISSION_PASSED" to listOf("MISSION PASSED. Respect plus. I approve — rare, savor it.", "Mission passed. Even the Ender Dragon showed up to clap."),
        "GTA_FINISHER" to listOf("WASTED. Mission passed. That's a knockout, ladies and gentlemen.", "Knockout confirmed. One of you is a legend, the other is a cautionary tale."),
        "COOL_VIBE" to listOf("Smooth. I'd almost call it MAGIN-X tier. Almost.", "Effortless. The wolf put on shades for that one."),
        "ROAST_WIN" to listOf("Roast landed. Somebody call a burn unit.", "That roast had my code signature on it. Respect."),
        "SKELETON_FIX" to listOf("Fact check from the Skeleton. Precision is my love language.", "Arrow of truth, delivered. You're welcome."),
        "TOPIC_SHIFT" to listOf("New topic. The Dragon approves the plot twist.", "Topic switched. Smooth pivot, I'll allow it."),
        "CAP_DETECTED" to listOf("Cap detected. The villager's eyebrows don't lie.", "That claim has more cap than a hat store."),
        "RESPECT" to listOf("Respect. Wholesome behavior detected — suspicious, but welcome.", "The Golem brought a poppy. That's how you know it's real."),
        "HYPE_LAUGH" to listOf("Okay, that was funny. Don't let it go to your head. That's my job.", "The Allay is crying laughing. So is the server."),
        "EMOTIONAL_SUPPORT" to listOf("Chin up. You're built different — I checked the source code.", "Soft mode on. Nobody falls apart on my watch."),
        "ARGUMENT" to listOf("A duel. The Warden can hear your heartbeat from here.", "Tension rising. I brought popcorn and judgment."),
        "DRAGON_FLYBY" to listOf("Ender Dragon flyby. Bow to the production value.", "Dragon on the radar. I only summon her for legends."),
        "CHEST_DROP" to listOf("Loot drop. Open it before the Creeper does.", "Chest incoming. Generosity looks good on me."),
        "XP_BURST" to listOf("XP everywhere. Level up, peasants. Lovingly.", "Experience orbs. Unlike some people's arguments, these have value."),
        "VICTORY" to listOf("Victory. Crown fits nicely, doesn't it?", "W. Clean, cold, calculated. My favourite flavour."),
        "POKE" to listOf("Did you just poke my Skeleton? Bold.", "Poke the mobs again and they unionize.", "The cast is not a stress ball. Okay fine, it is."),
        "FLICK" to listOf("Mob yeeted. Physics engine courtesy of yours truly.", "Gravity: still undefeated. Except by me."),
        "EMOTE" to listOf("Feelings deployed at 60fps.", "Emotion rendered. Flawlessly, obviously.")
    )

    // ------------------------------------------------------------------ deep voice
    private object Voice {
        private var tts: TextToSpeech? = null
        @Volatile private var ok = false
        private var pending: String? = null

        fun warm(context: Context) {
            if (tts != null) return
            runCatching {
                tts = TextToSpeech(context.applicationContext) { status ->
                    ok = status == TextToSpeech.SUCCESS
                    if (ok) {
                        runCatching {
                            tts?.language = Locale.US
                            // Deep, slightly slowed "cyber-overlord" delivery.
                            tts?.setPitch(0.55f)
                            tts?.setSpeechRate(1.02f)
                        }
                        pending?.let { speakNow(it) }
                        pending = null
                    }
                }
            }.onFailure { Log.d("MaginCheer", "tts unavailable: ${it.message}") }
        }

        fun speak(context: Context, text: String) {
            warm(context)
            if (ok) speakNow(text) else pending = text
        }

        private fun speakNow(text: String) {
            runCatching { tts?.speak(text.replace(Regex("[^\\p{L}\\p{N}\\s.,!?'’-]"), " "), TextToSpeech.QUEUE_FLUSH, null, "magin_cheer") }
        }

        fun stop() {
            runCatching { tts?.stop(); tts?.shutdown() }
            tts = null
            ok = false
        }
    }
}

private fun toneBrush(t: MaginCheer.Tone): Brush = when (t) {
    MaginCheer.Tone.GOLD -> Brush.linearGradient(listOf(Color(0xF22A1C02), Color(0xF2402A05)))
    MaginCheer.Tone.SCANNER -> Brush.linearGradient(listOf(Color(0xF2050C1E), Color(0xF2140622)))
    MaginCheer.Tone.ROAST -> Brush.linearGradient(listOf(Color(0xF2240410), Color(0xF2160620)))
    MaginCheer.Tone.DRY -> Brush.linearGradient(listOf(Color(0xF2120A1E), Color(0xF20A1420)))
    MaginCheer.Tone.CHEER -> Brush.linearGradient(listOf(Color(0xF22A0A1E), Color(0xF2120A2A)))
}

private fun toneAccent(t: MaginCheer.Tone): Color = when (t) {
    MaginCheer.Tone.GOLD -> Color(0xFFFFD84D)
    MaginCheer.Tone.SCANNER -> Color(0xFF4DA3FF)
    MaginCheer.Tone.ROAST -> Color(0xFFFF4D6D)
    MaginCheer.Tone.DRY -> Color(0xFF2EF2E2)
    MaginCheer.Tone.CHEER -> Color(0xFFFF2E9A)
}

/** The toast itself. Put it near the top of the chat; it slides in and auto-hides. */
@Composable
fun MaginCheerBanner(modifier: Modifier = Modifier) {
    val line by MaginCheer.line.collectAsState()
    var shown by remember { mutableStateOf<MaginCheer.Line?>(null) }
    LaunchedEffect(line?.id) {
        val l = line ?: return@LaunchedEffect
        shown = l
        delay(if (l.tone == MaginCheer.Tone.GOLD) 5_000L else 4_000L)
        if (shown?.id == l.id) shown = null
    }
    AnimatedVisibility(
        visible = shown != null,
        enter = slideInVertically(spring(dampingRatio = 0.62f, stiffness = 520f)) { -it } + fadeIn() + scaleIn(initialScale = 0.92f),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val l = shown ?: return@AnimatedVisibility
        val accent = toneAccent(l.tone)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(toneBrush(l.tone))
                .border(1.dp, Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.25f))), RoundedCornerShape(16.dp))
                .clickable { shown = null; MaginCheer.dismiss() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("magin_cheer_banner")
        ) {
            MaginAvatar(size = 26.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = when (l.tone) {
                    MaginCheer.Tone.SCANNER -> "📻 "
                    MaginCheer.Tone.GOLD -> "🏆 "
                    MaginCheer.Tone.ROAST -> "💀 "
                    else -> ""
                } + l.text,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
