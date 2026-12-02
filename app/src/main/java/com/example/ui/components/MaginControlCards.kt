package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.magin.NvidiaBudget
import com.example.ai.magin.OfflineLlmCore
import com.example.ui.chat.ChatFxPrefs
import kotlinx.coroutines.launch

private val CardPink = Color(0xFFFF2E9A)
private val CardCyan = Color(0xFF22E5FF)
private val CardGreen = Color(0xFF7DFF3A)
private val CardText = Color(0xFFF4ECFA)
private val CardLow = Color(0xFFB7A6C8)

@Composable
private fun NeonCard(tag: String, content: @Composable () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xE61A0A22), Color(0xE60B0614))))
            .border(1.dp, CardPink.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag(tag)
    ) { content() }
}

@Composable
private fun Meter(value: Float, from: Color, to: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.08f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(value.coerceIn(0.015f, 1f))
                .height(8.dp)
                .background(Brush.horizontalGradient(listOf(from, to)))
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, color: Color = CardCyan, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (selected) Color.Black else color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) color else color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

/** NVIDIA usage today + the daily cap level ("don't burn my credit card"). */
@Composable
fun NvidiaBudgetCard() {
    val u by NvidiaBudget.usage.collectAsState()
    NeonCard("settings_nvidia_budget") {
        Text("⚡ NVIDIA CREDIT GUARD", color = CardCyan, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text(
            "Ultra only wakes up for genuinely hard tasks. Free keyless cores answer everything else — hitting a cap never breaks MAGIN-X.",
            color = CardLow, fontSize = 12.sp, lineHeight = 16.sp
        )
        Text("Today: ${u.total} / ${u.level.dailyTotal} calls", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Meter(u.total / u.level.dailyTotal.toFloat(), CardCyan, CardPink)
        Text("Ultra (hard tasks): ${u.ultra} / ${u.level.dailyUltra}", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Meter(u.ultra / u.level.dailyUltra.toFloat(), Color(0xFFB06CFF), CardPink)
        Text("Saved by cache: ${u.cacheHits} · skipped to protect credit: ${u.blocked}", color = CardLow, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NvidiaBudget.Level.entries.forEach { lvl ->
                Chip("${lvl.label} · ${lvl.dailyTotal}", selected = lvl == u.level) { NvidiaBudget.setLevel(lvl) }
            }
        }
    }
}

/** The on-device Qwen brain: what fits this phone, download / remove. */
@Composable
fun OfflineBrainCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st by OfflineLlmCore.state.collectAsState()
    var refresh by remember { mutableIntStateOf(0) }
    val ram = remember { OfflineLlmCore.totalRamGb(context) }
    val best = remember { OfflineLlmCore.bestModelForDevice(context) }
    val installed = remember(refresh, st.phase) { OfflineLlmCore.installedModels(context) }
    var note by remember { mutableStateOf<String?>(null) }
    NeonCard("settings_offline_brain") {
        Text("📴 OFFLINE BRAIN", color = CardGreen, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text(
            "Phone RAM ≈ ${"%.1f".format(ram)} GB → " + (best?.let { "best fit: ${it.label} (~${it.approxMb} MB)" } ?: "too little RAM for an on-device LLM"),
            color = CardLow, fontSize = 12.sp
        )
        if (installed.isNotEmpty()) {
            Text("Installed: ${installed.joinToString { it.label }} ✅", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        if (st.phase == OfflineLlmCore.Phase.DOWNLOADING || st.phase == OfflineLlmCore.Phase.LOADING) {
            Text("${st.model?.label ?: ""} · ${st.detail}", color = CardText, fontSize = 12.sp)
            Meter(st.progress, CardGreen, CardCyan)
        }
        if (st.phase == OfflineLlmCore.Phase.ERROR && st.detail.isNotBlank()) {
            Text("⚠ ${st.detail}", color = Color(0xFFFF8FA3), fontSize = 12.sp)
        }
        note?.let { Text(it, color = CardLow, fontSize = 11.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OfflineLlmCore.Model.entries.filter { ram >= it.minRamGb }.forEach { m ->
                val have = m in installed
                Chip(if (have) "${m.label} ✓" else "⬇ ${m.label}", selected = have, color = CardGreen) {
                    if (!have && st.phase != OfflineLlmCore.Phase.DOWNLOADING) {
                        note = "Downloads on Wi-Fi only, in the background."
                        scope.launch { OfflineLlmCore.download(context, m, requireUnmetered = true); refresh++ }
                    }
                }
            }
            if (installed.isNotEmpty()) {
                Chip("Remove", selected = false, color = Color(0xFFFF4D6D)) { OfflineLlmCore.clear(context); refresh++ }
            }
        }
    }
}

/** Mob vibration: Minimal (arrow tap + COOL tap only) or Off. */
@Composable
fun MobHapticsCard() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(ChatFxPrefs.haptics(context)) }
    var sound by remember { mutableStateOf(ChatFxPrefs.sound(context)) }
    LaunchedEffect(Unit) { on = ChatFxPrefs.haptics(context) }
    NeonCard("settings_mob_fx") {
        Text("🐺 3D MOB REACTIONS", color = CardPink, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text("Mobs live in every chat. Tap ⚡ FX in a chat header to test every animation.", color = CardLow, fontSize = 12.sp)
        Text("Vibration", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Minimal", selected = on, color = CardPink) { on = true; ChatFxPrefs.setHaptics(context, true) }
            Chip("Off", selected = !on, color = CardPink) { on = false; ChatFxPrefs.setHaptics(context, false) }
        }
        Spacer(Modifier.height(2.dp))
        Text("Mob sounds", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("On", selected = sound, color = CardCyan) { sound = true; ChatFxPrefs.setSound(context, true) }
            Chip("Off", selected = !sound, color = CardCyan) { sound = false; ChatFxPrefs.setSound(context, false) }
        }
        Spacer(Modifier.height(2.dp))
        MobChaosSlider()
    }
}

/** Settings → "Mob Chaos Level": Chill / Alive / Full GTA Madness (how often mobs act on their own). */
@Composable
fun MobChaosSlider() {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(ChatFxPrefs.mobChaos(context)) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Mob Chaos Level", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(
            when (level) { 0 -> "😌 "; 1 -> "🐾 "; else -> "🚨 " } + ChatFxPrefs.chaosLabel(level),
            color = if (level == 2) CardPink else CardCyan, fontSize = 12.sp, fontWeight = FontWeight.Black
        )
    }
    Slider(
        value = level.toFloat(),
        onValueChange = { v ->
            val n = Math.round(v).coerceIn(0, 2)
            if (n != level) {
                level = n
                ChatFxPrefs.setMobChaos(context, n)
                com.example.ui.chat.MobStage.setChaos(n)
            }
        },
        valueRange = 0f..2f,
        steps = 1,
        colors = SliderDefaults.colors(thumbColor = CardPink, activeTrackColor = CardPink, inactiveTrackColor = CardLow.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("settings_mob_chaos_slider")
    )
    Text(
        when (level) {
            0 -> "Chill: mobs breathe, blink and watch you, rare cameos."
            1 -> "Alive: parkour on bubbles, foam-arrow chases, selfies, anvil crafting."
            else -> "Full GTA Madness: TNT confetti, Sonic Booms, dragon peeks — constantly."
        },
        color = CardLow, fontSize = 11.sp
    )
}

/**
 * 🎙️⚔️ Settings → AI: neural voices (on by default), the optional Wi-Fi offline voice pack, the
 * SIEGE intensity slider (default Full GTA Chaos), the 3D Player Twin customizer and the 🧠 Brains.
 */
@Composable
fun SiegeVoiceCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var voices by remember { mutableStateOf(com.example.voice.NeuralVoice.enabled(context)) }
    var intensity by remember { mutableIntStateOf(com.example.siege.SiegePrefs.intensity(context)) }
    var twin by remember { mutableStateOf(com.example.siege.TwinProfile.load(context)) }
    var cinema: com.example.ui.cinema.CutsceneDirector.Mode by remember { mutableStateOf(com.example.ui.cinema.CinemaPrefs.mode(context)) }
    var showBrains by remember { mutableStateOf(false) }
    val pack by com.example.voice.KokoroVoiceCore.state.collectAsState()
    LaunchedEffect(Unit) { com.example.voice.KokoroVoiceCore.init(context) }
    NeonCard("settings_siege_voice") {
        Text("🎙️ NEURAL VOICES", color = CardCyan, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text("Every character has its own studio-mastered voice. They wake up on your first tap.", color = CardLow, fontSize = 12.sp, lineHeight = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("On", selected = voices, color = CardCyan) { voices = true; com.example.voice.NeuralVoice.setEnabled(context, true) }
            Chip("Off", selected = !voices, color = CardCyan) { voices = false; com.example.voice.NeuralVoice.setEnabled(context, false) }
            Chip("▶ Preview", selected = false, color = CardGreen) {
                com.example.voice.VoiceQueueManager.say(com.example.voice.VoiceCharacter.MAGIN_X, "MAGIN X online. Voices calibrated.", com.example.voice.VoiceQueueManager.Priority.REPLY, force = true)
            }
        }
        val packLine = when (pack.phase) {
            com.example.voice.KokoroVoiceCore.Phase.READY -> "✅ Offline voice pack installed"
            com.example.voice.KokoroVoiceCore.Phase.DOWNLOADING -> "⬇️ Downloading… ${(pack.progress * 100).toInt()}%"
            com.example.voice.KokoroVoiceCore.Phase.ERROR -> "⚠️ ${pack.detail}"
            com.example.voice.KokoroVoiceCore.Phase.NOT_INSTALLED -> "Offline voices: optional ~92 MB pack (Wi-Fi only, cached once)"
        }
        Text(packLine, color = CardText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (pack.phase == com.example.voice.KokoroVoiceCore.Phase.DOWNLOADING) Meter(pack.progress, CardCyan, CardPink)
        if (pack.phase == com.example.voice.KokoroVoiceCore.Phase.NOT_INSTALLED || pack.phase == com.example.voice.KokoroVoiceCore.Phase.ERROR) {
            Chip("Download on Wi-Fi", selected = false, color = CardCyan, modifier = Modifier.testTag("settings_voice_pack_btn")) {
                scope.launch { com.example.voice.KokoroVoiceCore.install(context) }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("⚔️ SIEGE INTENSITY", color = CardPink, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Villain ambushes", color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(com.example.siege.SiegePrefs.LABELS[intensity], color = if (intensity == 3) CardPink else CardCyan, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Slider(
            value = intensity.toFloat(),
            onValueChange = { v ->
                val n = Math.round(v).coerceIn(0, 3)
                if (n != intensity) { intensity = n; com.example.siege.SiegePrefs.setIntensity(context, n) }
            },
            valueRange = 0f..3f,
            steps = 2,
            colors = SliderDefaults.colors(thumbColor = CardPink, activeTrackColor = CardPink, inactiveTrackColor = CardLow.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth().testTag("settings_siege_slider")
        )
        Text(
            when (intensity) {
                0 -> "Off: Herobrine and Entity 303 never invade."
                1 -> "Low: rare ambushes, at most one every 20 minutes."
                2 -> "Medium: ambushes on big peaks, one every 8 minutes max."
                else -> "Full GTA Chaos: the instant hype or beef peaks, they strike."
            },
            color = CardLow, fontSize = 11.sp
        )

        Spacer(Modifier.height(6.dp))
        Text("🎬 CINEMA", color = CardPink, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("settings_cinema_row")) {
            com.example.ui.cinema.CutsceneDirector.Mode.entries.forEach { m ->
                Chip(com.example.ui.cinema.CinemaPrefs.LABELS[m.ordinal], selected = cinema == m, color = CardPink) {
                    cinema = m; com.example.ui.cinema.CinemaPrefs.setMode(context, m)
                }
            }
        }
        Text(
            when (cinema) {
                com.example.ui.cinema.CutsceneDirector.Mode.OFF -> "Off: battles stay in the chat, no 3D cutscenes."
                com.example.ui.cinema.CutsceneDirector.Mode.BIG -> "Big moments (kills, beatdowns, MVP) + a mob cutscene every 45 s at most. Tap to skip."
                com.example.ui.cinema.CutsceneDirector.Mode.MAX -> "Max: every big moment + mob cutscenes every 20 s. Tap to skip."
            },
            color = CardLow, fontSize = 11.sp
        )

        Spacer(Modifier.height(6.dp))
        Text("🧍 YOUR 3D PLAYER TWIN", color = CardGreen, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        fun update(p: com.example.siege.TwinProfile) { twin = p; com.example.siege.TwinProfile.save(context, p) }
        Text("Weapon", color = CardText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.example.siege.TwinProfile.WEAPONS.forEach { w ->
                val label = when (w) { "bow" -> "🏹 Bow"; "sword" -> "⚔️ Sword"; else -> "🔱 Trident" }
                Chip(label, selected = twin.weapon == w, color = CardGreen) { update(twin.copy(weapon = w, range = w != "sword")) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("🎯 Range Mode", selected = twin.range, color = CardCyan) { update(twin.copy(range = true)) }
            Chip("💥 Melee", selected = !twin.range, color = CardCyan) { update(twin.copy(range = false)) }
        }
        Text("Shirt", color = CardText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.example.siege.TwinProfile.COLORS.take(8).forEach { c -> Swatch(c, twin.shirt == c) { update(twin.copy(shirt = c)) } }
        }
        Text("Skin", color = CardText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.example.siege.TwinProfile.SKINS.forEach { c -> Swatch(c, twin.skin == c) { update(twin.copy(skin = c)) } }
        }

        Spacer(Modifier.height(6.dp))
        Chip("🧠 View the 12 Brains", selected = false, color = CardPink, modifier = Modifier.testTag("settings_brains_btn")) { showBrains = true }
    }
    if (showBrains) BrainsDrawer(onDismiss = { showBrains = false })
}

@Composable
private fun Swatch(rgb: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF000000 or rgb.toLong()))
            .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else CardLow.copy(alpha = 0.5f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(11.dp)
    )
}

/**
 * 🧠 The Brains drawer: every character's power rank (#1–#12) and the model actually answering for
 * it right now (live from [com.example.ai.brains.MobBrainRouter.active]).
 */
@Composable
fun BrainsDrawer(onDismiss: () -> Unit) {
    val live by com.example.ai.brains.MobBrainRouter.active.collectAsState()
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xF2120A1E), Color(0xF2050C1E))))
                .border(1.dp, CardPink.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(16.dp)
                .testTag("brains_drawer"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("🧠 THE 12 BRAINS", color = CardPink, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            Text("Every character thinks with its own model. Social EQ is on for all of them: smart by default, never piling on.", color = CardLow, fontSize = 11.sp, lineHeight = 15.sp)
            com.example.ai.brains.MobBrainRouter.brains.sortedBy { it.ch.rank }.forEach { b ->
                val model = live[b.ch.id] ?: com.example.ai.brains.MobBrainRouter.plannedLabel(b.ch)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("#${b.ch.rank}", color = if (b.ch.rank <= 2) CardPink else CardCyan, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    Text(b.ch.emoji, fontSize = 18.sp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.ch.displayName, color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(model, color = CardGreen, fontSize = 11.sp)
                        Text("Asked for: ${b.requested}", color = CardLow, fontSize = 10.sp)
                    }
                }
            }
            Chip("Close", selected = false, color = CardCyan) { onDismiss() }
        }
    }
}
