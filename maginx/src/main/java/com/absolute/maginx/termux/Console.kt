package com.absolute.maginx.termux

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.ai.WebSearch
import com.absolute.maginx.linux.Linux
import com.absolute.maginx.linux.LinuxRules
import com.absolute.maginx.plugins.Net
import com.absolute.maginx.plugins.PJson
import com.absolute.maginx.plugins.asObj
import com.absolute.maginx.plugins.list
import com.absolute.maginx.plugins.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The /termux console: state + actions (like [com.absolute.maginx.linux.LinuxController], UI state lives here so
 * MxViewModel stays small). Runs commands in the user's Linux with live streamed output, finds tools on the web
 * (any site) as ready-to-run cards, and installs the built-in catalog with one tap. Safety stays with the owner:
 * every command goes through [LinuxRules] (blocked ones never run).
 */
class TermuxConsole(private val vm: MxViewModel, private val scope: CoroutineScope) {

    companion object {
        const val TAB_CONSOLE = "console"
        const val TAB_SEARCH = "search"
        const val TAB_PLUGINS = "plugins"
        const val TAB_PHONE = "phone"
        val QUICK = listOf("neofetch", "node --version", "pkg update", "ls", "df -h", "uname -a")
        private val ANSI = Regex("\u001B\\[[0-9;]*[A-Za-z]")
        private val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
        private const val MAX_MS = 900_000L
    }

    var tab by mutableStateOf(TAB_CONSOLE)
    var input by mutableStateOf("")
    var search by mutableStateOf("")
    var searching by mutableStateOf(false)
    var searchNote by mutableStateOf("")
    val results = mutableStateListOf<Guide>()

    val lines = mutableStateListOf<String>()
    var running by mutableStateOf(false)
    var statusLine by mutableStateOf("")
    var installing by mutableStateOf<String?>(null)
    var installStep by mutableIntStateOf(0)
    var installNote by mutableStateOf("")
    val history = mutableStateListOf<String>()

    private var job: Job? = null
    @Volatile private var cur: TermuxJob? = null

    fun append(s: String) {
        val clean = ANSI.replace(s.replace("\t", "  "), "")
        lines.add(clean.trimEnd())
        while (lines.size > 500) lines.removeAt(0)
    }

    private fun remember(cmd: String) {
        if (history.firstOrNull() == cmd) return
        history.add(0, cmd)
        while (history.size > 8) history.removeAt(history.lastIndex)
    }

    // ------------------------------------------------------------------ run

    /** Runs one command (the input row, a quick chip, a card's Run button). Streams; keeps the console usable. */
    fun run(raw: String) {
        val cmd = raw.trim().replace(Regex("\\s+"), " ")
        if (cmd.isEmpty() || running || installing != null) return
        val d = LinuxRules.decide(cmd)
        if (d.blocked) { append("✖ Blocked by the owner's Linux rules: ${d.reason}"); return }
        remember(cmd)
        tab = TAB_CONSOLE
        running = true
        statusLine = "● starting…"
        job?.cancel()
        job = scope.launch {
            stream(cmd)
            running = false
            job = null
        }
    }

    /** Stops the running command (kills the real process in Termux too). */
    fun stop() {
        val j = cur
        job?.cancel()
        job = null
        running = false
        installing = null
        if (statusLine.startsWith("●")) statusLine = "■ stopped"
        if (j != null) scope.launch(Dispatchers.IO) { j.stop() }
    }

    /** One command: start, then poll the bridge every 0.7 s, streaming new lines. Returns the exit code. */
    private suspend fun stream(cmd: String): Int? {
        val j = TermuxJob(cmd)
        cur = j
        append("$ $cmd")
        val t0 = System.currentTimeMillis()
        try {
            withContext(Dispatchers.IO) { j.start() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            cur = null
            val m = e.message ?: "the Linux didn't answer"
            append("✖ $m")
            statusLine = "✖ $m"
            return null
        }
        while (true) {
            currentCoroutineContext().ensureActive()
            delay(700)
            val still = try {
                withContext(Dispatchers.IO) { j.poll { ls -> ls.forEach { append(it) } } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val m = e.message ?: "lost the Linux"
                append("✖ $m"); statusLine = "✖ $m"; cur = null; return null
            }
            if (!still) break
            val secs = ((System.currentTimeMillis() - t0) / 1000L).toString()
            statusLine = "● running ${secs} s · ${cmd.take(48)}"
            if (System.currentTimeMillis() - t0 > MAX_MS) {
                withContext(Dispatchers.IO) { j.stop() }
                append("… stopped: 15 minute limit")
                statusLine = "■ stopped at the 15 minute limit"
                cur = null
                return null
            }
        }
        cur = null
        val e = j.exit
        val s = "%.1f".format((System.currentTimeMillis() - t0) / 1000.0)
        val line = when (e) {
            0 -> "✓ done · $s s"
            null -> "■ stopped"
            else -> "✖ exit $e · $s s"
        }
        append(line)
        statusLine = line
        return e
    }

    // ------------------------------------------------------------------ search the web

    /** Search box: built-in matches instantly, then web pages (any site) become Install / Run cards. */
    fun find(qRaw: String) {
        val q = qRaw.trim()
        if (q.isEmpty() || searching) return
        results.clear()
        searchNote = ""
        tab = TAB_SEARCH
        TermuxTools.searchCatalog(q).forEach { results.add(it) }
        val isUrl = q.startsWith("http://") || q.startsWith("https://")
        searching = true
        scope.launch {
            var added = 0
            try {
                val urls: List<String> = if (isUrl) {
                    searchNote = "Reading the page…"
                    listOf(q)
                } else {
                    val hits = WebSearch.search("$q termux commands").filter { s ->
                        val h = TermuxTools.host(s.url)
                        s.url.startsWith("http") && h != "tavily.com" && !h.endsWith("wikipedia.org") && h != "duckduckgo.com"
                    }.take(4)
                    if (hits.isEmpty()) searchNote = "Nothing found on the web — try other words, or paste a link."
                    hits.map { it.url }
                }
                val pages = coroutineScope { urls.map { u -> async(Dispatchers.IO) { fetchGuide(u) } }.awaitAll().filterNotNull() }
                for (g in pages) {
                    if (results.any { it.title == g.title && it.url == g.url } || added >= 6) continue
                    results.add(g)
                    added++
                    if (!isUrl) searchNote = "Found ${results.size} guides…"
                }
                if (!isUrl && added == 0 && searchNote.isBlank()) searchNote = "No ready-made commands on those pages — try other words or paste a link."
            } catch (e: Exception) {
                searchNote = "Web search failed (${e.message ?: "offline"}) — the built-in tools below still work."
            }
            searching = false
        }
    }

    /** Fetches one page and pulls the commands out (HTML, or the free r.jina.ai reader for JavaScript pages). */
    private fun fetchGuide(url: String): Guide? {
        val u = url.trim().trimEnd('/')
        val r = runCatching {
            Net.request(u, headers = mapOf("User-Agent" to UA, "Accept" to "text/html,application/xhtml+xml,*/*"), timeoutMs = 25_000, maxBytes = 1_500_000)
        }.getOrNull() ?: return null
        if (r.ok) {
            val body = r.body
            if (body != null) {
                val g = if (body.trimStart().startsWith("<")) TermuxTools.fromHtml(body, u) else TermuxTools.fromText(body, u)
                if (g != null) return g
            }
        }
        val j = runCatching { Net.request("https://r.jina.ai/$u", headers = mapOf("Accept" to "text/plain"), timeoutMs = 25_000, maxBytes = 1_200_000) }.getOrNull() ?: return null
        return if (j.ok) TermuxTools.fromText(j.body ?: "", u) else null
    }

    // ------------------------------------------------------------------ install from a card

    /** Installs a guide: every step runs in order, streamed; stops at the first failure. */
    fun install(g: Guide) {
        if (running || installing != null || g.steps.isEmpty()) return
        tab = TAB_CONSOLE
        installing = g.title
        installStep = 0
        val n = g.steps.size
        append("📦 ${g.emoji} ${g.title} — $n step${if (n == 1) "" else "s"}${if (g.source.isNotBlank() && g.source != "web") " · ${g.source}" else ""}")
        job?.cancel()
        job = scope.launch {
            var exit: Int? = 0
            for ((i, step) in g.steps.withIndex()) {
                ensureActive()
                val d = LinuxRules.decide(step)
                if (d.blocked) { append("✖ Step ${i + 1} is blocked by the owner's rules: ${d.reason}"); exit = null; break }
                installStep = i + 1
                installNote = "Step ${i + 1}/$n · ${step.take(70)}"
                exit = stream(step)
                if (exit != 0) break
                delay(300)
            }
            installing = null
            installNote = when {
                exit == null -> "stopped"
                exit == 0 && g.usage != null -> "Installed ✓ — tap Run to start ${g.usage}"
                exit == 0 -> "Installed ✓"
                else -> "Step failed — ask MAGIN X for another way"
            }
            if (exit == 0 && g.usage != null) append("✅ Installed. Run it with: ${g.usage}")
            job = null
        }
    }

    /** A failed run or install: MAGIN X searches the web for another way (goes to the chat, answer comes back there). */
    fun askFix() {
        val cmd = history.firstOrNull() ?: return
        val tail = lines.takeLast(12).joinToString("\n").take(900)
        vm.send(
            "/web This failed in my Termux Linux:\n\$ $cmd\n\n```\n$tail\n```\n" +
                "Say why it failed in one line, then give ONE alternative that works on Android Termux — a single command I can run."
        )
        vm.toast = "MAGIN X is finding another way — open the chat to see it"
    }

    // ------------------------------------------------------------------ phone control (adb over wireless debugging)

    var phoneStatus by mutableStateOf("")
    var adbOk by mutableStateOf(false)
    var kbOk by mutableStateOf(false)
    /** adb connected and the agent server connected: the AI can see and act on the phone. */
    var phoneReady by mutableStateOf(false)
    var phonePort by mutableStateOf("")
    var pairPort by mutableStateOf("")
    var pairCode by mutableStateOf("")
    var phoneBusy by mutableStateOf(false)
    /** The in-app Agent Service (fast path): Android's accessibility toggle, checked on the spot. */
    var agentOn by mutableStateOf(false)
    /** Speed Lab output: the same ops timed on every path (adb vs the Agent Service). */
    var speedResult by mutableStateOf("")
    var speedBusy by mutableStateOf(false)

    private fun phoneSet(s: String) { phoneStatus = s }

    /** Quick status: adb connected? helper keyboard installed? */
    fun phoneCheck() {
        if (phoneBusy) return
        agentOn = com.absolute.maginx.agent.AgentService.live != null
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val l = Linux.ensure()
                    val d = Linux.call("/run", mapOf("cmd" to "adb devices", "timeout" to 15), timeoutMs = 25_000, l = l)
                    adbOk = PhoneSetup.devices(d.str("stdout").orEmpty()) > 0
                    val ime = Linux.call("/run", mapOf("cmd" to "ime list -s", "timeout" to 15), timeoutMs = 25_000, l = l)
                    kbOk = PhoneSetup.hasKeyboard(ime.str("stdout").orEmpty())
                    // The toggle flipped off again (ROM dropped the service after an update/close)? With adb up,
                    // quietly re-enable the service AND clear the restriction, so it sticks.
                    if (adbOk && !agentOn) runCatching {
                        Linux.call("/run", mapOf("cmd" to PhoneSetup.agentHealScript(), "timeout" to 20), timeoutMs = 30_000, l = l)
                    }
                    phoneReady = adbOk
                    phoneSet(
                        when {
                            adbOk && agentOn -> "Connected · fast agent ON · tell MAGIN X a task in the chat"
                            adbOk && kbOk -> "Connected · typing ready · enable the Agent Service below for full speed"
                            adbOk -> "Connected · install the typing keyboard for full control"
                            else -> "Not connected — install, pair and connect below"
                        }
                    )
                } catch (e: Exception) {
                    adbOk = false
                    phoneReady = false
                    phoneSet("Needs the Linux running (${(e.message ?: "no connection").take(50)})")
                }
            }
        }
    }

    /** The Agent Service toggle flipped off again (Android re-locks it after every app update): clear the
     * restricted-settings flag over the adb link, so the toggle sticks — the ashell command, in-app. */
    fun phoneAgentFix() {
        if (phoneBusy || speedBusy) return
        tab = TAB_CONSOLE
        append("$ ${PhoneSetup.restrictFixScript()}")
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val l = Linux.ensure()
                    val d = Linux.call("/run", mapOf("cmd" to "adb devices", "timeout" to 15), timeoutMs = 25_000, l = l)
                    if (PhoneSetup.devices(d.str("stdout").orEmpty()) == 0) {
                        append("✖ adb isn't connected — tap Connect first (the fix rides the wireless-debugging link)")
                    } else {
                        val fix = Linux.call("/run", mapOf("cmd" to PhoneSetup.agentHealScript(), "timeout" to 20), timeoutMs = 30_000, l = l)
                        val out = fix.str("stdout").orEmpty()
                        append(out.take(600).ifBlank { "(no output)" })
                        val restriction = PhoneSetup.restrictOk(out)
                        val service = PhoneSetup.a11yOk(out)
                        when {
                            restriction && service -> {
                                append("✓ healed — the Agent Service is enabled and the restriction cleared (flip it once if the toggle still shows off)")
                                vm.toast = "Fast lane healed"
                            }
                            restriction -> {
                                append("✓ restriction cleared — flip the Agent Service toggle now (it stays on)")
                                vm.toast = "Cleared — now flip the toggle"
                            }
                            else -> append("⚠ Android refused (output above). Last resort: install any MAGIN X build with adb install — that clears it for good.")
                        }
                    }
                } catch (e: Exception) {
                    append("✖ ${(e.message ?: "failed").take(120)}")
                }
            }
            agentOn = com.absolute.maginx.agent.AgentService.live != null
        }
    }

    /** Speed Lab: the SAME operations timed on every path (no side effects), straight into the console. */
    fun phoneSpeedTest() {
        if (speedBusy || phoneBusy) return
        tab = TAB_CONSOLE
        speedBusy = true
        speedResult = ""
        append("$ python ~/.maginx/phone-mcp.py --bench")
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val r = Linux.call("/run", mapOf("cmd" to "python ~/.maginx/phone-mcp.py --bench", "timeout" to 60), timeoutMs = 90_000)
                    val out = r.str("stdout").orEmpty().trim()
                    speedResult = out.ifBlank { "(no output — run Install everything + Connect first)" }
                    append(speedResult.take(900))
                } catch (e: Exception) {
                    speedResult = "✖ Speed test failed: ${(e.message ?: "").take(120)}"
                    append(speedResult)
                }
            }
            speedBusy = false
            agentOn = com.absolute.maginx.agent.AgentService.live != null
        }
    }

    /** One-tap setup: adb + python in Termux, the agent server written, keyboard APK after. */
    fun phoneInstallAll() {
        if (running || installing != null || phoneBusy) return
        tab = TAB_CONSOLE
        installing = "Phone control"
        phoneBusy = true
        append("📱 Phone control — installing adb, python and the agent server")
        job?.cancel()
        job = scope.launch {
            var exit = stream("pkg install -y python android-tools")
            if (exit == 0) {
                try {
                    withContext(Dispatchers.IO) {
                        Linux.call("/write", mapOf("path" to PhoneSetup.SERVER_PATH, "content" to vm.phoneServerAsset()), timeoutMs = 40_000)
                    }
                    append("✓ agent server written to ~/.maginx/phone-mcp.py")
                } catch (e: Exception) {
                    append("✖ ${e.message}")
                    exit = null
                }
            }
            installing = null
            phoneBusy = false
            installNote = if (exit == 0) "Next: Developer options → Wireless debugging → Pair device with pairing code"
                else if (exit == null) "stopped" else "The adb install failed — ask MAGIN X for another way"
            phoneCheck()
            job = null
        }
    }

    /** Pairs once, with the code from Developer options → Wireless debugging → "Pair device with pairing code". */
    fun phonePair() {
        val port = PhoneSetup.cleanPort(pairPort)
        val code = pairCode.trim().replace(" ", "")
        if (running || installing != null || phoneBusy) return
        if (port.length < 4 || code.length < 6) {
            tab = TAB_CONSOLE
            append("✖ Pairing needs the pairing port AND the 6-digit code from \"Pair device with pairing code\"")
            return
        }
        tab = TAB_CONSOLE
        phoneBusy = true
        statusLine = "● pairing…"
        job?.cancel()
        job = scope.launch {
            try {
                val o = withContext(Dispatchers.IO) {
                    Linux.call("/run", mapOf("cmd" to PhoneSetup.pairScript(port, code), "timeout" to 20), timeoutMs = 30_000)
                }
                val out = o.str("stdout").orEmpty()
                val good = PhoneSetup.pairOk(out)
                append(if (good) "✓ paired — now tap Connect" else out.ifBlank { "Pairing didn't succeed — check the code and port, try again" })
                statusLine = if (good) "✓ paired" else "✖ pairing failed"
            } catch (e: Exception) {
                append("✖ ${e.message}")
                statusLine = "✖ pairing failed"
            }
            phoneBusy = false
            phoneCheck()
            job = null
        }
    }

    /** Connects to the phone, switches the typing keyboard on and starts the agent server (the AI's tools). */
    fun phoneConnect() {
        val port = PhoneSetup.cleanPort(phonePort)
        if (running || installing != null || phoneBusy) return
        if (port.length < 4) {
            tab = TAB_CONSOLE
            append("✖ Type the MAIN port from Developer options → Wireless debugging (e.g. 43517), not the pairing port")
            return
        }
        tab = TAB_CONSOLE
        phoneBusy = true
        statusLine = "● connecting…"
        job?.cancel()
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    Linux.call("/write", mapOf("path" to PhoneSetup.PORT_FILE, "content" to PhoneSetup.confJson(port.toInt(), vm.agentKey())), timeoutMs = 30_000)
                    val c = Linux.call("/run", mapOf("cmd" to PhoneSetup.connectScript(port), "timeout" to 20), timeoutMs = 30_000)
                    val out = c.str("stdout").orEmpty()
                    append("$ adb connect 127.0.0.1:$port")
                    append(out.ifBlank { "(no output)" })
                    if (PhoneSetup.connectOk(out)) {
                        // The Agent Service toggle "keeps turning off" while Android's restricted-settings flag is
                        // denied (every in-app update re-locks it). adb (shell uid) may clear it — do it now, so the
                        // toggle sticks without any ashell.
                        runCatching {
                            val fix = Linux.call("/run", mapOf("cmd" to PhoneSetup.agentHealScript(), "timeout" to 20), timeoutMs = 30_000)
                            val out = fix.str("stdout").orEmpty()
                            append(if (PhoneSetup.restrictOk(out) && PhoneSetup.a11yOk(out))
                                "✓ fast lane healed — restriction cleared and the Agent Service is enabled (it sticks now)"
                            else "⚠ couldn't fully heal the fast lane (Android refused part of it) — tap \"Fix: keep the toggle on\" for details")
                        }
                        val ime = Linux.call("/run", mapOf("cmd" to PhoneSetup.enableKeyboardScript(), "timeout" to 20), timeoutMs = 30_000)
                        kbOk = ime.str("stdout").orEmpty().contains("MX_KB_ON")
                        if (!kbOk) append("⚠ the typing keyboard isn't on yet — tap \"Install typing keyboard\", then Connect again")
                        Linux.call("/mcp/start", mapOf("name" to PhoneSetup.MCP_NAME, "command" to PhoneSetup.SERVER_CMD), timeoutMs = 40_000)
                        append("✓ agent server started — connecting it to MAGIN X…")
                        val msg = vm.addLinuxMcp(PhoneSetup.MCP_NAME, PhoneSetup.SERVER_CMD)
                        append(msg.take(220))
                        adbOk = true
                        phoneReady = true
                        statusLine = "✓ phone connected — tell MAGIN X a task in the chat"
                    } else {
                        statusLine = "✖ couldn't connect — check the port"
                        append("tip: the port changes whenever wireless debugging turns off — copy the current one")
                    }
                }
            } catch (e: Exception) {
                append("✖ ${e.message}")
                statusLine = "✖ ${(e.message ?: "connect failed").take(60)}"
            }
            phoneBusy = false
            phoneCheck()
            job = null
        }
    }

    /** Downloads ADBKeyBoard (free, open source) and opens Android's installer — one tap. */
    fun phoneInstallKeyboard() {
        if (running || installing != null || phoneBusy) return
        tab = TAB_CONSOLE
        phoneBusy = true
        statusLine = "● downloading the typing keyboard…"
        append("⌨ downloading ADBKeyBoard (free, open source)…")
        job?.cancel()
        job = scope.launch {
            try {
                val f = withContext(Dispatchers.IO) { vm.keyboardApkDownload() }
                vm.installApk(f)
                append("📲 Android is opening the installer — tap Install, then Connect again")
                statusLine = "✓ keyboard downloaded"
                installNote = "After installing, tap Connect (it switches the keyboard on)"
            } catch (e: Exception) {
                append("✖ ${e.message}")
                statusLine = "✖ keyboard download failed"
            }
            phoneBusy = false
            phoneCheck()
            job = null
        }
    }

    /** The big red brake: stops the agent server and disconnects adb — nothing controls the phone after this. */
    fun phoneStop() {
        job?.cancel()
        job = null
        running = false
        installing = null
        cur = null
        statusLine = "■ phone control stopped"
        append("■ STOP — stopping the agent server and disconnecting adb")
        phoneReady = false
        adbOk = false
        scope.launch(Dispatchers.IO) {
            runCatching {
                Linux.call("/run", mapOf("cmd" to "pkill -f 'phone-mcp[.]py'; adb disconnect", "timeout" to 15), timeoutMs = 25_000)
            }
        }
    }
}
