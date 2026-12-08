package com.absolute.maginx.termux

/**
 * The /termux console's brains (pure Kotlin, unit-tested): the built-in catalog of AI CLIs, Termux packages and
 * monitors, plus the extractor that turns any web page (a tools.termuxcommands.com guide, a GitHub README, any
 * tutorial) into a [Guide] with ready install steps. The console shows the description, the user picks, MAGIN X
 * runs the commands — streaming.
 */
data class Guide(
    val title: String,
    val description: String,
    val url: String,
    /** Commands to run in order (install steps). */
    val steps: List<String>,
    /** The command to run once it's installed (btm, nmap, npm run dev…). */
    val usage: String? = null,
    /** Where it came from ("tools.termuxcommands.com", "built into MAGIN X"). */
    val source: String,
    val emoji: String = "🧰"
)

object TermuxTools {
    const val SITE = "https://tools.termuxcommands.com"

    // ------------------------------------------------------------------ terminal visuals for chat

    /** Programs that draw a full-screen TUI: their raw capture is control-code soup in the chat. */
    private val TUI = setOf("htop", "top", "btop", "atop", "btm", "glances", "vim", "vi", "nvim", "nano", "less", "more", "watch", "iftop", "nethogs", "jnethack")
    private val MONITORS_CMD = setOf("htop", "top", "btop", "atop", "btm", "glances")

    private fun firstWord(cmd: String): String =
        cmd.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.trimStart('.', '/')?.substringBefore('.').orEmpty()

    /** True when [cmd] launches a full-screen program (htop, vim, less...). */
    fun isTui(cmd: String): Boolean = firstWord(cmd) in TUI

    /** True when [cmd] is a live system resource monitor (htop, top, btop, atop). */
    fun isMonitor(cmd: String): Boolean = firstWord(cmd) in MONITORS_CMD

    /** Safely quotes a path or token for POSIX sh/bash. */
    fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /**
     * Makes a catalog/guide install step resilient when re-run:
     *  - `git clone <url> [dir]` pulls instead of failing with exit 128 when `<dir>` is already cloned.
     */
    fun prepareStep(step: String): String {
        val trimmed = step.trim()
        val m = Regex("^git\\s+clone\\s+(?:--depth[= ]\\d+\\s+)?(https?://\\S+?)(?:\\.git)?(?:\\s+([A-Za-z0-9._-]+))?$").find(trimmed)
        if (m != null) {
            val url = m.groupValues[1]
            val dir = m.groupValues[2].ifBlank { url.trimEnd('/').substringAfterLast('/').removeSuffix(".git") }
            if (dir.isNotBlank() && !dir.contains('/')) {
                return "if [ -d \"$dir/.git\" ]; then echo \"↻ $dir already cloned — updating…\"; (cd \"$dir\" && git pull --ff-only || true); " +
                    "elif [ -d \"$dir\" ]; then echo \"↻ using existing folder $dir\"; " +
                    "else $trimmed; fi"
            }
        }
        return trimmed
    }

    /** Extracts a trailing or standalone `cd <dir>` target from [step] so multi-step installs keep working dir. */
    fun stepChdir(step: String, currentDir: String?): String? {
        val m = Regex("(?:^|&&|;)\\s*cd\\s+([A-Za-z0-9._/-]+)\\s*(?:$|&&|;)").find(step) ?: return currentDir
        val target = m.groupValues[1].trim()
        if (target.isEmpty() || target == ".") return currentDir
        if (target.startsWith("/") || target.startsWith("~")) return target
        return if (currentDir.isNullOrBlank()) target else "${currentDir.trimEnd('/')}/$target"
    }

    // ------------------------------------------------------------------ 2D VT100/ANSI screen emulator (for graphical Termux UI)

    data class Cell(val ch: Char = ' ', val fg: Int = 0, val bg: Int = 0, val bold: Boolean = false)

    private val ANSI16 = intArrayOf(
        0xFF1E222A.toInt(), 0xFFFF6B6B.toInt(), 0xFF5AF78E.toInt(), 0xFFF3F99D.toInt(),
        0xFF6C9EF8.toInt(), 0xFFFF7AC6.toInt(), 0xFF5AC8FA.toInt(), 0xFFE6EDF3.toInt(),
        0xFF6E7681.toInt(), 0xFFFF7B72.toInt(), 0xFF7EE787.toInt(), 0xFFFFEA7F.toInt(),
        0xFF79C0FF.toInt(), 0xFFD2A8FF.toInt(), 0xFF76E4EA.toInt(), 0xFFFFFFFF.toInt()
    )

    fun xtermColor(idx: Int): Int {
        if (idx in 0..15) return ANSI16[idx]
        if (idx in 16..231) {
            val v = idx - 16
            val levels = intArrayOf(0, 95, 135, 175, 215, 255)
            val r = levels[(v / 36) % 6]
            val g = levels[(v / 6) % 6]
            val b = levels[v % 6]
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        if (idx in 232..255) {
            val gray = 8 + (idx - 232) * 10
            return (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
        }
        return 0
    }

    /**
     * Pure-Kotlin 2D terminal screen (VT100 / xterm subset): cursor jumps, erase-in-line/display, alternate
     * screen buffer (`?1049h`), scrollback, and 16/256/truecolor SGR foreground + background + reverse video.
     */
    class VtScreen(colsInit: Int = 80, rowsInit: Int = 26) {
        var cols: Int = colsInit.coerceIn(20, 220)
            private set
        var rows: Int = rowsInit.coerceIn(8, 100)
            private set

        private var mainGrid = Array(rows) { Array(cols) { Cell() } }
        private var altGrid = Array(rows) { Array(cols) { Cell() } }
        private var onAlt = false
        private val scrollback = ArrayDeque<Array<Cell>>()
        var cx = 0
            private set
        var cy = 0
            private set
        var cursorVisible = true
            private set
        var lastExitCode = 0
            private set
        private var scrollTop = 0
        private var scrollBot = rows - 1
        private var savedX = 0
        private var savedY = 0
        private var fg = 0
        private var bg = 0
        private var bold = false
        private var reverse = false
        private var carry = ""

        private val grid: Array<Array<Cell>> get() = if (onAlt) altGrid else mainGrid

        @Synchronized
        fun clearExitError() {
            lastExitCode = 0
        }

        @Synchronized
        fun reset(newCols: Int = cols, newRows: Int = rows) {
            cols = newCols.coerceIn(20, 220)
            rows = newRows.coerceIn(8, 100)
            mainGrid = Array(rows) { Array(cols) { Cell() } }
            altGrid = Array(rows) { Array(cols) { Cell() } }
            onAlt = false
            scrollback.clear()
            cx = 0; cy = 0; savedX = 0; savedY = 0
            cursorVisible = true
            lastExitCode = 0
            scrollTop = 0; scrollBot = rows - 1
            fg = 0; bg = 0; bold = false; reverse = false; carry = ""
        }

        private fun currentBlank(): Cell {
            val effBg = if (reverse) (if (fg != 0) fg else 0xFFE6EDF3.toInt()) else bg
            return Cell(' ', 0, effBg, false)
        }

        private fun scrollUp(top: Int = scrollTop, bot: Int = scrollBot) {
            val g = grid
            val t = top.coerceIn(0, rows - 1)
            val b = bot.coerceIn(t, rows - 1)
            if (!onAlt && t == 0 && b == rows - 1) {
                scrollback.addLast(g[0].copyOf())
                while (scrollback.size > 300) scrollback.removeFirst()
            }
            for (r in t until b) g[r] = g[r + 1]
            g[b] = Array(cols) { Cell() }
        }

        private fun scrollDown(top: Int = scrollTop, bot: Int = scrollBot) {
            val g = grid
            val t = top.coerceIn(0, rows - 1)
            val b = bot.coerceIn(t, rows - 1)
            for (r in b downTo t + 1) g[r] = g[r - 1]
            g[t] = Array(cols) { Cell() }
        }

        private fun putChar(ch: Char) {
            if (cx >= cols) {
                cx = 0
                if (cy == scrollBot) scrollUp()
                else if (cy < rows - 1) cy++
            }
            val effFg = if (reverse) (if (bg != 0) bg else 0xFF000000.toInt()) else fg
            val effBg = if (reverse) (if (fg != 0) fg else 0xFFE6EDF3.toInt()) else bg
            grid[cy][cx] = Cell(ch, effFg, effBg, bold)
            cx++
        }

        @Synchronized
        fun feed(chunk: String) {
            if (chunk.isEmpty()) return
            val s = carry + chunk
            carry = ""
            var i = 0
            val n = s.length
            while (i < n) {
                val c = s[i]
                when {
                    c == '\u001B' -> {
                        if (i + 1 >= n) { carry = s.substring(i); return }
                        when (s[i + 1]) {
                            '[' -> {
                                var j = i + 2
                                while (j < n && s[j].code in 0x20..0x3F) j++
                                if (j >= n) { carry = s.substring(i); return }
                                val fin = s[j]
                                val params = s.substring(i + 2, j)
                                handleCsi(params, fin)
                                i = j + 1
                            }
                            ']' -> {
                                var j = i + 2
                                var closed = false
                                var endIdx = i + 2
                                while (j < n) {
                                    if (s[j] == '\u0007') { endIdx = j; j++; closed = true; break }
                                    if (s[j] == '\u001B' && j + 1 < n && s[j + 1] == '\\') { endIdx = j; j += 2; closed = true; break }
                                    j++
                                }
                                if (!closed) { carry = s.substring(i); return }
                                val osc = s.substring(i + 2, endIdx)
                                if (osc.startsWith("777;mx_exit;")) {
                                    lastExitCode = osc.removePrefix("777;mx_exit;").trim().toIntOrNull() ?: 0
                                }
                                i = j
                            }
                            '(', ')', '*', '+' -> {
                                if (i + 2 >= n) { carry = s.substring(i); return }
                                i += 3
                            }
                            '7' -> { savedX = cx; savedY = cy; i += 2 }
                            '8' -> { cx = savedX.coerceIn(0, cols - 1); cy = savedY.coerceIn(0, rows - 1); i += 2 }
                            'c' -> { reset(cols, rows); i += 2 }
                            'M' -> {
                                if (cy == scrollTop) scrollDown()
                                else if (cy > 0) cy--
                                i += 2
                            }
                            else -> i += 2
                        }
                    }
                    c == '\r' -> { cx = 0; i++ }
                    c == '\n' -> {
                        if (cy == scrollBot) scrollUp()
                        else if (cy < rows - 1) cy++
                        i++
                    }
                    c == '\b' -> { if (cx > 0) cx--; i++ }
                    c == '\t' -> {
                        val next = ((cx / 8) + 1) * 8
                        while (cx < minOf(next, cols)) putChar(' ')
                        i++
                    }
                    c >= ' ' -> { putChar(c); i++ }
                    else -> i++
                }
            }
        }

        private fun handleCsi(rawParams: String, fin: Char) {
            val priv = rawParams.startsWith("?")
            val clean = if (priv) rawParams.drop(1) else rawParams
            val nums = if (clean.isEmpty()) emptyList() else clean.split(';').map { it.toIntOrNull() ?: 0 }
            fun p(idx: Int, def: Int) = nums.getOrNull(idx)?.takeIf { it > 0 } ?: def
            val g = grid
            if (priv) {
                for (mode in nums) {
                    if (fin == 'h' && (mode == 1049 || mode == 47 || mode == 1047)) {
                        savedX = cx; savedY = cy
                        altGrid = Array(rows) { Array(cols) { Cell() } }
                        onAlt = true; cx = 0; cy = 0; scrollTop = 0; scrollBot = rows - 1
                    } else if (fin == 'l' && (mode == 1049 || mode == 47 || mode == 1047)) {
                        onAlt = false; scrollTop = 0; scrollBot = rows - 1
                        cx = savedX.coerceIn(0, cols - 1); cy = savedY.coerceIn(0, rows - 1)
                    } else if (mode == 25) {
                        cursorVisible = (fin == 'h')
                    }
                }
                return
            }
            when (fin) {
                'A' -> cy = (cy - p(0, 1)).coerceAtLeast(0)
                'B' -> cy = (cy + p(0, 1)).coerceAtMost(rows - 1)
                'C' -> cx = (cx + p(0, 1)).coerceAtMost(cols - 1)
                'D' -> cx = (cx - p(0, 1)).coerceAtLeast(0)
                'E' -> { cy = (cy + p(0, 1)).coerceAtMost(rows - 1); cx = 0 }
                'F' -> { cy = (cy - p(0, 1)).coerceAtLeast(0); cx = 0 }
                'G', '`' -> cx = (p(0, 1) - 1).coerceIn(0, cols - 1)
                'd' -> cy = (p(0, 1) - 1).coerceIn(0, rows - 1)
                'H', 'f' -> {
                    cy = (p(0, 1) - 1).coerceIn(0, rows - 1)
                    cx = (p(1, 1) - 1).coerceIn(0, cols - 1)
                }
                'J' -> {
                    val mode = nums.firstOrNull() ?: 0
                    val blank = currentBlank()
                    when (mode) {
                        0 -> {
                            for (x in cx.coerceIn(0, cols - 1) until cols) g[cy][x] = blank
                            for (y in cy + 1 until rows) for (x in 0 until cols) g[y][x] = blank
                        }
                        1 -> {
                            for (y in 0 until cy) for (x in 0 until cols) g[y][x] = blank
                            for (x in 0..cx.coerceIn(0, cols - 1)) g[cy][x] = blank
                        }
                        2, 3 -> {
                            for (y in 0 until rows) for (x in 0 until cols) g[y][x] = blank
                            if (mode == 3) scrollback.clear()
                        }
                    }
                }
                'K' -> {
                    val mode = nums.firstOrNull() ?: 0
                    val blank = currentBlank()
                    val row = g[cy.coerceIn(0, rows - 1)]
                    when (mode) {
                        0 -> for (x in cx.coerceIn(0, cols - 1) until cols) row[x] = blank
                        1 -> for (x in 0..cx.coerceIn(0, cols - 1)) row[x] = blank
                        2 -> for (x in 0 until cols) row[x] = blank
                    }
                }
                'X' -> {
                    val count = p(0, 1)
                    val blank = currentBlank()
                    val row = g[cy.coerceIn(0, rows - 1)]
                    for (x in cx until minOf(cols, cx + count)) row[x] = blank
                }
                'P' -> {
                    val count = p(0, 1)
                    val blank = currentBlank()
                    val row = g[cy.coerceIn(0, rows - 1)]
                    val start = cx.coerceIn(0, cols - 1)
                    for (x in start until cols) {
                        row[x] = if (x + count < cols) row[x + count] else blank
                    }
                }
                '@' -> {
                    val count = p(0, 1)
                    val blank = currentBlank()
                    val row = g[cy.coerceIn(0, rows - 1)]
                    val start = cx.coerceIn(0, cols - 1)
                    for (x in cols - 1 downTo start) {
                        row[x] = if (x - count >= start) row[x - count] else blank
                    }
                }
                'L' -> {
                    val count = p(0, 1)
                    if (cy in scrollTop..scrollBot) repeat(count.coerceAtMost(rows)) { scrollDown(cy, scrollBot) }
                }
                'M' -> {
                    val count = p(0, 1)
                    if (cy in scrollTop..scrollBot) repeat(count.coerceAtMost(rows)) { scrollUp(cy, scrollBot) }
                }
                'r' -> {
                    val top = (p(0, 1) - 1).coerceIn(0, rows - 1)
                    val bot = (p(1, rows) - 1).coerceIn(top, rows - 1)
                    scrollTop = top; scrollBot = bot
                    cx = 0; cy = top
                }
                's' -> { savedX = cx; savedY = cy }
                'u' -> { cx = savedX.coerceIn(0, cols - 1); cy = savedY.coerceIn(0, rows - 1) }
                'm' -> applySgr(if (nums.isEmpty()) listOf(0) else nums)
            }
        }

        private fun applySgr(codes: List<Int>) {
            var k = 0
            while (k < codes.size) {
                when (val cd = codes[k]) {
                    0 -> { fg = 0; bg = 0; bold = false; reverse = false }
                    1 -> bold = true
                    22 -> bold = false
                    7 -> reverse = true
                    27 -> reverse = false
                    39 -> fg = 0
                    49 -> bg = 0
                    in 30..37 -> fg = ANSI16[cd - 30 + if (bold) 8 else 0]
                    in 90..97 -> fg = ANSI16[cd - 90 + 8]
                    in 40..47 -> bg = ANSI16[cd - 40]
                    in 100..107 -> bg = ANSI16[cd - 100 + 8]
                    38, 48 -> {
                        val isFg = cd == 38
                        val mode = codes.getOrNull(k + 1) ?: 0
                        if (mode == 5 && k + 2 < codes.size) {
                            val col = xtermColor(codes[k + 2])
                            if (isFg) fg = col else bg = col
                            k += 2
                        } else if (mode == 2 && k + 4 < codes.size) {
                            val r = codes[k + 2].coerceIn(0, 255)
                            val g = codes[k + 3].coerceIn(0, 255)
                            val b = codes[k + 4].coerceIn(0, 255)
                            val col = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            if (isFg) fg = col else bg = col
                            k += 4
                        }
                    }
                }
                k++
            }
        }

        /** Snapshot of visible lines (includes scrollback when on main screen, with optional solid block cursor). */
        @Synchronized
        fun snapshot(includeScrollback: Boolean = true, renderCursor: Boolean = false): List<List<Cell>> {
            val out = ArrayList<List<Cell>>(rows + if (includeScrollback && !onAlt) scrollback.size else 0)
            if (includeScrollback && !onAlt) {
                for (r in scrollback) out.add(r.toList())
            }
            val g = grid
            var lastNonBlank = -1
            for (y in g.indices) {
                if (g[y].any { it.ch != ' ' || it.bg != 0 } || y == cy) lastNonBlank = y
            }
            val limit = if (onAlt) rows - 1 else maxOf(lastNonBlank, cy).coerceAtLeast(0)
            val showCur = renderCursor && cursorVisible
            val curX = cx.coerceIn(0, cols - 1)
            val curY = cy.coerceIn(0, rows - 1)
            for (y in 0..limit.coerceAtMost(rows - 1)) {
                if (showCur && y == curY) {
                    val copy = g[y].copyOf()
                    val orig = copy[curX]
                    copy[curX] = Cell(orig.ch, 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), true)
                    out.add(copy.toList())
                } else {
                    out.add(g[y].toList())
                }
            }
            return out
        }

        @Synchronized
        fun plainText(): String = snapshot(includeScrollback = !onAlt).joinToString("\n") { row ->
            row.map { it.ch }.joinToString("").trimEnd()
        }.trimEnd()
    }

    /**
     * Keeps the COLORS of a terminal capture and drops the screen-control noise (cursor moves, private
     * modes, window titles, charset switches). SGR (color) sequences are preserved so the chat's terminal
     * block can render them - that is the MAGIN X look: the command output colored like Termux itself.
     */
    fun cleanTerminal(raw: String): String {
        if (!raw.contains('\u001B')) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        val n = raw.length
        while (i < n) {
            val c = raw[i]
            if (c != '\u001B') {
                if (c >= ' ' || c == '\n' || c == '\t') sb.append(c)
                i++
                continue
            }
            if (i + 1 >= n) break
            when (raw[i + 1]) {
                '[' -> {
                    var j = i + 2
                    while (j < n && (raw[j] in '0'..'9' || raw[j] == ';' || raw[j] == '?' || raw[j] == ':' || raw[j] == ' ' || raw[j] == '!' || raw[j] == '$' || raw[j] == '"' || raw[j] == '\'')) j++
                    if (j < n) {
                        if (raw[j] == 'm') sb.append('\u001B').append('[').append(raw, i + 2, j + 1)
                        i = j + 1
                    } else i = n
                }
                ']' -> {
                    var j = i + 2
                    while (j < n && raw[j] != '\u0007') {
                        if (raw[j] == '\u001B' && j + 1 < n && raw[j + 1] == '\\') { j++; break }
                        j++
                    }
                    i = if (j < n) j + 1 else n
                }
                '(', ')', '#' -> i += 3
                else -> i += 2
            }
        }
        return sb.toString()
    }

    /** Strips all ANSI/OSC terminal escape sequences for plain-text copy or AI diagnosis prompts. */
    fun stripAnsi(raw: String): String =
        cleanTerminal(raw).replace(Regex("\u001B\\[[0-9;]*m"), "")

    // ------------------------------------------------------------------ built-in catalog

    const val AI_CLIS = "AI coding agents"
    const val PACKAGES = "Termux packages"
    const val MONITORS = "Monitors & system info"

    data class Item(
        val id: String, val emoji: String, val name: String, val category: String,
        val desc: String, val install: List<String>, val usage: String? = null
    )

    val catalog: List<Item> = listOf(
        // ---- AI CLIs (the "any AI plus termux plugins" section)
        Item("claude-code", "🤖", "Claude Code", AI_CLIS, "Anthropic's AI coding agent in your terminal. Needs Node 18+ (installed for you) and your Claude account.",
            listOf("pkg install -y nodejs-lts", "npm install -g @anthropic-ai/claude-code"), "claude"),
        Item("codex", "🧠", "OpenAI Codex CLI", AI_CLIS, "OpenAI's coding agent for the terminal. Needs Node 22+ and your ChatGPT account.",
            listOf("pkg install -y nodejs-lts", "npm install -g @openai/codex"), "codex"),
        Item("gemini-cli", "✨", "Gemini CLI", AI_CLIS, "Google's open-source AI agent for the terminal, with a free tier. Needs Node 20+.",
            listOf("pkg install -y nodejs-lts", "npm install -g @google/gemini-cli"), "gemini"),
        Item("aider", "🧑‍💻", "Aider", AI_CLIS, "AI pair programming inside git repos: it edits files and commits for you. Bring your own API key.",
            listOf("pkg install -y python make clang git", "pip install aider-chat"), "aider"),
        Item("freellmapi", "🛡️", "FreeLLMAPI", AI_CLIS, "Your own free OpenAI-compatible API. Dashboard localhost:5173, API localhost:3001/v1 (Node 22–24).",
            listOf(
                "pkg install -y nodejs-lts git",
                "git clone https://github.com/tashfeenahmed/freellmapi.git",
                "cd freellmapi && npm install --no-audit --no-fund"
            ), "npm run dev"),

        // ---- Termux packages
        Item("nodejs-lts", "🟢", "Node.js (LTS)", PACKAGES, "JavaScript runtime + npm. Most plugins and MCP servers need it.",
            listOf("pkg install -y nodejs-lts"), "node --version"),
        Item("python", "🐍", "Python", PACKAGES, "Python 3 with pip, venv and idle.",
            listOf("pkg install -y python"), "python --version"),
        Item("git-pkg", "🌿", "Git", PACKAGES, "Version control; also how most Termux tools get installed.",
            listOf("pkg install -y git"), "git --version"),
        Item("rust", "🦀", "Rust", PACKAGES, "Rust compiler + cargo, for building tools like Bottom.",
            listOf("pkg install -y rust"), "rustc --version"),
        Item("golang", "🐹", "Go", PACKAGES, "The Go compiler and tools.",
            listOf("pkg install -y golang"), "go version"),
        Item("nmap", "🗺️", "Nmap", PACKAGES, "The classic network scanner: hosts, ports, services.",
            listOf("pkg install -y nmap"), "nmap --version"),
        Item("openssh", "🔑", "OpenSSH", PACKAGES, "ssh client and server, scp and sftp.",
            listOf("pkg install -y openssh"), "ssh -V"),
        Item("ffmpeg", "🎬", "FFmpeg", PACKAGES, "Convert, cut and stream audio and video from the terminal.",
            listOf("pkg install -y ffmpeg"), "ffmpeg -version"),
        Item("wget", "⬇️", "Wget", PACKAGES, "Download files and mirrors over HTTP(S).",
            listOf("pkg install -y wget"), null),
        Item("nano", "📝", "Nano", PACKAGES, "The easy terminal text editor.",
            listOf("pkg install -y nano"), null),
        Item("termux-api", "📱", "Termux:API", PACKAGES, "Phone superpowers in the terminal: battery, clipboard, notifications, sensors. Also install the Termux:API app.",
            listOf("pkg install -y termux-api"), "termux-battery-status"),

        // ---- Monitors & system info
        Item("btm", "📊", "Bottom (btm)", MONITORS, "Live CPU, RAM, network, disk and processes with graphs — the fancy one.",
            listOf(
                "pkg install -y rust",
                "cargo install --locked bottom --no-default-features",
                "echo 'export PATH=\"\$HOME/.cargo/bin:\$PATH\"' >> ~/.profile"
            ), "btm"),
        Item("htop", "⛰️", "htop", MONITORS, "Interactive process viewer: what's eating CPU and RAM right now.",
            listOf("pkg install -y htop"), "htop"),
        Item("neofetch", "🖼️", "Neofetch", MONITORS, "The classic system info card with a logo.",
            listOf("pkg install -y neofetch"), "neofetch"),
        Item("fastfetch", "⚡", "Fastfetch", MONITORS, "Like Neofetch but fast and maintained.",
            listOf("pkg install -y fastfetch"), "fastfetch")
    )

    val categories: List<String> = listOf(AI_CLIS, MONITORS, PACKAGES)

    fun inCategory(category: String): List<Guide> = catalog.filter { it.category == category }.map { guideOf(it) }

    fun guideOf(i: Item) = Guide(i.name, i.desc, "", i.install, i.usage, "built into MAGIN X", i.emoji)

    private val NOISE = setOf("how", "install", "the", "in", "on", "for", "termux", "with", "a", "an", "to", "my", "use", "run")

    /** Built-in matches first (instant, offline); "" returns the featured picks. */
    fun searchCatalog(q: String): List<Guide> {
        if (q.isBlank()) return catalog.filter { it.category != PACKAGES }.map { guideOf(it) }
        val words = q.lowercase().split(Regex("[^a-z0-9.+]+")).filter { it.isNotBlank() && it !in NOISE }
        if (words.isEmpty()) return catalog.filter { it.category != PACKAGES }.map { guideOf(it) }
        return catalog.map { i ->
            val hay = (i.name + " " + i.id + " " + i.desc + " " + i.category).lowercase()
            i to words.count { w -> hay.contains(w) }
        }.filter { (_, n) -> n > 0 }.sortedByDescending { (_, n) -> n }.map { (i, _) -> guideOf(i) }
    }

    // ------------------------------------------------------------------ extraction (pure)

    private val preRx = Regex("(?is)<pre[^>]*>(.*?)</pre>")
    private val tagRx = Regex("(?s)<[^>]*>")
    private val fenceRx = Regex("(?s)```[a-zA-Z0-9+#._-]*[ \\t]*\\r?\\n(.*?)```")
    private val titleRx = Regex("(?is)<title[^>]*>(.*?)</title>")
    private val descRx = Regex("(?is)<meta[^>]+(?:name|property)=[\"'](?:description|og:description)[\"'][^>]*content=[\"']([^\"']+)")
    private val h1Rx = Regex("(?m)^#\\s+(.+)$")

    private val FIRST_WORDS = setOf(
        "apt", "apt-get", "apt-add-repository", "pkg", "dpkg", "npm", "npx", "pip", "pip3", "pipx", "python", "python3",
        "node", "git", "curl", "wget", "chmod", "chown", "cargo", "rustup", "go", "gem", "yarn", "pnpm", "bun", "bash",
        "sh", "zsh", "source", "export", "make", "cmake", "gcc", "g++", "clang", "cc", "mv", "cp", "mkdir", "rm",
        "touch", "ln", "tar", "unzip", "zip", "jq", "echo", "cd", "termux-wake-lock", "termux-setup-storage",
        "termux-reload-settings", "pkg-reconfigure", "update-alternatives", "ldd", "patchelf", "proot", "npm-init"
    )

    private val INSTALL_RX = Regex(
        "(^|[\\s;&])(install|--yes|-y([\\s;&]|$)|update|upgrade|clone|wget|chmod|export|cd([\\s;&]|$)|make([\\s;&]|$)|tar |unzip|mkdir|curl |cargo |rustup |pip[23]? |npm[ ]+(i|install|ci)|npx |dpkg|source |>>|>|https?://)",
        RegexOption.IGNORE_CASE
    )

    private val PROSE = setOf(
        "needs", "the", "this", "that", "you", "your", "note", "usage", "example", "examples", "features", "step",
        "how", "what", "when", "click", "visit", "open", "download", "enter", "after", "before", "then", "using",
        "follow", "once", "here", "now", "first", "next", "final", "last", "also", "see", "check"
    )

    /** Lines of [block] that are shell commands (drops output, prose, prompts). */
    fun commandLines(block: String): List<String> = block.lines().mapNotNull { raw ->
        var l = raw.trim().trimStart('$', '#', '>', ' ').trim()
        if (l.startsWith("sudo ")) l = l.removePrefix("sudo ").trim()
        if (l.isEmpty() || l.length > 400) return@mapNotNull null
        if (l.startsWith("http") || l.endsWith("…") || l.contains('\u0000')) return@mapNotNull null
        val first = l.substringBefore(' ').substringBefore('=').lowercase()
        if (first.isEmpty()) return@mapNotNull null
        if (first in FIRST_WORDS) return@mapNotNull l
        // Short lines inside a code block are usually the tool's run command ("btm", "nmap -sV 192.168.1.1");
        // output and prose look different (percentages, colons, full stops, long lines, sentences).
        val tokens = l.split(Regex("\\s+"))
        val toolish = tokens.size <= 3 && !l.contains('%') && !l.endsWith(":") && !l.endsWith(";") &&
            !(l.endsWith(".") && tokens.size > 1) && !first[0].isDigit() && !l.contains(" MB") &&
            first !in PROSE && !first.contains('/')
        if (toolish) l else null
    }

    /** "cd x" lines don't survive on their own (every command runs fresh): join them with the next command. */
    fun mergeCd(cmds: List<String>): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < cmds.size) {
            val c = cmds[i]
            if (c.startsWith("cd ") && i + 1 < cmds.size) { out += "$c && ${cmds[i + 1]}"; i += 2 } else { out += c; i++ }
        }
        return out
    }

    fun host(url: String): String = runCatching { java.net.URI(url).host }.getOrNull().orEmpty().removePrefix("www.")

    /** A message that asks the AI to DO something on the phone (open/check/read/tap in a real app or the screen). */
    val PHONE_ASK = Regex(
        "(?i)(open|launch|start|check|read|tap|type|go to|switch to|look at).{0,40}" +
            "(instagram|insta\\b|whatsapp|youtube|tiktok|facebook|telegram|gmail|chrome|camera|settings app|spotify|" +
            "maps|play store|google\\b|\\bdm\\b|\\bdms\\b|direct message|my phone|my screen|this phone)"
    )

    // ------------------------------------------------------------------ Direct Tasks (a real user's speed)

    /** A known phone ask compiled into ONE tool call: zero AI thinking before the phone moves. */
    data class DirectTask(val tool: String, val argsJson: String, val label: String)

    private fun esc(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    private fun step(action: String, fields: List<Pair<String, String>> = emptyList()): String =
        "{" + esc("action") + ":" + esc(action) + fields.joinToString("") { "," + esc(it.first) + ":" + esc(it.second) } + "}"
    private fun stepsJson(steps: List<String>): String = "[" + steps.joinToString(",") + "]"

    /** "/execute <ask>" — the user wants ACTION first, words after. Returns the stripped ask, or null when absent. */
    private val EXECUTE_RX = Regex("(?i)^\\s*/execute\\s+(\\S.*)$")
    fun executeAsk(raw: String): String? = EXECUTE_RX.find(raw.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** "$ <command>" — the Termux shell lives in the chat now: run for real, then MAGIN X reads the output. */
    private val SHELL_RX = Regex("^\\s*\\$\\s*(\\S.*)$")
    fun shellAsk(raw: String): String? = SHELL_RX.find(raw.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    private val TAIL_CUT = Regex("(?i)\\s*[;,]?\\s*(?:\\b(?:then|and)\\b|,|;)\\s*(?:tell|say|read|check|what|see|summar|give|show|report|open|search|go)\\b.*$")
    private val OPEN_ONLY = Regex("^(?:open|launch|start|go to)\\s+([a-z][a-z .'-]{0,22})$")
    private val SEARCHISH = Regex("(?i)(search(?: for| up| in)?|look up|find|play|google)")

    /**
     * Compiles a known ask into one Direct Task (tool + arguments), or null when it isn't a known flow (the normal
     * AI loop handles it). This is what removes the thinking between steps: "Open Google, search for Minecraft" is
     * ONE google_search call; "Open Instagram and check my DMs" is ONE run_task flow.
     */
    fun directTask(text: String): DirectTask? {
        val t = text.trim()
        if (t.length > 140 || !PHONE_ASK.containsMatchIn(t)) return null
        val low = t.lowercase()

        // Inbox reads: ONE call; the phone opens the inbox like a user when the screen is free, and reports
        // honestly from the notifications when it's off/locked (no more tapping into the keyguard).
        if (Regex("(?i)instagram|insta\\b").containsMatchIn(low) && Regex("(?i)\\b(dm|dms|direct|inbox|messages?)\\b").containsMatchIn(low)) {
            return DirectTask("check_dms", "{\"app\":\"instagram\"}", "Instagram DMs")
        }
        if (low.contains("whatsapp") && Regex("(?i)\\b(dm|dms|message|messages|chat|chats|inbox)\\b").containsMatchIn(low)) {
            return DirectTask("check_dms", "{\"app\":\"whatsapp\"}", "WhatsApp chats")
        }

        // In-app searches with a query: strip the trailing "and tell me…" and jump straight to the results.
        // The LAST verb wins ("open google, search for x" → the search, not the open).
        val m = SEARCHISH.findAll(low).lastOrNull()
        if (m != null) {
            var q = t.substring(m.range.last + 1).trim()
            q = TAIL_CUT.replace(q, "").trim().trim('"', '\'', '?', '.', '!', ' ')
            q = q.replace(Regex("^(?i)(for|up|in|on|about)\\s+"), "").trim()
            if (q.length >= 2) {
                if (low.contains("youtube")) return DirectTask("app_search", "{\"app\":\"youtube\",\"query\":${esc(q)}}", "YouTube search")
                if (Regex("(?i)\\bmaps\\b").containsMatchIn(low)) return DirectTask("app_search", "{\"app\":\"maps\",\"query\":${esc(q)}}", "Maps search")
                if (Regex("(?i)(play store|play\\b)").containsMatchIn(low)) return DirectTask("app_search", "{\"app\":\"play\",\"query\":${esc(q)}}", "Play Store search")
                if (Regex("(?i)google|web|chrome").containsMatchIn(low)) return DirectTask("google_search", "{\"query\":${esc(q)}}", "Google search")
            }
        }

        // A plain "open <app>".
        val open = OPEN_ONLY.find(TAIL_CUT.replace(t, "").trim().lowercase())
        if (open != null) {
            val name = open.groupValues[1].trim().replace(Regex("\\s+app$"), "").trim()
            if (name.isNotBlank()) return DirectTask("open_app", "{\"app\":${esc(name)}}", "Open " + name)
        }
        return null
    }

    private fun cleanTitle(t: String): String = unescape(t).replace(Regex("\\s+"), " ").trim()
        .substringBefore("|").substringBefore("–").substringBefore(" - ").trim()

    private fun unescape(s: String): String = s
        .replace(Regex("&#(\\d{1,6});")) { m -> m.groupValues[1].toIntOrNull()?.let { n -> runCatching { String(Character.toChars(n)) }.getOrNull() } ?: "" }
        .replace(Regex("&#[xX]([0-9a-fA-F]{1,6});")) { m -> m.groupValues[1].toIntOrNull(16)?.let { n -> runCatching { String(Character.toChars(n)) }.getOrNull() } ?: "" }
        .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    /** A guide out of an HTML page (WordPress/termuxcommands-style: one <pre> per command). */
    fun fromHtml(html: String, url: String): Guide? {
        val title = titleRx.find(html)?.groupValues?.get(1)?.let { cleanTitle(it) }.orEmpty()
        val desc = descRx.find(html)?.groupValues?.get(1)?.let { unescape(it).replace(Regex("\\s+"), " ").trim() }.orEmpty()
        val cmds = preRx.findAll(html).flatMap { m -> commandLines(unescape(m.groupValues[1].replace(tagRx, ""))) }.toList()
        if (cmds.isEmpty()) return null
        return build(title.ifBlank { host(url) }, desc, url, cmds)
    }

    /** A guide out of markdown / plain text (GitHub READMEs, r.jina.ai reader output). */
    fun fromText(text: String, url: String): Guide? {
        val fenced = fenceRx.findAll(text).flatMap { m -> commandLines(m.groupValues[1]) }.toList()
        val cmds = if (fenced.size >= 2) fenced else commandLines(text)
        if (cmds.size < 2) return null
        val title = (h1Rx.find(text)?.groupValues?.get(1) ?: "").let { cleanTitle(it) }.ifBlank { host(url) }
        val desc = text.lines().firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("#") && commandLines(it).isEmpty() }
            ?.trim()?.take(200).orEmpty()
        return build(title, desc, url, cmds)
    }

    /** Steps + the "run this afterwards" command, from the raw command list. */
    fun build(title: String, desc: String, url: String, cmds: List<String>): Guide {
        val steps = mergeCd(cmds).filter { it.isNotBlank() }.map { it.take(400) }
        // The runnable part of a step (after "cd x && ") decides whether the step is the tool's run command.
        val idx = if (steps.size > 1) (1 until steps.size).firstOrNull { i ->
            val c = steps[i].substringAfter("&&", steps[i]).trim()
            c.length <= 40 && c.count { it == ' ' } <= 2 && !INSTALL_RX.containsMatchIn(c) &&
                !c.startsWith("echo") && !c.startsWith("export") && !c.startsWith("cd")
        } ?: -1 else -1
        val usage = if (idx >= 0) steps[idx] else null
        val rest = if (idx >= 0) steps.filterIndexed { i, _ -> i != idx } else steps
        return Guide(title.take(90), desc.take(280), url, rest.take(12), usage, host(url).ifBlank { "web" })
    }
}
