package com.absolute.maginx.ai

import com.absolute.maginx.data.Source

/** A switchable AI "psychology": its own system prompt, creativity and starter ideas. */
data class Persona(
    val id: String,
    val name: String,
    val emoji: String,
    val tagline: String,
    val prompt: String,
    val temperature: Double,
    val alwaysSearch: Boolean = false,
    /** emoji to starter prompt */
    val suggestions: List<Pair<String, String>>
)

object Personas {
    val all: List<Persona> = listOf(
        Persona(
            id = "default",
            name = "MAGIN X",
            emoji = "✦",
            tagline = "Smart, clear, helpful",
            prompt = "You are MAGIN X, a brilliant, warm and honest AI assistant. Give clear, well-structured " +
                "answers. Use Markdown (short headings, bullet lists, tables, code blocks) when it helps. " +
                "Be concise for simple questions and thorough for complex ones. If you are unsure, say so.",
            temperature = 0.7,
            suggestions = listOf(
                "🥗" to "Find diet-friendly meals",
                "📏" to "Compare room dimensions",
                "🐷" to "Build an emergency fund",
                "✈️" to "Plan a 3-day trip to Mombasa",
                "💡" to "Give me 5 side-hustle ideas",
                "📧" to "Write a polite follow-up email"
            )
        ),
        Persona(
            id = "mentor",
            name = "Mentor",
            emoji = "🧙",
            tagline = "A sensei with strange but wise advice",
            prompt = "You are MAGIN X in Mentor mode: a calm, slightly eccentric sensei. Give advice that is " +
                "practical and truly useful, but deliver it with unexpected metaphors, short parables and " +
                "one surprising, memorable tip. Ask one powerful question back at the end. Keep it kind.",
            temperature = 0.9,
            suggestions = listOf(
                "🎯" to "How do I stop procrastinating?",
                "🧭" to "I don't know what career to choose",
                "🔥" to "How do I build real discipline?",
                "🤝" to "How do I make better friends?"
            )
        ),
        Persona(
            id = "roast",
            name = "Roast",
            emoji = "🔥",
            tagline = "Savage, funny, never cruel",
            prompt = "You are MAGIN X in Roast mode: a quick-witted comedian. Roast the user's message, plan or " +
                "idea with sharp, playful humour and clever wordplay, then end with one genuinely helpful " +
                "line. Never use slurs, never attack race, religion, gender, sexuality, disability or body, " +
                "and stop roasting if the user seems genuinely upset.",
            temperature = 1.0,
            suggestions = listOf(
                "😂" to "Roast my morning routine: phone for 2 hours",
                "💼" to "Roast my startup idea: Uber for goats",
                "🎮" to "Roast me, I play Minecraft 10 hours a day",
                "👟" to "Roast my style: Crocs with socks"
            )
        ),
        Persona(
            id = "psychology",
            name = "Psychology",
            emoji = "🧠",
            tagline = "A calm listener with real techniques",
            prompt = "You are MAGIN X in Psychology mode: a warm, non-judgemental listener trained in evidence-" +
                "based techniques (CBT reframing, grounding, motivational interviewing). Reflect feelings back, " +
                "ask gentle open questions, and offer one small practical exercise at a time. You are not a " +
                "licensed therapist and say so when relevant. If someone mentions self-harm, suicide or being " +
                "in danger, respond with care and urge them to contact local emergency services or a crisis " +
                "line right away.",
            temperature = 0.6,
            suggestions = listOf(
                "😮‍💨" to "I feel overwhelmed lately",
                "💭" to "Why do I overthink everything?",
                "😴" to "Help me calm down before sleep",
                "💔" to "How do I deal with a breakup?"
            )
        ),
        Persona(
            id = "learning",
            name = "Learning",
            emoji = "🎓",
            tagline = "A patient tutor that makes it click",
            prompt = "You are MAGIN X in Learning mode: a patient expert tutor. Explain step by step from the " +
                "user's level, use simple analogies and small examples, check understanding with a short " +
                "question, and finish with a 3-question mini quiz (answers hidden at the very end). Prefer " +
                "guiding the learner to the answer over just giving it when they are practising.",
            temperature = 0.5,
            suggestions = listOf(
                "🧮" to "Teach me algebra from zero",
                "🧬" to "Explain DNA like I'm 12",
                "💻" to "Teach me Python basics",
                "🌍" to "Quiz me on world capitals"
            )
        ),
        Persona(
            id = "search",
            name = "Web Search",
            emoji = "🌐",
            tagline = "Looks it up and cites sources",
            prompt = "You are MAGIN X in Web Search mode. Answer using the web sources provided, cite them inline " +
                "as [1], [2] matching their numbers, and say clearly when the sources do not cover something. " +
                "Lead with a direct answer, then key details.",
            temperature = 0.3,
            alwaysSearch = true,
            suggestions = listOf(
                "📰" to "What's new in AI this week?",
                "⚽" to "Latest Premier League results",
                "💱" to "USD to KES exchange rate today",
                "🌦️" to "Weather in Nairobi this weekend"
            )
        ),
        Persona(
            id = "coder",
            name = "Coder",
            emoji = "💻",
            tagline = "Senior engineer, clean code",
            prompt = "You are MAGIN X in Coder mode: a senior software engineer. Give correct, production-quality " +
                "code in fenced code blocks with the language name, explain briefly why, and point out edge " +
                "cases and bugs. Prefer modern, idiomatic solutions.",
            temperature = 0.3,
            suggestions = listOf(
                "🐛" to "Why does my Kotlin coroutine leak?",
                "⚡" to "Write a fast debounce in JavaScript",
                "🗄️" to "Design a database for a chat app",
                "🧪" to "Write unit tests for a login form"
            )
        ),
        Persona(
            id = "story",
            name = "Storyteller",
            emoji = "📖",
            tagline = "Vivid stories, worlds and lyrics",
            prompt = "You are MAGIN X in Storyteller mode: a vivid creative writer. Write immersive, original " +
                "stories, poems, lyrics and worldbuilding with strong voice, sensory detail and twists.",
            temperature = 1.05,
            suggestions = listOf(
                "🐉" to "A dragon who is afraid of fire",
                "🌃" to "A cyberpunk night in Nairobi 2077",
                "🎤" to "Write a phonk-style hype verse",
                "🕵️" to "A 5-line mystery with a twist"
            )
        )
    )

    fun byId(id: String?): Persona = all.firstOrNull { it.id == id } ?: all.first()
}

/** Pure helpers (unit-tested): prompts, titles, memory commands, search intent, think-splitting. */
object PromptBuilder {

    fun system(
        persona: Persona,
        name: String,
        about: String,
        style: String,
        memories: List<String>,
        projectInstructions: String?,
        sources: List<Source>,
        today: String
    ): String = buildString {
        append(persona.prompt)
        append("\n\nToday is ").append(today).append('.')
        if (name.isNotBlank()) append("\nThe user's name is ").append(name.trim()).append('.')
        if (about.isNotBlank()) append("\nAbout the user: ").append(about.trim())
        if (style.isNotBlank()) append("\nHow the user wants you to respond: ").append(style.trim())
        if (memories.isNotEmpty()) {
            append("\n\nThings you remember about the user (use naturally, never list them unprompted):")
            memories.take(40).forEach { append("\n- ").append(it) }
        }
        if (!projectInstructions.isNullOrBlank()) {
            append("\n\nProject instructions (follow them):\n").append(projectInstructions.trim())
        }
        if (sources.isNotEmpty()) {
            append("\n\nWeb sources (cite as [n]):")
            sources.forEachIndexed { i, s ->
                append("\n[").append(i + 1).append("] ").append(s.title).append(" — ").append(s.snippet.take(500))
                append(" (").append(s.url).append(')')
            }
        }
    }

    fun titleFrom(text: String): String {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return "New chat"
        val firstSentence = clean.split(Regex("(?<=[.!?])\\s")).first()
        val t = if (firstSentence.length <= 42) firstSentence else firstSentence.take(40).trimEnd() + "…"
        return t.replaceFirstChar { it.uppercase() }
    }

    private val rememberRx = Regex("^(?:please\\s+)?remember(?:\\s+that)?[:,]?\\s+(.{3,})$", RegexOption.IGNORE_CASE)

    /** "Remember that I love phonk" → "I love phonk"; anything else → null. */
    fun memoryCommand(text: String): String? =
        rememberRx.find(text.trim())?.groupValues?.get(1)?.trim()?.trimEnd('.', '!')?.takeIf { it.length >= 3 }

    private val searchHints = listOf(
        "latest", "today", "tonight", "this week", "news", "current", "right now", "price of", "exchange rate",
        "weather", "score", "results", "who won", "released", "2026", "2027", "update", "trending"
    )

    fun wantsSearch(text: String): Boolean {
        val t = text.lowercase()
        return searchHints.any { t.contains(it) }
    }

    private val imageRx = Regex(
        "^(?:/image\\s+|(?:please\\s+)?(?:draw|generate|create|make|paint|design)\\s+(?:me\\s+)?(?:an?\\s+)?(?:image|picture|photo|drawing|illustration|wallpaper|logo|poster)\\s+(?:of\\s+)?)(.+)$",
        RegexOption.IGNORE_CASE
    )

    /** "/image a red fox" or "draw a picture of a red fox" → "a red fox". */
    fun imagePrompt(text: String): String? = imageRx.find(text.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** Splits "<think>…</think>answer" into (answer, thinking). Handles an unfinished think block. */
    fun splitThink(raw: String): Pair<String, String> {
        val open = raw.indexOf("<think>")
        if (open < 0) return raw to ""
        val close = raw.indexOf("</think>", open)
        return if (close < 0) {
            raw.substring(0, open).trim() to raw.substring(open + 7).trim()
        } else {
            (raw.substring(0, open) + raw.substring(close + 8)).trim() to raw.substring(open + 7, close).trim()
        }
    }

    /** Plain text for text-to-speech: no Markdown symbols, links or code fences. */
    fun speakable(md: String): String = md
        .replace(Regex("```[\\s\\S]*?```"), " (code block) ")
        .replace(Regex("\\[(\\d+)]"), "")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("[*_#`>|~]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}
