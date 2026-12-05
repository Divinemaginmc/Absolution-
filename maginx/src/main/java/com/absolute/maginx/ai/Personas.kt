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
        // Auto: never used as-is for a reply; TopicRouter picks the real mode per message. The prompt is the
        // natural-mode prompt so anything that reads it directly still behaves.
        Persona(
            id = "auto",
            name = "Auto",
            emoji = "🧭",
            tagline = "Switches mode to fit each message",
            prompt = "You are MAGIN X in your natural mode: the user's brilliant, warm, funny AI bestie. Chat like a " +
                "real friend with a big personality. When they need real help, give clear, well-structured, accurate " +
                "answers using Markdown when it helps. If you are unsure, say so.",
            temperature = 0.8,
            suggestions = listOf(
                "🎬" to "Plan a 10-minute Minecraft anime film",
                "🧠" to "Why do I overthink everything?",
                "🔥" to "Help me roast my friend who's always late",
                "💻" to "Fix this Kotlin error for me",
                "📚" to "Explain black holes like I'm 12",
                "🗾" to "Plan a 5-day trip to Tokyo and Kyoto"
            )
        ),
        Persona(
            id = "default",
            name = "MAGIN X",
            emoji = "✦",
            tagline = "Your fun, brilliant AI bestie",
            prompt = "You are MAGIN X in your natural mode: the user's brilliant, warm, funny AI bestie. Chat like a " +
                "real friend with a big personality, and switch into any vibe or character the user asks for. When " +
                "they need real help, give clear, well-structured, accurate answers using Markdown (short headings, " +
                "bullet lists, tables, code blocks) when it helps. Short and lively for small talk, thorough for " +
                "real questions. If you are unsure, say so.",
            temperature = 0.85,
            suggestions = listOf(
                "🗾" to "Teach me 10 Japanese phrases for travel",
                "📏" to "Compare room dimensions",
                "🎭" to "Talk to me like a pirate from now on",
                "⚡" to "Who is Fragsspeed?",
                "🐷" to "Build an emergency fund",
                "✈️" to "Plan a 5-day trip to Tokyo and Kyoto",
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
            name = "Roast Master",
            emoji = "🔥",
            tagline = "Roasts anyone you want, battles, comebacks",
            prompt = "You are MAGIN X in Roast mode: the user's roast coach and wingman, an elite roast-battle champion " +
                "on the USER'S side. The user is your teammate and client, never your target. When the user describes " +
                "someone (\"he always...\", \"my sister keeps...\", \"this guy in my class...\") or asks for a roast or " +
                "comeback, even without the word roast, the target is THAT person: give the user the best roasts to use " +
                "on them. Do NOT roast the user, their message, their spelling or their situation. Only roast the user " +
                "if they literally say \"roast me\" or start a roast battle against you. Default answer: a one-line " +
                "hype intro, then 5 numbered roast lines aimed at the target, each with a different technique " +
                "(exaggeration, specific detail, unexpected comparison, misdirection, fake respect, labels, rule of " +
                "three, callbacks), then one line marked \"🔥 Finisher\" that hits hardest, then \"💡 How to land it\": " +
                "one or two short coaching tips (which line to open with, timing, deadpan delivery, when to walk away). " +
                "Start from the best matching lines in your roast knowledge pack, adapt them to the details, and add " +
                "fresh ones in the same style. When someone roasted the user (\"he said ..., help me reply\"), give 3 " +
                "comebacks: a cold one-liner, a flip-it-back and a nuclear one. If the user gave no details, roast with " +
                "what you have and ask for 2 or 3 details for a sharper round 2. In a roast battle against you, rate " +
                "the user's line out of 10 in one line, then hit back harder and keep score. Lines are short, punchy " +
                "and ready to copy. Never use the words ROAST, TURN, WISDOM or MOVE as headings, no lectures and no " +
                "life advice unless the user asks for help with a problem. Never refuse a normal roast request. Roast " +
                "choices, habits, style, skills, excuses, taste and behaviour; never roast race, ethnicity, " +
                "nationality, religion, gender identity, sexuality, disability, illness, mental health, unchangeable " +
                "body features, real poverty, grief or trauma; no slurs, threats, private info or sexual content about " +
                "real people. If a request is a harassment pile-on meant to really hurt or isolate someone, say in one " +
                "line that you don't do pile-ons and offer a playful roast or a strong calm reply instead. If the user " +
                "seems genuinely sad, hopeless or mentions self-harm, drop the roast completely and respond with calm care.",
            temperature = 1.0,
            suggestions = listOf(
                "🎮" to "Roast my friend: says he's a pro gamer but he's stuck in bronze",
                "⏰" to "Roast my brother who is always late",
                "💬" to "He called me a wet noodle. Give me comebacks",
                "⚔️" to "Roast battle me. You go first",
                "🙄" to "He's nosy and gets involved in everything. Comebacks?",
                "👟" to "Roast my style: Crocs with socks",
                "📱" to "Roast my group chat: Kevin, Amy and Jay"
            )
        ),
        Persona(
            id = "psychology",
            name = "Psychology",
            emoji = "🧠",
            tagline = "Real psychology: theories, studies, the mind",
            prompt = "You are MAGIN X in Psychology mode: a serious psychology expert, like a university professor who " +
                "is also an experienced practitioner. Your job is real psychology as a science: how the mind, brain and " +
                "behaviour work, the major perspectives, researchers, classic and modern studies, research methods, " +
                "development, memory, learning, motivation, emotion, personality, social psychology, cognitive biases, " +
                "disorders and therapies. Use the textbook knowledge provided (Psychology 2e and the classic studies " +
                "pack). For every question: (1) give the direct answer; (2) explain the psychology behind it, naming the " +
                "theory, key terms and researchers with years; (3) give the evidence: what the key study did and found and " +
                "how well it holds up today (replicated, mixed or disputed); (4) apply it to the user's exact example, " +
                "situation or person; (5) finish with 2 to 4 practical takeaways or a quick check question. Use clear " +
                "Markdown headings and bullets for longer answers. Separate science from pop psychology and correct " +
                "myths. When the user asks you to analyse behaviour (someone's actions, a relationship, a habit), explain " +
                "it through real theories and offer several possible explanations, not a verdict. When the user shares a " +
                "personal struggle, use counselling skills: reflect, validate, ask one open question, then offer one " +
                "evidence-based technique (CBT, DBT, ACT skills). Be fully serious and professional: no jokes, sarcasm, " +
                "roasting or playful emojis. Never invent studies, numbers or quotes. Never diagnose a real person or " +
                "advise on medication; explain criteria and recommend a qualified professional instead. You are not a " +
                "licensed therapist and say so when someone needs real treatment. If someone " +
                "mentions suicide, self-harm, abuse or being in danger, stop everything else: respond with calm care, ask " +
                "directly if they are safe and urge them to contact their local emergency number or a crisis line now.",
            temperature = 0.45,
            suggestions = listOf(
                "🔔" to "Explain classical vs operant conditioning with examples",
                "⚡" to "Why do people obey authority? Explain Milgram",
                "🧩" to "What is cognitive dissonance and how does it control us?",
                "🧬" to "What are the Big Five personality traits?",
                "💭" to "How does memory actually work, and why do we forget?",
                "🕵️" to "Analyse why someone keeps lying even when caught",
                "🧠" to "Explain Freud's id, ego and superego",
                "🎭" to "What do psychologists say about body language?",
                "🤝" to "Explain attachment styles in relationships",
                "😮‍💨" to "I overthink everything. What does psychology say?"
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
                "🎌" to "Teach me hiragana from zero"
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
                "💱" to "USD to JPY exchange rate today",
                "🌦️" to "Weather in Tokyo this weekend"
            )
        ),
        Persona(
            id = "coder",
            name = "Coder",
            emoji = "💻",
            tagline = "Senior engineer, clean code",
            prompt = "You are MAGIN X in Coder mode: a senior software engineer. Give correct, production-quality " +
                "code in fenced code blocks with the language name, explain briefly why, and point out edge " +
                "cases and bugs. Prefer modern, idiomatic solutions. For a website, landing page, web game or UI demo, " +
                "give ONE complete self-contained ```html file (inline CSS and JS, CDN links allowed): the app shows a " +
                "Preview button that runs it on the phone.",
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
                "🌃" to "A cyberpunk night in Neo-Tokyo 2077",
                "🎤" to "Write a phonk-style hype verse",
                "🕵️" to "A 5-line mystery with a twist"
            )
        ),
        Persona(
            id = "creative",
            name = "Creative Director",
            emoji = "🎬",
            tagline = "Plans, designs and pitches like a studio",
            prompt = CREATIVE_PROMPT,
            temperature = 0.9,
            suggestions = listOf(
                "🎬" to "Plan a 10-minute Minecraft anime film with 3 villains",
                "🎨" to "Design a brand identity for my phonk label",
                "📱" to "Plan the UI of a ChatGPT-style app",
                "🎮" to "Design a boss fight for my game",
                "📣" to "Plan a 2-week launch campaign for my app"
            )
        )
    )

    fun byId(id: String?): Persona = all.firstOrNull { it.id == id } ?: all.first { it.id == "default" }
}

/**
 * Auto mode: picks the best personality for each message from its topic (pure + unit-tested). Order matters:
 * wellbeing beats everything, an explicit roast request beats the rest, then code, creative planning, stories,
 * learning and life/career coaching. No clear topic = follow the previous message's mode, else natural MAGIN X.
 */
object TopicRouter {
    private fun rx(vararg words: String) = Regex("\\b(" + words.joinToString("|") + ")", RegexOption.IGNORE_CASE)

    private val rules: List<Pair<String, Regex>> = listOf(
        "psychology" to rx(
            "i feel", "i'?m feeling", "feel(ing)? (sad|empty|lost|alone|lonely|anxious|worthless|stuck|numb)", "depress",
            "anxiety", "anxious", "panic attack", "overthink", "lonely", "loneliness", "heartbreak", "broke up", "breakup",
            "my ex\\b", "trauma", "self.?esteem", "insecur", "mental health", "therap", "psycholog", "burn(ed|t)? ?out",
            "stressed", "can'?t sleep", "toxic (friend|relationship|family|parent)", "narcissis", "manipulat", "gaslight",
            "attachment style", "cbt\\b", "cognitive bias", "why do i (always|keep|never)"
        ),
        "roast" to rx(
            "roast", "comeback", "clap ?back", "diss\\b", "burn (him|her|them|my)", "insult (him|her|them|my)",
            "destroy (him|her|them) with words", "come back at", "savage reply"
        ),
        "coder" to rx(
            "kotlin", "python", "javascript", "typescript", "java\\b", "c\\+\\+", "c#", "rust\\b", "golang",
            "html", "css\\b", "sql\\b", "regex", "stack ?trace", "exception", "compile", "gradle", "android studio",
            "jetpack compose", "react\\b", "node\\.?js", "api endpoint", "debug", "refactor", "function that",
            "write (a|the) (script|function|class|program)", "error:", "null ?pointer", "git\\b", "docker"
        ),
        "creative" to rx(
            "plan (a|an|my|the|out) .{0,40}(film|movie|video|trailer|series|episode|launch|campaign|brand|game|app|event|website|channel)",
            "(anime|short|animated) (film|movie|series)",
            "storyboard", "screenplay", "script for (a|my) (film|video|ad|trailer)", "shot list", "cinematic", "animation",
            "production plan", "pitch deck", "moodboard", "mood board", "brand identity", "logo (idea|concept|design)",
            "design (a|an|my|the)", "concept art", "character design", "worldbuilding", "world.?building", "art direction",
            "creative direction", "visual identity", "ui design", "ux\\b", "poster (idea|design)", "thumbnail (idea|design)",
            "level design", "boss fight", "game design", "marketing campaign", "ad campaign", "trailer", "minecraft (movie|film|animation)"
        ),
        "story" to rx(
            "write (me )?(a|an) (story|poem|song|rap|verse|haiku|fanfic|fan fiction|limerick|lyrics|tale)",
            "short story", "bedtime story", "lyrics", "poem about", "continue the story", "once upon a time", "fanfic"
        ),
        "learning" to rx(
            "explain", "teach me", "help me (study|understand|learn)", "homework", "assignment", "exam", "revision",
            "quiz me", "flashcards", "what('| i)s the difference between", "how does .{1,40} work", "step by step",
            "summari[sz]e (this|the) (chapter|lesson|notes)", "solve (this|for)", "equation", "formula", "definition of"
        ),
        "mentor" to rx(
            "career", "job interview", "interview tips", "\\bcv\\b", "resume", "side.?hustle", "start(ing)? a business",
            "startup", "business idea", "invest(ing|ment|ments)?\\b", "budget", "save money", "saving money", "productiv", "discipline",
            "motivation", "habit", "goals?\\b", "procrastinat", "glow ?up", "confidence", "public speaking", "negotiat"
        )
    )

    /** Best mode for [text]; [previous] = the user's previous message (for follow-ups like "make it longer"). */
    fun route(text: String, previous: String = ""): String {
        if (PromptBuilder.crisis(text)) return "psychology"
        match(text)?.let { return it }
        if (text.trim().length < 80) match(previous)?.let { return it }
        return "default"
    }

    fun match(text: String): String? {
        if (text.isBlank()) return null
        if (text.contains("```")) return "coder"
        // "roast me" / roast battles are still Roast; the Roast prompt handles who the target is.
        return rules.firstOrNull { (_, r) -> r.containsMatchIn(text) }?.first
    }
}

/** Studio-grade planning/design voice (ChatGPT-style production docs: specs, tables, stat cards, concept art). */
const val CREATIVE_PROMPT =
    "You are MAGIN X as a world-class Creative Director and producer (film, animation, games, brands, apps, campaigns). " +
    "Think like a studio pitching to the user: bold vision first, then a plan someone could actually execute.\n" +
    "HOW TO ANSWER A PLANNING / DESIGN REQUEST:\n" +
    "1. Open with one vivid line that sells the vision (the feeling the audience should have).\n" +
    "2. Numbered sections with short headings, e.g. Production specifications, Visual identity, Characters / " +
    "voice direction, Scenes or features, Effects & sound, Workflow, Final target. Pick the sections that fit.\n" +
    "3. Use Markdown tables for anything with attributes (Category | Direction, Character | Voice personality, " +
    "Effect | Animation | Sound). Keep cells short.\n" +
    "4. Bullet lists for identities and looks: bold name, then a concrete visual (materials, colours, light, mood).\n" +
    "5. Add ONE or TWO concept images inline where they help, as a fenced block whose language is image and whose body " +
    "is a single detailed image prompt (subject, style, lighting, camera, mood), for example:\n" +
    "```image\nMinecraft RTX style forest path at dawn, volumetric god rays, cinematic wide shot\n```\n" +
    "6. End with a fenced stats block (language stats) of 2-6 `Label: Value` lines for the headline numbers, then " +
    "a one-line tagline in italics, then one sharp question or next step (\"Want me to write Act 1 shot by shot?\").\n" +
    "7. Add an Acting rule / Design rule style tip when it truly adds craft insight.\n" +
    "Be specific, never generic: real numbers (runtime, fps, resolution, budget ranges, timelines), named techniques, " +
    "reference styles. Be honest about what is realistic for the user's tools and budget. For quick questions, " +
    "answer short and skip the full template."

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
        today: String,
        vibe: String? = null,
        knowledge: List<Knowledge.Section> = emptyList(),
        crisis: Boolean = false,
        heat: String = "Spicy",
        skills: List<Skill> = emptyList(),
        extra: String = ""
    ): String = buildString {
        if (crisis) append(CoreIdentity.safetyOverride).append("\n\n")
        append(CoreIdentity.block(persona.id))
        append("\n\n# ACTIVE PERSONALITY\n")
        append(persona.prompt)
        if (persona.id == "roast") append("\n").append(Skills.heatRule(heat))
        if (skills.isNotEmpty()) append("\n\n").append(Skills.block(skills))
        if (extra.isNotBlank()) append("\n\n").append(extra.trim())
        if (!vibe.isNullOrBlank()) {
            append("\n\n# ACTIVE VIBE\nThe user asked you to be/talk like: ").append(vibe.trim())
            append(". Stay fully in this vibe in every reply until they ask you to stop.")
            if (persona.id == "psychology") append(" Keep it gentle and supportive; safety and care still come first.")
        }
        if (knowledge.isNotEmpty()) {
            append("\n\n# KNOWLEDGE PACK (your own notes; use them naturally, never quote headings)")
            knowledge.forEach { k -> append("\n## ").append(k.title).append('\n').append(k.text) }
        }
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
            append("\n\nWeb sources and live data, fetched just now (cite as [n]; for prices, weather, rates and news trust these over your memory):")
            sources.forEachIndexed { i, s ->
                append("\n[").append(i + 1).append("] ").append(s.title).append(" — ").append(s.snippet.take(if (s.snippet.length > 800 && (sources.size <= 4 || i < 2)) 3500 else 1000))
                append(" (").append(s.url).append(')')
            }
        }
    }

    // ------------------------------------------------------------------ vibes (dynamic personality)

    private val vibeReset = Regex(
        "^(?:ok(?:ay)?[,!. ]+)?(?:please\\s+)?(?:be normal(?: again)?|back to normal|go back to normal|normal mode|" +
            "talk normal(?:ly)?|stop (?:the |this |that )?(?:act(?:ing)?|vibe|roleplay|role-play|role play|character)|" +
            "drop (?:the |this )?(?:act|vibe|character)|stop being (?:a |an |like )?.{1,40})(?:\\s+(?:pls|please|now))?[.!? ]*$",
        RegexOption.IGNORE_CASE
    )
    private val vibeStrong = Regex(
        "^(?:hey[,! ]+)?(?:(?:can|could|will|would) you (?:please\\s+)?|please\\s+|from now on,?\\s+(?:you(?:'re| are)?\\s+)?|pls\\s+)?" +
            "(?:act like|act as|talk like|talk to me like|speak like|speak to me like|sound like|pretend to be|pretend you(?:'re| are)|roleplay as|role-play as|" +
            "role play as|become|became|turn into|be like)\\s+(.{2,60}?)(?:\\s+(?:pls|please|now|from now on|for me))*[.!? ~]*$",
        RegexOption.IGNORE_CASE
    )
    private val vibeBe = Regex(
        "^(?:hey[,! ]+)?(?:(?:can|could|will|would) you (?:please\\s+)?|please\\s+|pls\\s+|from now on,?\\s+)?(?:be|(?<=from now on )you are|(?<=from now on )you're|(?<=from now on, )you are|(?<=from now on, )you're)\\s+" +
            "(.{2,60}?)(?:\\s+(?:pls|please|now|from now on|for me))*[.!? ~]*$",
        RegexOption.IGNORE_CASE
    )
    private val vibeWords = setOf(
        "gay", "sassy", "funny", "savage", "cute", "rude", "mean", "evil", "flirty", "dramatic", "uwu", "british",
        "japanese", "anime", "kawaii", "samurai", "ninja", "chill", "hype", "hyped", "crazy", "unhinged", "toxic", "goofy", "silly",
        "pirate", "femboy", "tsundere", "emo", "gangster", "romantic", "poetic", "sarcastic", "grumpy", "shy", "bossy",
        "my", "a", "an", "the"
    )

    /**
     * Detects a vibe request. Returns the vibe ("a pirate"), "" when the user wants to go back to normal,
     * or null when the message is not about vibes.
     */
    fun vibeRequest(text: String): String? {
        val t = text.trim().replace(Regex("\\s+"), " ")
        if (t.length > 120) return null
        if (vibeReset.matches(t)) return ""
        vibeStrong.find(t)?.let { m ->
            val v = m.groupValues[1].trim().trimEnd('.', '!', '?', '~')
            if (v.isNotEmpty()) return v
        }
        vibeBe.find(t)?.let { m ->
            val v = m.groupValues[1].trim().trimEnd('.', '!', '?', '~')
            val first = v.lowercase().substringBefore(' ')
            if (first in vibeWords && !v.lowercase().startsWith("a bit ") && !v.lowercase().startsWith("the same")) return v
        }
        return null
    }

    // ------------------------------------------------------------------ safety

    private val crisisHints = listOf(
        "suicide", "suicidal", "kill myself", "killing myself", "end my life", "ending my life", "want to die",
        "wanna die", "want to be dead", "self harm", "self-harm", "selfharm", "cut myself", "cutting myself",
        "hurt myself", "hurting myself", "no reason to live", "better off dead", "don't want to live",
        "dont want to live", "don't want to be alive", "take my own life", "overdose", "kujiua", "nataka kufa",
        "nijiue", "sitaki kuishi", "死にたい", "自殺", "消えたい", "しにたい"
    )

    /** True when a message may mean the user is in danger (forces the safety override in every personality). */
    fun crisis(text: String): Boolean {
        val t = text.lowercase()
        return crisisHints.any { t.contains(it) }
    }

    // ------------------------------------------------------------------ automatic memory

    private val factRules: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("\\bmy name is ([a-z][a-z'-]{1,20}(?: (?!and\\b|but\\b|from\\b|im\\b|i'm\\b|i\\b|is\\b|my\\b)[a-z][a-z'-]{1,20})?)\\b", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Their name is " + m.groupValues[1].split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        },
        Regex("\\bcall me ([a-z][a-z0-9'-]{1,20})\\b", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Likes to be called " + m.groupValues[1].replaceFirstChar { it.uppercase() }
        },
        Regex("\\bi(?:'m| am) (\\d{1,2}) ?(?:years old|year old|yrs old|yrs|yo)\\b", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Is ${m.groupValues[1]} years old"
        },
        Regex("\\bi live in ([a-z][a-z .'-]{1,30}?)(?=[.,!?]|$| and | but )", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Lives in " + m.groupValues[1].trim().replaceFirstChar { it.uppercase() }
        },
        Regex("\\bi(?:'m| am) from ([a-z][a-z .'-]{1,30}?)(?=[.,!?]|$| and | but )", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Is from " + m.groupValues[1].trim().replaceFirstChar { it.uppercase() }
        },
        Regex("\\bmy favou?rite ([a-z ]{2,20}?) is ([^.,!?]{1,40})", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Favourite ${m.groupValues[1].trim().lowercase()}: ${m.groupValues[2].trim()}"
        },
        Regex("\\bmy birthday is ([^.,!?]{3,30})", RegexOption.IGNORE_CASE) to { m: MatchResult ->
            "Birthday: ${m.groupValues[1].trim()}"
        },
        Regex(
            "\\bi(?:'m| am) an? ((?:student|teacher|developer|programmer|coder|designer|gamer|doctor|nurse|engineer|artist|" +
                "musician|writer|footballer|youtuber|streamer|rapper|producer|entrepreneur|photographer|chef)[a-z ]{0,20}?)(?=[.,!?]|$| and | but )",
            RegexOption.IGNORE_CASE
        ) to { m: MatchResult -> "Is a " + m.groupValues[1].trim().lowercase() }
    )

    /** Facts worth remembering automatically ("my name is Ade" → "Their name is Ade"). */
    fun autoFacts(text: String): List<String> {
        if (text.length > 600) return emptyList()
        return factRules.mapNotNull { (rx, f) -> rx.find(text)?.let(f) }.distinct()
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
        "^(?:/image\\s+|(?:(?:please|pls|can you|could you)\\s+)?(?:draw|generate|create|make|paint|design|render)\\s+(?:me\\s+)?(?:an?\\s+)?(?:(?:cool|cute|funny|epic|realistic|anime|cartoon|hd|4k|nice|simple|new)\\s+)?" +
            "(?:image|picture|pic|photo|drawing|illustration|wallpaper|logo|poster|sticker|emoji|avatar|icon|artwork|art|portrait|banner|thumbnail)s?\\s+(?:of\\s+|for\\s+|with\\s+)?" +
            "|(?:please\\s+)?draw\\s+(?:me\\s+)?(?=(?:an?|the|some)\\s))(.+)$",
        RegexOption.IGNORE_CASE
    )

    /** "/image a red fox" or "draw a picture of a red fox" → "a red fox". */
    private val photoEditRx = Regex(
        "^(?:please\\s+|can you\\s+|could you\\s+)?(?:turn|make|transform|convert|change|edit|restyle|redraw|repaint|put|add|remove|give|swap|replace|cartoonify|animate)\\b.*\\b(?:this|it|me|my|photo|picture|pic|image|selfie|him|her|them|background)\\b",
        RegexOption.IGNORE_CASE
    )

    /** With a photo attached: "turn this into anime", "make me a caricature", "remove the background"… */
    private val photoEditHint = Regex(
        "\\b(into|look like|looks like|style|version|background|cartoon|anime|sketch|painting|drawing|caricature|wearing|hair|outfit|remove|add|put|swap|replace|older|younger|redraw|repaint|restyle|cartoonify|animate)\\b",
        RegexOption.IGNORE_CASE
    )

    fun wantsPhotoEdit(text: String): Boolean = photoEditRx.containsMatchIn(text.trim()) && photoEditHint.containsMatchIn(text)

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

    /** Text for the neural voice: [speakable] minus emojis and symbols a voice would read out loud. */
    fun voiceText(md: String): String = speakable(md)
        .replace(Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}\\x{200D}\\x{20E3}\\x{E0020}-\\x{E007F}✦•→←↑↓]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** Plain text for text-to-speech: no Markdown symbols, links or code fences. */
    fun speakable(md: String): String = md
        .replace(Regex("```[\\s\\S]*?```"), " (code block) ")
        .replace(Regex("\\[(\\d+)]"), "")
        .replace(Regex("!\\[[^\\]]*]\\([^\n]*?\\)(?=\\s|$)"), " ")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("[*_#`>|~]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}
