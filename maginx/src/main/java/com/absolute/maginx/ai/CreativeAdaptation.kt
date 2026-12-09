package com.absolute.maginx.ai

/** Small per-turn craft guidance; it does not change the owner's PSYCHOROAST constants. */
object CreativeAdaptation {
    private val explicitRoast = Regex("(?i)\\b(roast|roasting|diss|comeback|clap.?back|insult|savage|burn (?:him|her|them|me|this))\\b")
    private val support = Regex("(?i)\\b(sad|anxious|lonely|depressed|griev(?:ing|e)|hurt(?:ing)?|trauma|suicid|self.harm|abuse|afraid|panic)\\b")
    fun rule(persona: String, text: String, previous: String = ""): String = when (persona) {
        "coder" -> "CODING CRAFT FOR THIS TURN: Follow the requested language, platform and existing project conventions. " +
            "Provide complete usable code when asked, not pseudocode or fabricated APIs. Diagnose from the actual error and evidence; " +
            "ask for missing essential context rather than guessing. Include minimal relevant tests or verification steps, " +
            "and be explicit about what was not run. Never claim a file was changed or a command succeeded without tool evidence."
        "story" -> "STORY CRAFT FOR THIS TURN: Stay consistent with the conversation. Honor the requested length and style; " +
            "write the scene itself. Avoid generic openings, forced twists, obligatory headings and repeated catchphrases. " +
            "In a continuation, use established characters, relationships and events rather than starting over."
        "psychoroast" -> {
            val invited = explicitRoast.containsMatchIn(text) || (text.trim().length < 80 && explicitRoast.containsMatchIn(previous))
            if (support.containsMatchIn(text) || PromptBuilder.crisis(text))
                "SITUATION: Respond with care and practical support; do not roast vulnerability. Separate observations from guesses and do not diagnose."
            else if (invited)
                "SITUATION: A roast was requested. Use the user's stated details and chosen intensity; target behavior, not protected traits. " +
                    "Do not invent receipts or present a guess about someone's motives as fact. Match the requested length and tone."
            else "SITUATION: Adapt to the request: provide psychological insight or a practical reply when asked. " +
                "Do not force a roast or an elaborate template onto an ordinary question. Separate observation from interpretation; never diagnose."
        }
        else -> ""
    }
}
