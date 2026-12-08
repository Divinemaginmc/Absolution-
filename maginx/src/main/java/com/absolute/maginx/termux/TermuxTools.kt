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
    private val TUI = setOf("htop", "top", "btop", "atop", "vim", "vi", "nvim", "nano", "less", "more", "watch", "iftop", "nethogs", "jnethack")

    /** True when [cmd] launches a full-screen program (htop, vim, less...) - chat shows the plain capture. */
    fun isTui(cmd: String): Boolean = cmd.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.trimStart('.', '/')?.substringBefore('.')?.let { it in TUI } == true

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
