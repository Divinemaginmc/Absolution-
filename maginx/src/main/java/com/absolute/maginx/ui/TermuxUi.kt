package com.absolute.maginx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.linux.Linux
import com.absolute.maginx.termux.Guide
import com.absolute.maginx.termux.TermuxConsole
import com.absolute.maginx.termux.TermuxStats
import com.absolute.maginx.termux.TermuxTools
import kotlinx.coroutines.delay

/** Callback allowing chat terminal / monitor cards to jump straight into the live graphical Termux terminal. */
val LocalOpenTermux = compositionLocalOf<((String) -> Unit)?> { null }

private val Good = Color(0xFF34C759)
private val Bad = Color(0xFFFF6B6B)
private val Warn = Color(0xFFFFB020)
private val Plum = Color(0xFFB98CFF)
private val TermBg = Color(0xFF040810)
private val KeyBg = Color(0xFF0E1624)
private val KeyActive = Color(0xFF2F7CF6)

/**
 * /termux — the full-screen Termux console + Graphical Interactive Terminal.
 * Four tabs: Console (live graphical VT100 terminal with Termux extra keys + CPU/RAM usage graphs + install log),
 * Search (fetches web guides into Install / Run cards), Plugins (AI CLIs, Termux packages, monitors),
 * Phone (Wireless Debugging pairing + Agent Service Accessibility fast lane).
 */
@Composable
fun TermuxConsoleScreen(vm: MxViewModel, onBack: () -> Unit, onLinux: () -> Unit, onChat: () -> Unit) {
    val c = vm.termux
    LaunchedEffect(Unit) { vm.attachLinux(); vm.linux.refresh(); c.phoneCheck() }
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
                color = if (on) Color.White else Mx.Sub,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (on) Mx.Brand.copy(alpha = 0.24f) else Mx.Surface2)
                    .clickable { c.tab = id }.padding(vertical = 8.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}

// ------------------------------------------------------------------ Console + Graphical Termux Terminal

@Composable
private fun ConsoleTab(c: TermuxConsole) {
    val logScroll = rememberScrollState()
    val ptyVScroll = rememberScrollState()
    val ptyHScroll = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        // Mode & Graphs control bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (c.ptyActive) "⌨ ${c.ptyTitle.take(26)}" else "📋 Output log",
                color = if (c.ptyActive) Mx.Brand else Mx.Text,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (c.ptyActive) Mx.Brand.copy(alpha = 0.16f) else Mx.Surface2)
                    .clickable {
                        if (c.ptyActive) c.closeInteractive() else c.openInteractive("")
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Text(
                if (c.ptyActive) "Switch to log" else "Open Shell ▸",
                color = Mx.Sub,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2)
                    .clickable { if (c.ptyActive) c.closeInteractive() else c.openInteractive("") }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "📊 Graphs",
                color = if (c.showGraphs) Good else Mx.Sub,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (c.showGraphs) Good.copy(alpha = 0.16f) else Mx.Surface2)
                    .clickable { c.toggleGraphs() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            if (c.running || c.installing != null || c.ptyRunning) {
                Text(
                    "■ Stop",
                    color = Bad,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF2A1212))
                        .clickable { c.stop() }.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Optional live CPU / RAM / Swap graphical usage bars
        if (c.showGraphs) {
            val snap = c.stats
            if (snap != null) {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    TermuxUsageStrip(snap)
                }
            } else {
                LaunchedEffect(Unit) { c.refreshGraphsOnce() }
            }
        }

        // Main terminal viewport: 2D VT100 graphical screen when interactive, streaming log otherwise
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
            if (c.ptyActive) {
                LaunchedEffect(c.ptyTick) {
                    if (ptyVScroll.maxValue > 0) ptyVScroll.scrollTo(ptyVScroll.maxValue)
                }
                Column(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(TermBg)
                        .verticalScroll(ptyVScroll).horizontalScroll(ptyHScroll).padding(10.dp)
                ) {
                    if (c.ptyGrid.isEmpty()) {
                        Text("starting session…", color = Mx.Faint, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    } else {
                        c.ptyGrid.forEach { row ->
                            Text(
                                renderVtRow(row),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                lineHeight = 16.5.sp,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                LaunchedEffect(c.lines.size, c.running) { logScroll.animateScrollTo(logScroll.maxValue) }
                Column(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(TermBg)
                        .verticalScroll(logScroll).padding(12.dp)
                ) {
                    if (c.lines.isEmpty()) {
                        Text(
                            "Termux ready.\n\n• Tap 'Open Shell ▸' above for an interactive terminal with Termux keys\n" +
                                "• Tap '📊 Graphs' for live CPU & RAM bars\n" +
                                "• Or pick any tool in Plugins / Search — MAGIN X installs every step and opens the tool here.",
                            color = Mx.Faint, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 18.sp
                        )
                    }
                    c.lines.forEach { l -> LineText(l) }
                    if (c.running) Text(c.statusLine, color = Mx.Sub, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        // Status / Diagnose row
        if (c.statusLine.isNotBlank() && !c.running && !c.ptyRunning) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.statusLine,
                    color = when {
                        c.statusLine.startsWith("✖") -> Bad
                        c.statusLine.startsWith("✓") -> Good
                        else -> Mx.Faint
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (c.statusLine.startsWith("✖")) {
                    Text(
                        "Diagnose with MAGIN X ›", color = Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { c.askFix() }.padding(start = 8.dp)
                    )
                }
            }
        }

        // Authentic 2-row Termux Extra Keys bar (active in interactive PTY mode, or 1-tap quick chips in log mode)
        if (c.ptyActive) {
            TermuxExtraKeysBar(
                ctrlOn = c.ctrlArmed,
                altOn = c.altArmed,
                onCtrl = { c.ctrlArmed = !c.ctrlArmed },
                onAlt = { c.altArmed = !c.altArmed },
                onKey = { k ->
                    if (!c.ptyRunning) c.openInteractive("") else c.sendKey(k)
                }
            )
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip("htop") { c.openInteractive("htop") }
                (c.history + TermuxConsole.QUICK).distinct().filter { it != "htop" }.take(7).forEach { q -> Chip(q) { c.run(q) } }
            }
        }

        // Command / stdin bar
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MxField(
                c.input,
                { c.input = it },
                if (c.ptyActive && c.ptyRunning) "Type to terminal (or use keys above)…" else "Command…",
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val busy = !c.ptyActive && (c.running || c.installing != null)
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(if (busy) Mx.Surface2 else Mx.Brand)
                    .clickable(enabled = !busy) {
                        val t = c.input
                        c.input = ""
                        if (c.ptyActive) c.sendInputLine(t) else c.run(t)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("↵", color = if (busy) Mx.Faint else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TermuxExtraKeysBar(
    ctrlOn: Boolean,
    altOn: Boolean,
    onCtrl: () -> Unit,
    onAlt: () -> Unit,
    onKey: (String) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF090F1A)).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TermKey("ESC", Modifier.weight(1f)) { onKey("ESC") }
            TermKey("TAB", Modifier.weight(1f)) { onKey("TAB") }
            TermKey("CTRL", Modifier.weight(1.1f), active = ctrlOn, onClick = onCtrl)
            TermKey("ALT", Modifier.weight(1f), active = altOn, onClick = onAlt)
            TermKey("-", Modifier.weight(0.8f)) { onKey("-") }
            TermKey("/", Modifier.weight(0.8f)) { onKey("/") }
            TermKey("|", Modifier.weight(0.8f)) { onKey("|") }
            TermKey("^C", Modifier.weight(1f), danger = true) { onKey("CTRL_C") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TermKey("HOME", Modifier.weight(1.1f)) { onKey("HOME") }
            TermKey("↑", Modifier.weight(1f)) { onKey("UP") }
            TermKey("END", Modifier.weight(1f)) { onKey("END") }
            TermKey("PGUP", Modifier.weight(1.1f)) { onKey("PGUP") }
            TermKey("←", Modifier.weight(0.95f)) { onKey("LEFT") }
            TermKey("↓", Modifier.weight(0.95f)) { onKey("DOWN") }
            TermKey("→", Modifier.weight(0.95f)) { onKey("RIGHT") }
            TermKey("q", Modifier.weight(0.85f)) { onKey("q") }
        }
    }
}

@Composable
private fun TermKey(label: String, modifier: Modifier = Modifier, active: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val bg = when {
        active -> KeyActive
        danger -> Color(0xFF281318)
        else -> KeyBg
    }
    val fg = when {
        active -> Color.White
        danger -> Bad
        else -> Mx.Text
    }
    Box(
        modifier.height(32.dp).clip(RoundedCornerShape(7.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun renderVtRow(row: List<TermuxTools.Cell>): AnnotatedString = buildAnnotatedString {
    var lastIdx = row.lastIndex
    while (lastIdx >= 0 && row[lastIdx].ch == ' ' && row[lastIdx].bg == 0) lastIdx--
    if (lastIdx < 0) {
        append(" ")
        return@buildAnnotatedString
    }
    var i = 0
    while (i <= lastIdx) {
        val c0 = row[i]
        var j = i + 1
        while (j <= lastIdx && row[j].fg == c0.fg && row[j].bg == c0.bg && row[j].bold == c0.bold) j++
        val fgColor = if (c0.fg != 0) Color(c0.fg) else Color(0xFFE6EDF3)
        val bgColor = if (c0.bg != 0) Color(c0.bg) else Color.Transparent
        withStyle(
            SpanStyle(
                color = fgColor,
                background = bgColor,
                fontWeight = if (c0.bold) FontWeight.Bold else FontWeight.Normal
            )
        ) {
            for (k in i until j) append(row[k].ch)
        }
        i = j
    }
}

// ------------------------------------------------------------------ Shared Termux Live Usage Graphs (Console + Chat `$ htop`)

private fun fmtBytes(bytes: Long): String {
    if (bytes <= 0L) return "0B"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return "%.1fG".format(gb)
    val mb = bytes / (1024.0 * 1024.0)
    return "%.0fM".format(mb)
}

private fun barTint(pct: Int): Color = when {
    pct >= 82 -> Bad
    pct >= 52 -> Color(0xFF5AC8FA)
    else -> Color(0xFF5AF78E)
}

@Composable
private fun UsageBarRow(label: String, pct: Int, rightText: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color(0xFF5AC8FA), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
        Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF141E2E))) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth((pct.coerceIn(0, 100)) / 100f)
                    .clip(RoundedCornerShape(4.dp)).background(color)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(rightText, color = Mx.Sub, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}

@Composable
private fun TermuxUsageStrip(snap: TermuxStats.Snapshot) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF070E1A)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (snap.cores.isNotEmpty()) {
            snap.cores.take(8).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { c ->
                        val right = if (c.mhz > 0) "${c.pct}% ${"%.1f".format(c.mhz / 1000.0)}G" else "${c.pct}%"
                        UsageBarRow("CPU${c.id}", c.pct, right, barTint(c.pct), Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (snap.memTotal > 0L) {
            val memPct = ((snap.memUsed * 100L) / snap.memTotal).toInt().coerceIn(0, 100)
            UsageBarRow("Mem", memPct, "${fmtBytes(snap.memUsed)}/${fmtBytes(snap.memTotal)}", Color(0xFF5AF78E), Modifier.fillMaxWidth())
        }
        if (snap.swapTotal > 0L) {
            val swpPct = ((snap.swapUsed * 100L) / snap.swapTotal).toInt().coerceIn(0, 100)
            UsageBarRow("Swp", swpPct, "${fmtBytes(snap.swapUsed)}/${fmtBytes(snap.swapTotal)}", Warn, Modifier.fillMaxWidth())
        } else if (snap.diskTotal > 0L) {
            val dskPct = ((snap.diskUsed * 100L) / snap.diskTotal).toInt().coerceIn(0, 100)
            UsageBarRow("Dsk", dskPct, "${fmtBytes(snap.diskUsed)}/${fmtBytes(snap.diskTotal)}", Color(0xFF79C0FF), Modifier.fillMaxWidth())
        }
    }
}

/**
 * Rendered directly inside Chat when the user runs `$ htop`, `$ top`, or `$ btop`:
 * borderless Termux-style CPU core bars, Memory/Swap bars, and colored process table + 1-tap `⤢ Live Termux`.
 */
@Composable
fun TermuxMonitorCard(snap: TermuxStats.Snapshot, cmd: String, status: String) {
    val openTermux = LocalOpenTermux.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TermBg).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$ $cmd", color = Color(0xFF5AF78E), fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            if (snap.load.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Text("load ${snap.load.joinToString(" ") { "%.2f".format(it) }}", color = Mx.Faint, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.weight(1f))
            if (openTermux != null) {
                Text(
                    "⤢ Live Termux",
                    color = Mx.Brand,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Brand.copy(alpha = 0.15f))
                        .clickable { openTermux(cmd) }.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        TermuxUsageStrip(snap)
        if (snap.processes.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color(0xFF163222)).padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text("PID", color = Color(0xFF5AF78E), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                Text("USER", color = Color(0xFF5AF78E), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.width(58.dp))
                Text("CPU%", color = Color(0xFF5AF78E), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                Text("MEM%", color = Color(0xFF5AF78E), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                Text("COMMAND", color = Color(0xFF5AF78E), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            snap.processes.take(12).forEach { p ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 1.5.dp)) {
                    Text("${p.pid}", color = Color(0xFF79C0FF), fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(46.dp))
                    Text(p.user.take(7), color = Color(0xFF5AC8FA), fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(58.dp))
                    Text("%.1f".format(p.cpu), color = if (p.cpu >= 25.0) Bad else Mx.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(44.dp))
                    Text("%.1f".format(p.mem), color = Mx.Sub, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(44.dp))
                    Text(p.cmd, color = Mx.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
        if (status.isNotBlank()) {
            Text(status, color = if (status.startsWith("✓")) Good else Mx.Sub, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun LineText(l: String) {
    if (l.contains('\u001B')) {
        Text(termAnsiSpans(l), fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 1.dp))
        return
    }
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

private val LOG_ANSI_FG = mapOf(
    30 to Color(0xFF6E7681), 31 to Color(0xFFFF6B6B), 32 to Color(0xFF5AF78E), 33 to Color(0xFFF3F99D),
    34 to Color(0xFF6C9EF8), 35 to Color(0xFFFF7AC6), 36 to Color(0xFF5AC8FA), 37 to Color(0xFFE6E6E6),
    90 to Color(0xFF8B949E), 91 to Color(0xFFFF7B72), 92 to Color(0xFF7EE787), 93 to Color(0xFFFFEA7F),
    94 to Color(0xFF79C0FF), 95 to Color(0xFFD2A8FF), 96 to Color(0xFF76E4EA), 97 to Color(0xFFFFFFFF)
)

private fun termAnsiSpans(text: String): AnnotatedString {
    val sb = AnnotatedString.Builder()
    val run = StringBuilder()
    var fg: Color? = null
    var bold = false
    fun flush() {
        if (run.isNotEmpty()) {
            sb.withStyle(SpanStyle(color = fg ?: Mx.Text, fontWeight = if (bold) FontWeight.Bold else null)) { append(run.toString()) }
            run.setLength(0)
        }
    }
    var i = 0
    while (i < text.length) {
        if (text[i] == '\u001B') {
            val m = Regex("\\u001B\\[([0-9;]*)m").find(text, i)
            if (m != null && m.range.first == i) {
                flush()
                val codes = m.groupValues[1].split(';').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
                if (codes.isEmpty()) { fg = null; bold = false }
                for (cd in codes) when (cd) {
                    0 -> { fg = null; bold = false }
                    1 -> bold = true
                    22 -> bold = false
                    39 -> fg = null
                    else -> if ((cd in 30..37) || (cd in 90..97)) fg = LOG_ANSI_FG[cd]
                }
                i = m.range.last + 1
                continue
            }
        }
        run.append(text[i])
        i++
    }
    flush()
    return sb.toAnnotatedString()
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
                        "MAGIN X reads the page, shows what it does, runs every install step automatically, and opens the tool in the graphical terminal.",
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
            "One-tap installs. Every step runs automatically in order, then launches the tool in the graphical Termux terminal.",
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

/** Phone control: Wireless Debugging pairing + Agent Service Accessibility fast lane. */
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
            color = Bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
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
                CardButton("Install & Run", primary = true, enabled = c.installing == null && !c.running) { c.install(g, autoRun = true) }
            }
            g.usage?.let { u ->
                val workDir = g.steps.fold<String, String?>(null) { acc, st -> TermuxTools.stepChdir(st, acc) }
                CardButton("Run UI ▸", enabled = c.installing == null && !c.running) {
                    c.openInteractive(cmd = u, cwd = workDir, title = "${g.title} · $u")
                }
            }
            if (c.installing == g.title) {
                CardButton("View progress ▸") { c.tab = TermuxConsole.TAB_CONSOLE }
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

@Composable
private fun WideButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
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
