package com.absolute.maginx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.linux.Linux
import com.absolute.maginx.termux.Guide
import com.absolute.maginx.termux.TermuxConsole
import com.absolute.maginx.termux.TermuxTools
import kotlinx.coroutines.delay

private val Good = Color(0xFF34C759)
private val Bad = Color(0xFFFF6B6B)
private val Warn = Color(0xFFFFB020)
private val Plum = Color(0xFFB98CFF)

/**
 * /termux — the full-screen Termux console. Four tabs: Console (live streaming terminal + input), Search (any
 * tool or task: the web is fetched, its commands become Install / Run cards), Plugins (AI CLIs, Termux packages,
 * monitors, one tap each), Phone (MAGIN X controls this phone: read screen, tap, type — the agent setup lives here).
 * MAGIN X style, not the black-and-green Termux look.
 */
@Composable
fun TermuxConsoleScreen(vm: MxViewModel, onBack: () -> Unit, onLinux: () -> Unit, onChat: () -> Unit) {
    val c = vm.termux
    LaunchedEffect(Unit) { vm.attachLinux(); vm.linux.refresh(); c.phoneCheck() }
    // Notices Termux being installed / the paste-mode bridge coming up while the console is open, and keeps the
    // Phone tab's adb status fresh.
    LaunchedEffect(Unit) {
        while (true) {
            delay(3_000)
            vm.linux.poll()
            if (c.tab == TermuxConsole.TAB_PHONE) c.phoneCheck()
        }
    }
    Column(Modifier.fillMaxSize().background(Mx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        PageBar("Termux", onBack, actions = { StatusChip(vm, onLinux) })
        Tabs(c)
        when (c.tab) {
            TermuxConsole.TAB_SEARCH -> SearchTab(c, vm)
            TermuxConsole.TAB_PLUGINS -> PluginsTab(c, vm)
            TermuxConsole.TAB_PHONE -> PhoneTab(c, vm, onChat)
            else -> ConsoleTab(c)
        }
    }
}

@Composable
private fun StatusChip(vm: MxViewModel, onLinux: () -> Unit) {
    val lx = vm.linux
    val label = when {
        lx.tier.isBlank() -> "Set up Linux ›"
        lx.connected -> when (lx.tier) {
            Linux.TERMUX -> "Termux · live ›"
            Linux.CODESPACE -> "Codespace · live ›"
            else -> "Cloud · live ›"
        }
        else -> "Not running ›"
    }
    val ok = lx.connected
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2).clickable { onLinux() }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (ok) Good else Warn))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Mx.Sub, fontSize = 12.sp)
    }
}

@Composable
private fun Tabs(c: TermuxConsole) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            TermuxConsole.TAB_CONSOLE to "Console",
            TermuxConsole.TAB_SEARCH to "Search",
            TermuxConsole.TAB_PLUGINS to "Plugins",
            TermuxConsole.TAB_PHONE to "Phone"
        ).forEach { (id, label) ->
            val on = c.tab == id
            Text(
                label,
                color = if (on) Color.Black else Mx.Sub,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (on) Mx.Text else Mx.Surface2)
                    .clickable { c.tab = id }.padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

// ------------------------------------------------------------------ Console

@Composable
private fun ConsoleTab(c: TermuxConsole) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Mx.Surface)
                    .verticalScroll(scroll).padding(14.dp)
            ) {
                if (c.lines.isEmpty()) {
                    Text(
                        "Run anything in your Termux Linux.\n\nTry neofetch, or open Search and ask for a tool —\nMAGIN X fetches the guide and installs it for you.",
                        color = Mx.Faint, fontSize = 12.sp, fontFamily = FontFamily.Monospace
                    )
                }
                c.lines.forEach { l -> LineText(l) }
                if (c.running) Text(c.statusLine, color = Mx.Sub, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }
        LaunchedEffect(c.lines.size, c.running) { scroll.animateScrollTo(scroll.maxValue) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (c.statusLine.isNotBlank() && !c.running) {
                Text(
                    c.statusLine,
                    color = when {
                        c.statusLine.startsWith("✖") -> Bad
                        c.statusLine.startsWith("✓") -> Good
                        else -> Mx.Faint
                    },
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                if (c.statusLine.startsWith("✖")) Text(
                    "Ask MAGIN X for another way ›", color = Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { c.askFix() }.padding(start = 8.dp)
                )
            } else Spacer(Modifier.weight(1f))
            if (c.running || c.installing != null) {
                Text(
                    "■ Stop", color = Bad, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF2A1212))
                        .clickable { c.stop() }.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (c.history + TermuxConsole.QUICK).distinct().take(8).forEach { q -> Chip(q) { c.run(q) } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            MxField(c.input, { c.input = it }, "Command…", modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(if (c.running || c.installing != null) Mx.Surface2 else Mx.Text)
                    .clickable(enabled = !c.running && c.installing == null) {
                        val t = c.input
                        c.input = ""
                        c.run(t)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("▶", color = if (c.running || c.installing != null) Mx.Faint else Color.Black, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun LineText(l: String) {
    val color = when {
        l.startsWith("$ ") -> Mx.Text
        l.startsWith("✓") -> Good
        l.startsWith("✅") -> Plum
        l.startsWith("✖") -> Bad
        l.startsWith("■") || l.startsWith("…") -> Mx.Faint
        l.startsWith("📦") -> Plum
        else -> Mx.Sub
    }
    Text(
        l, color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        fontWeight = if (l.startsWith("$ ")) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.padding(vertical = 1.dp)
    )
}

// ------------------------------------------------------------------ Search

@Composable
private fun SearchTab(c: TermuxConsole, vm: MxViewModel) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            MxField(c.search, { c.search = it }, "Search any tool, task or link…", modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(Mx.Text).clickable { c.find(c.search) },
                contentAlignment = Alignment.Center
            ) {
                Text("🔍", fontSize = 15.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip("system monitor") { c.search = "system monitor"; c.find(c.search) }
            Chip("run free llm") { c.search = "run free llm"; c.find(c.search) }
            Chip("username osint") { c.search = "username osint"; c.find(c.search) }
            Chip("paste a link →") { c.search = TermuxTools.SITE + "/bottom-monitor-cpu-ram-processes-and-system-resources/"; c.find(c.search) }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
            if (c.searching) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Mx.Sub, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(c.searchNote.ifBlank { "Searching the web…" }, color = Mx.Sub, fontSize = 12.sp)
                }
            } else if (c.searchNote.isNotBlank()) {
                Text(c.searchNote, color = Mx.Sub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            c.results.forEach { g -> GuideCard(c, vm, g) }
            if (c.results.isEmpty() && !c.searching) {
                Text(
                    "Describe a task (“how to view my performance”), name a tool, or paste any link.\n" +
                        "MAGIN X reads the page, shows what it does, and you choose Install or Run.",
                    color = Mx.Faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ------------------------------------------------------------------ Plugins

@Composable
private fun PluginsTab(c: TermuxConsole, vm: MxViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            "One-tap installs. Everything streams live in the Console tab; the AI coding agents bring their own accounts/keys.",
            color = Mx.Sub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        TermuxTools.categories.forEach { cat ->
            SectionLabel(cat)
            TermuxTools.inCategory(cat).forEach { g -> GuideCard(c, vm, g) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ------------------------------------------------------------------ Phone

/** Phone control: MAGIN X sees the screen, taps, types and opens apps (adb over wireless debugging, agent server in Termux). */
@Composable
private fun PhoneTab(c: TermuxConsole, vm: MxViewModel, onChat: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp))
                .background(Mx.Surface).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (c.phoneReady) Good else Warn))
            Spacer(Modifier.width(10.dp))
            Text(
                c.phoneStatus.ifBlank { "Checking…" },
                color = Mx.Text, fontSize = 13.sp, modifier = Modifier.weight(1f)
            )
            Text(
                "↻", color = Mx.Sub, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { c.phoneCheck() }.padding(horizontal = 8.dp)
            )
        }

        SectionLabel("Set it up (once)")
        Group {
            StepRow("1", "Install everything in Termux (adb + the agent)")
            WideButton(if (c.phoneBusy) "Working…" else "Install everything") { c.phoneInstallAll() }
            RowDivider()
            StepRow("2", "On the phone: Settings → Developer options → Wireless debugging → \"Pair device with pairing code\"")
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MxField(c.pairPort, { c.pairPort = it }, "Pairing port", modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                MxField(c.pairCode, { c.pairCode = it }, "6-digit code", modifier = Modifier.weight(1f))
            }
            WideButton("Pair") { c.phonePair() }
            RowDivider()
            StepRow("3", "Copy the MAIN port shown on the Wireless debugging screen")
            MxField(c.phonePort, { c.phonePort = it }, "Wireless debugging port", modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            WideButton("Connect") { c.phoneConnect() }
            RowDivider()
            StepRow("4", "For typing emojis and spaces safely (recommended)")
            Row(Modifier.padding(start = 14.dp, bottom = 10.dp)) {
                CardButton("Install typing keyboard") { c.phoneInstallKeyboard() }
            }
        }

        SectionLabel("Agent Service — the fast path")
        Group {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (c.agentOn) Good else Warn))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (c.agentOn) "Agent Service is ON — screens and taps in milliseconds" else "Off — adb only (still works, just slower)",
                    color = Mx.Text, fontSize = 13.sp, modifier = Modifier.weight(1f)
                )
            }
            StepRow("5", "One Android toggle — MAGIN X reads screens and taps directly, no adb in the loop")
            WideButton(if (c.agentOn) "Open the toggle again" else "Enable Agent Service") { vm.openAgentServiceSettings() }
            if (!c.agentOn) {
                val clip = LocalClipboardManager.current
                Text(
                    "Android turns this toggle off after every MAGIN X update — that's its \"restricted settings\" " +
                        "rule for self-updating apps. MAGIN X can clear it over your connected adb link:",
                    color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
                WideButton("Fix: keep the toggle on") { c.phoneAgentFix() }
                Text(
                    "Needs Connect once (the fix rides adb). Prefer it by hand? Settings → Apps → MAGIN X → ⋮ menu → " +
                        "Allow restricted settings, or run in any shell: appops set com.absolute.maginx " +
                        "ACCESS_RESTRICTED_SETTINGS allow.",
                    color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
                StepRow("⌘", "appops set com.absolute.maginx ACCESS_RESTRICTED_SETTINGS allow", clip)
                Spacer(Modifier.height(8.dp))
            }
            RowDivider()
            StepRow("⚡", "Speed Lab — time the same ops on every path, then tell MAGIN X what you saw")
            WideButton(if (c.speedBusy) "Running…" else "Run speed test") { c.phoneSpeedTest() }
            if (c.speedResult.isNotBlank()) {
                Text(
                    c.speedResult.take(900), color = Mx.Sub, fontSize = 11.sp, lineHeight = 15.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        SectionLabel("Use it")
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(18.dp)).background(Mx.Surface).padding(14.dp)
        ) {
            Text(
                "Say it in the chat — MAGIN X looks, acts and verifies by itself:",
                color = Mx.Sub, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Suggestion("Open Google and search Minecraft") { vm.send("Open Google, search for Minecraft, and tell me what you see on the results screen."); onChat() }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Suggestion("Open Instagram and read my new DMs") { vm.send("Open Instagram, check my DMs for new messages, and tell me what they say."); onChat() }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Full hands-off: MAGIN X taps and types without asking. Coordinates are clamped to the screen and every " +
                    "action is verified against the fresh screen before the next step.",
                color = Mx.Faint, fontSize = 11.sp
            )
        }

        Text(
            "■ Emergency stop",
            color = Bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(50)).background(Color(0xFF2A1212))
                .clickable { c.phoneStop(); c.tab = TermuxConsole.TAB_CONSOLE }.padding(vertical = 12.dp)
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Suggestion(text: String, onClick: () -> Unit) {
    Text(
        text, color = Mx.Text, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

// ------------------------------------------------------------------ cards & bits

@Composable
private fun GuideCard(c: TermuxConsole, vm: MxViewModel, g: Guide) {
    val clip = LocalClipboardManager.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp)).background(Mx.Surface).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(g.emoji, fontSize = 18.sp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (g.source.isNotBlank()) Text(
                    if (g.url.isBlank()) g.source else "${g.source} · tap to open",
                    color = Mx.Faint, fontSize = 11.sp,
                    modifier = Modifier.clickable(enabled = g.url.isNotBlank()) { vm.openLink(g.url) }
                )
            }
        }
        if (g.description.isNotBlank()) {
            Text(g.description, color = Mx.Sub, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (c.installing == g.title) {
            LinearProgressIndicator(
                progress = { c.installStep.toFloat() / g.steps.size.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                color = Plum, trackColor = Mx.Surface2
            )
            Text(c.installNote, color = Warn, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        g.steps.forEachIndexed { i, s -> StepRow("${i + 1}", s, clip) }
        g.usage?.let { u -> StepRow("▶", u, clip) }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (g.steps.isNotEmpty()) {
                CardButton("Install", primary = true, enabled = c.installing == null && !c.running) { c.install(g) }
            }
            g.usage?.let { u -> CardButton("Run", enabled = c.installing == null && !c.running) { c.run(u) } }
            if (c.installing == g.title) {
                CardButton("View console ▸") { c.tab = TermuxConsole.TAB_CONSOLE }
            }
        }
    }
}

@Composable
private fun StepRow(tag: String, cmd: String, clip: ClipboardManager? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tag, color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.width(20.dp))
        Text(cmd, color = Mx.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        if (clip != null) Text(
            "copy", color = Mx.Faint, fontSize = 11.sp,
            modifier = Modifier.clickable { clip.setText(AnnotatedString(cmd)) }.padding(horizontal = 6.dp)
        )
    }
}

/** Full-width action button for the Phone tab's steps. */
@Composable
private fun WideButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(50)).background(Mx.Text)
            .clickable(onClick = onClick).padding(vertical = 12.dp)
    )
}

@Composable
private fun CardButton(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        color = if (primary) Color.Black else Mx.Text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (primary) Mx.Text else Mx.Surface2)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Mx.Sub, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)
    )
}
