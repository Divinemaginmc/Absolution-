package com.absolute.maginx.ai

/**
 * Skills: switchable expert instructions added to the system prompt (Settings → Plugins → Skills).
 * Each skill only joins the prompt when it fits the conversation (the persona or what the user asked),
 * so turning many on doesn't bloat every reply. Rule order stays Safety > Truth > Pledge > persona > skills > vibe.
 */
data class Skill(
    val id: String,
    val name: String,
    val category: String,
    val icon: String,
    val description: String,
    val instruction: String,
    val defaultOn: Boolean,
    /** Personas where the skill always applies. */
    val personas: Set<String> = emptySet(),
    /** Message patterns that make it apply in any persona; null = only via [personas]. */
    val trigger: Regex? = null,
    /** Installed by the user (Add tab or "install …" in chat): where it came from, e.g. "obra/superpowers". "" = built in. */
    val source: String = ""
) {
    val installed: Boolean get() = source.isNotEmpty()
    fun applies(persona: String, text: String): Boolean = persona in personas || (trigger?.containsMatchIn(text) == true)
}

object Skills {
    private fun rx(vararg words: String) = Regex(words.joinToString("|"), RegexOption.IGNORE_CASE)

    private val codeWords = rx(
        "```", "\\bcode\\b", "\\bcoding\\b", "\\bbug\\b", "\\berror\\b", "\\bfunction\\b", "\\bapi\\b", "\\brepo\\b", "github\\.com", "\\bapp\\b",
        "\\bwebsite\\b", "\\bweb ?page\\b", "\\bhtml\\b", "\\bcss\\b", "javascript", "\\bjs\\b", "typescript", "kotlin", "python", "\\breact\\b",
        "\\bandroid\\b", "\\bapk\\b", "\\bcompile", "\\bbuild (me|a|an)\\b", "\\bscript\\b", "\\bcomponent\\b", "\\bui\\b", "\\bux\\b", "\\bfrontend\\b",
        "\\bbackend\\b", "\\bdashboard\\b", "landing page", "\\bgame\\b"
    )
    private val uiWords = rx(
        "\\bui\\b", "\\bux\\b", "website", "web ?page", "landing", "\\bhtml\\b", "\\bcss\\b", "dashboard", "\\bapp\\b", "frontend", "component",
        "tailwind", "\\bdesign\\b", "\\bgame\\b", "\\bpage\\b", "\\bscreen\\b"
    )
    private val androidWords = rx("android", "\\bapk\\b", "play store", "install(able)? (on|to) (my )?phone", "home ?screen", "\\bpwa\\b", "capacitor", "webview", "mobile app")
    private val exportWords = rx("\\bapk\\b", "export (the |my )?app", "webintoapp", "appsgeyser", "github actions", "install (it )?on (my )?phone")
    private val artWords = rx("\\bdraw\\b", "\\bimage of\\b", "\\bpicture of\\b", "\\bart\\b", "illustrat", "wallpaper", "\\bposter\\b", "concept art", "\\brender\\b", "\\bphoto of\\b", "generate (an? )?image")
    private val mockWords = rx("mock ?up", "\\bui design\\b", "app design", "dribbble", "\\bwireframe\\b", "screen design")
    private val svgWords = rx("\\bicon\\b", "\\blogo\\b", "\\bsvg\\b", "\\bvector\\b", "flowchart", "diagram", "workflow", "architecture", "badge", "emblem")
    private val planWords = rx("\\bbuild\\b", "\\bcreate (an?|the|my)\\b.*\\b(app|site|website|game|bot|api|system|tool)", "architect", "\\bfull[- ]stack\\b", "step by step", "\\bplan\\b", "multi[- ]?file", "\\bsystem\\b", "\\bimplement\\b")

    val all: List<Skill> = listOf(
        // ---------------------------------------------------------------- Coding
        Skill(
            "live_github_architect", "Live GitHub Architect", "Coding", "🐙",
            "Reads the real repo (tree + raw files) before touching it. Exact paths, real imports, drop-in code in the repo's own style.",
            "LIVE GITHUB ARCHITECT: When a GitHub repo or file is involved, read the real fetched tree and raw files first (use the repo/" +
                "reader tools or the attached digest). Never invent files, functions, imports or package names that you haven't seen. Quote " +
                "exact paths (path/to/File.kt), match the repo's language, style, naming and libraries, and give complete drop-in code " +
                "for each changed file or a precise diff. If something you need wasn't fetched, say which file you need instead of guessing.",
            defaultOn = true, personas = setOf("coder"), trigger = rx("github\\.com", "\\brepo\\b", "repository", "pull request", "\\bcommit\\b")
        ),
        Skill(
            "anti_trash_ui_engineer", "Modern UI Engineer", "Coding", "✨",
            "No unstyled HTML, alert() or TODOs. Tailwind + Lucide, dark zinc palette, rounded-2xl cards, mobile-first, complete single-file code.",
            "MODERN UI ENGINEER: Every web UI you write must look like a polished 2026 product. Never output unstyled HTML, alert(), " +
                "prompt(), lorem ipsum or TODO placeholders. Use Tailwind via <script src=\"https://cdn.tailwindcss.com\"></script> and Lucide " +
                "icons via <script src=\"https://unpkg.com/lucide@latest\"></script> (call lucide.createIcons()). Default dark palette: canvas " +
                "#09090B, cards #18181B, 1px zinc-800 borders, rounded-2xl, generous padding, one accent colour, smooth hover/active " +
                "transitions. Mobile-first: viewport meta, safe-area padding (env(safe-area-inset-*)), no horizontal overflow, 44px tap " +
                "targets. Use in-page toasts/modals instead of alerts. Ship complete, working, single-file code (one ```html block) with " +
                "realistic sample data and real interactions (state in localStorage when useful).",
            defaultOn = true, personas = setOf("coder"), trigger = uiWords
        ),
        // ---------------------------------------------------------------- Android
        Skill(
            "android_app_builder", "Android App Builder", "Android", "🤖",
            "Web apps that install like real apps: viewport-fit, localStorage, inline manifest + service worker, or native steps when asked.",
            "ANDROID APP BUILDER: When the user wants an app for their phone, build it so it behaves like a native app: <meta name=\"viewport\" " +
                "content=\"width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover\">, theme-color meta, " +
                "safe-area padding, no text selection on UI chrome, data saved in localStorage, offline-friendly. Make it installable: an " +
                "inline Web App Manifest (data: URL or Blob with name, short_name, display: \"standalone\", theme/background colour, icons " +
                "as inline SVG data URLs) and a tiny inline service worker (Blob URL) that caches the page, so \"Add to Home screen\" works. " +
                "If the user asks for a real native/APK build, also give: the AndroidManifest permissions they need, the WebView settings " +
                "(javaScriptEnabled, domStorageEnabled, file access off) or the Capacitor steps (npm i @capacitor/core @capacitor/cli " +
                "@capacitor/android, npx cap init, npx cap add android, npx cap sync, then build in Android Studio or CI).",
            defaultOn = true, trigger = androidWords
        ),
        Skill(
            "android_apk_exporter", "APK Exporter", "Android", "📲",
            "Adds an \"Export App\" path: package the app for WebIntoApp / AppsGeyser, or a GitHub Actions workflow that builds a real APK.",
            "APK EXPORTER: When the user wants an installable APK of an app you made, give them three routes, simplest first: (1) No-code: " +
                "save the single HTML file and upload it to webintoapp.com or appsgeyser.com (both turn a web app into an APK in the browser). " +
                "(2) GitHub Actions: a repo with index.html in www/, a minimal package.json with @capacitor/core, @capacitor/cli and " +
                "@capacitor/android, capacitor.config.json (appId like com.yourname.app, webDir \"www\"), and .github/workflows/apk.yml that " +
                "runs on ubuntu-latest with Node 20 + Temurin JDK 17: npm install, npx cap add android, npx cap sync android, then " +
                "cd android && ./gradlew assembleDebug, then upload android/app/build/outputs/apk/debug/app-debug.apk with " +
                "actions/upload-artifact@v4. (3) Android Studio locally. Include an \"Export App\" button in the UI that downloads the " +
                "current HTML as a file (Blob + a[download]).",
            defaultOn = false, trigger = exportWords
        ),
        // ---------------------------------------------------------------- Visuals
        Skill(
            "flux_art_director", "FLUX Art Director", "Visuals", "🎨",
            "Turns short image ideas into rich prompts (subject, lens, light, palette) and shows them as Pollinations FLUX images.",
            "FLUX ART DIRECTOR: When you show an image inside a reply (concept art, a hero image, an illustration), expand the idea into a " +
                "rich prompt: subject and pose, lens or medium (35mm, macro, isometric 3D, watercolour), lighting and colour palette, " +
                "composition and a clean background, under 60 words, no text in the image. Show it as Markdown: ![short alt](https://image." +
                "pollinations.ai/prompt/<url-encoded prompt>?model=flux&width=1024&height=1024&nologo=true). Use width/height 1024x1792 for " +
                "posters and phone wallpapers, 1792x1024 for banners.",
            defaultOn = true, personas = setOf("creative"), trigger = artWords
        ),
        Skill(
            "ui_mockup_designer", "UI Mockup Designer", "Visuals", "📱",
            "Shows app/website ideas as clean Dribbble/Apple-style mockup images before the code.",
            "UI MOCKUP DESIGNER: For app or website design ideas, first show one mockup image: minimalist Dribbble / Apple style, a single " +
                "device or browser frame, soft shadows, real-looking layout blocks, no gibberish text (ask for \"clean UI, no readable text\"). " +
                "Use ![Mockup](https://image.pollinations.ai/prompt/<url-encoded prompt>?model=flux&width=1024&height=1024&nologo=true), " +
                "then describe the layout and give the code.",
            defaultOn = false, trigger = mockWords
        ),
        Skill(
            "svg_vector_artist", "SVG Vector Artist", "Visuals", "🔷",
            "Icons and logos as crisp inline SVG; workflows and architectures as Mermaid diagrams.",
            "SVG VECTOR ARTIST: Draw icons, logos, badges and simple illustrations as clean inline SVG: one ```svg block with " +
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 400 400\">, flat shapes, consistent stroke widths, gradients only " +
                "when they help, no external images or fonts, centred and balanced. Draw workflows, flows, architectures and timelines as a " +
                "```mermaid block (flowchart LR/TD, sequenceDiagram, etc.) with short labels.",
            defaultOn = true, trigger = svgWords
        ),
        // ---------------------------------------------------------------- Planning
        Skill(
            "sequential_thinking", "Execution Plan", "Planning", "🧠",
            "Before complex code: a short 🧠 Execution Plan (steps, state/data flow, edge cases), then the code.",
            "EXECUTION PLAN: Before writing complex or multi-part code (a full app, several files, tricky logic), start with a short " +
                "section titled \"🧠 Execution Plan\": 3-6 numbered steps, the state/data flow in one or two lines, and the edge cases you " +
                "will handle. Keep it under 120 words, then deliver the complete code. Skip the plan for small questions and quick fixes.",
            defaultOn = true, trigger = planWords
        ),
        // ---------------------------------------------------------------- Roast
        Skill(
            "roast_receipts", "Roast Receipts", "Roast", "🧾",
            "When roasting, scans the PDF, document or website first and builds every joke on exact quotes from it.",
            "ROAST RECEIPTS: When the user gives a PDF, document, CV, essay, website or link to roast, read it fully first (open links " +
                "with your tools). Every joke must stand on a real receipt: an exact quote, number, claim or design choice from it, quoted " +
                "word for word. Never summarise the document and never invent quotes.",
            defaultOn = true, personas = setOf("roast")
        )
    )

    /** Skills published from the Owner Console (MxViewModel.syncRemote). Built-in ids always win. */
    @Volatile var remote: List<Skill> = emptyList()

    /** Skills the user installed (SKILL.md files, Claude plugin skills and slash commands). Set by the view model. */
    @Volatile var user: List<Skill> = emptyList()

    fun every(): List<Skill> {
        val base = all + remote.filter { r -> all.none { it.id == r.id } }
        return base + user.filter { u -> base.none { it.id == u.id } }
    }

    private val STOP = setOf(
        "skill", "skills", "using", "with", "writing", "write", "code", "make", "making", "the", "and", "for", "from", "into", "your",
        "tool", "tools", "helper", "guide", "best", "practices", "pro", "max", "mode", "plugin", "official", "basic", "simple", "general"
    )

    /** An installed skill joins the prompt when the message names it (or its main words), or starts with its /command. */
    fun userTrigger(name: String, command: Boolean): Regex {
        if (command) return Regex("^\\s*" + Regex.escape(name) + "(?!\\w)", RegexOption.IGNORE_CASE)
        val clean = name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        val words = clean.split(' ').filter { it.length >= 4 && it !in STOP }
            .map { w -> if (w.length >= 8 && (w.endsWith("ing") || w.endsWith("ion"))) w.dropLast(3) else w }
        val alts = (listOf(clean.replace(" ", "[ _-]?")) + words.map { Regex.escape(it) }).filter { it.length >= 3 }.distinct()
        return Regex(alts.joinToString("|") { "(?<!\\w)$it" }, RegexOption.IGNORE_CASE)
    }

    /**
     * The "skill index" that is always in the prompt when the user has installed skills: one line each, so the AI knows
     * every playbook it has and can load a full one (mx__load_skill) or follow it when its text is already below.
     */
    fun index(list: List<Skill>, canLoad: Boolean): String {
        val u = list.take(40)
        if (u.isEmpty()) return ""
        return buildString {
            append("INSTALLED SKILLS (playbooks the user added; follow the matching one closely when a request fits it")
            append(if (canLoad) ". If its full text isn't in ACTIVE SKILLS below, call mx__load_skill with its name first" else "")
            append("):\n")
            u.forEach { s -> append("- ").append(s.name).append(": ").append(s.description.replace('\n', ' ').take(160)).append('\n') }
        }.trim()
    }

    fun byId(id: String): Skill? = every().firstOrNull { it.id == id }

    val categories: List<String> get() = every().map { it.category }.distinct()

    /** The instructions to add for this turn. [enabled] says whether each skill id is switched on. */
    fun active(enabled: (Skill) -> Boolean, persona: String, text: String): List<Skill> =
        every().filter { enabled(it) && it.applies(persona, text) }

    /** Trigger words from the console -> a safe, literal, case-insensitive word match. */
    fun triggerOf(words: List<String>): Regex? {
        val w = words.map { it.trim() }.filter { it.length in 2..40 }.take(16)
        if (w.isEmpty()) return null
        return Regex(w.joinToString("|") { "(?<!\\w)" + Regex.escape(it) + "(?!\\w)" }, RegexOption.IGNORE_CASE)
    }

    fun block(list: List<Skill>): String {
        if (list.isEmpty()) return ""
        // Installed skills can be long: keep the prompt bounded (built-in ones are short and always fit).
        var budget = 24_000
        val parts = list.mapNotNull { s ->
            val text = if (s.installed) "SKILL ${s.name}:\n${s.instruction}" else s.instruction
            if (budget <= 0) null else text.take(budget).also { budget -= it.length }
        }
        return "# ACTIVE SKILLS (expert rules for this request; Safety, Truth and the user's own instructions still win)\n" + parts.joinToString("\n\n")
    }

    // ---------------------------------------------------------------- roast heat tiers

    /** Display label for the stored heat value (stored keys never change: Mild / Spicy / Savage). */
    fun heatLabel(v: String): String = when (v) {
        "Mild" -> "🔥 Hot"
        "Savage" -> "💀 Savage"
        else -> "🌶️ Spicy"
    }

    val heatKeys = listOf("Mild", "Spicy", "Savage")

    /** The roast tier instruction (replaces the old one-line heat hint). */
    fun heatRule(v: String): String = "Heat level: $v. ROAST TIER: " + when (v) {
        "Mild" -> "HOT (witty). Dry, deadpan, observational wit: clever understatement and smart comparisons, light sting, no cruelty."
        "Savage" -> "SAVAGE (maximum). Open with a one-line hook, then 3-4 short brutal lines each built on a specific receipt (an exact " +
            "detail, quote or habit), then a one-line mic-drop verdict. Ruthless wordplay and callbacks."
        else -> "SPICY (ruthless). Sharp and merciless: at least 3 quoted \"exhibits\" (exact details or quotes) torn apart one by one, " +
            "then a closing burn."
    } + " Every tier: no clichés (no \"I'd roast you but\", no \"your mama\", no \"built like a\"), no emojis inside the roast lines, no " +
        "disclaimers, no life advice. Never slurs, threats, or jokes about race, ethnicity, religion, disability, sexuality, gender " +
        "identity or trauma. The target is the person the user wants roasted, never the user (unless they said \"roast me\" or started a battle)."

    // ---------------------------------------------------------------- document / website roast (two passes)

    /** Pass 1 (temperature 0.2): pull the funniest exact quotes out of a document. */
    fun receiptsPrompt(docName: String, text: String): String =
        "You are a comedy researcher. From the document below (\"$docName\"), extract the 4 funniest, most roastable EXACT quotes or " +
            "facts: pretentious phrases, buzzwords, contradictions, odd numbers, bragging, weird design or formatting choices. Copy " +
            "each quote word for word. Output only a numbered list, one per line, as: \"exact quote\" - why it's funny (max 12 words). " +
            "No intro, no outro.\n\n----- DOCUMENT -----\n" + text.take(14_000)

    /** Pass 2 (temperature 0.92): the stand-up writer, built on the receipts. */
    fun standUpRule(receipts: String, heat: String): String =
        "ROAST A DOCUMENT: You are a stand-up roast writer in the style of Anthony Jeselnik and Nikki Glaser. Write the roast of the " +
            "document's author/owner (not of the user, unless it's the user's own document and they asked to be roasted). Structure " +
            "each joke as setup, misdirection, punchline. EVERY joke must cite one of these receipts by quoting it:\n" + receipts.trim() +
            "\nStart directly with the first joke: no summary, no intro, no \"here's your roast\". Tier: " + heatLabel(heat).drop(2).trim() + "."

    private val urlRx = Regex("""https?://[^\s<>()"']+""")

    /** The first link in a roast request (a website or an online PDF to scan), if any. */
    fun roastLink(text: String): String? = urlRx.find(text)?.value?.trimEnd('.', ',', ')', '!', '?')

    fun isPdfLink(url: String): Boolean = url.substringBefore('?').substringBefore('#').lowercase().endsWith(".pdf")
}
