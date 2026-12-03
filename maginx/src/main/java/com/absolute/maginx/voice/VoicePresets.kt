package com.absolute.maginx.voice

/**
 * Preset voices for MAGIN X. Every preset is a Microsoft Edge neural voice (human-sounding, free, no key)
 * tuned with its own speed and pitch, plus an Amazon Polly backup voice and Android-TTS settings for
 * the offline last resort. All voices are original tunings: no real actor's voice is copied.
 */
data class VoicePreset(
    val id: String,
    val name: String,
    val emoji: String,
    val desc: String,
    val edgeVoice: String,
    /** Edge prosody, e.g. "-10%" (slower) / "+8%" (faster). */
    val rate: String,
    /** Edge prosody, e.g. "-12Hz" (deeper) / "+2Hz" (brighter). */
    val pitch: String,
    val polly: String,
    val ttsPitch: Float,
    val ttsRate: Float,
    val sample: String,
    /** Swahili voice used automatically when a reply is mostly Kiswahili. */
    val swahiliVoice: String = "sw-KE-RafikiNeural"
)

object VoicePresets {
    const val AUTO = "auto"

    val all: List<VoicePreset> = listOf(
        VoicePreset(
            "magin", "MAGIN X", "✦", "Warm, confident, natural",
            "en-US-AndrewNeural", "+0%", "+0Hz", "Matthew", 1.0f, 1.0f,
            "Hey, it's MAGIN X. Ask me anything, or just talk. I'm all ears."
        ),
        VoicePreset(
            "shadow", "Shadow Monarch", "🗡️", "Deep, calm, dominant aura",
            "en-US-ChristopherNeural", "-10%", "-12Hz", "Brian", 0.72f, 0.88f,
            "Arise. Fear is just a level you haven't cleared yet. Stand up, and follow my lead."
        ),
        VoicePreset(
            "bestie", "Bestie", "💖", "Bright, expressive, fun",
            "en-US-AvaNeural", "+4%", "+2Hz", "Joanna", 1.12f, 1.04f,
            "Okay wait, tell me everything. I'm so ready for this tea!",
            swahiliVoice = "sw-KE-ZuriNeural"
        ),
        VoicePreset(
            "calm", "Calm Guide", "🌙", "Soft, slow and soothing",
            "en-US-EmmaNeural", "-8%", "-2Hz", "Joanna", 0.98f, 0.88f,
            "Take a slow breath in. And out. I'm here, and we'll figure this out together.",
            swahiliVoice = "sw-KE-ZuriNeural"
        ),
        VoicePreset(
            "hype", "Hype Sensei", "🔥", "Fast, energetic, savage",
            "en-US-SteffanNeural", "+10%", "+2Hz", "Joey", 1.08f, 1.12f,
            "Bro, you call that a plan? Okay, jokes aside, here's how we fix it. Let's go!"
        ),
        VoicePreset(
            "gent", "British Gentleman", "🎩", "Polished and witty",
            "en-GB-RyanNeural", "-2%", "-2Hz", "Brian", 0.95f, 0.98f,
            "Splendid question. Allow me to explain, briefly and brilliantly."
        ),
        VoicePreset(
            "lady", "British Lady", "👑", "Elegant and clear",
            "en-GB-SoniaNeural", "+0%", "+0Hz", "Amy", 1.05f, 1.0f,
            "Right then. Let's sort this out properly, shall we?",
            swahiliVoice = "sw-KE-ZuriNeural"
        ),
        VoicePreset(
            "kenya_m", "Kenyan · Chilemba", "🇰🇪", "Kenyan English, male",
            "en-KE-ChilembaNeural", "+0%", "+0Hz", "Matthew", 0.95f, 1.0f,
            "Sasa! Karibu. Tell me what you need, and we sort it out together."
        ),
        VoicePreset(
            "kenya_f", "Kenyan · Asilia", "🇰🇪", "Kenyan English, female",
            "en-KE-AsiliaNeural", "+0%", "+0Hz", "Joanna", 1.08f, 1.0f,
            "Habari! I'm here. What are we working on today?",
            swahiliVoice = "sw-KE-ZuriNeural"
        ),
        VoicePreset(
            "swahili", "Kiswahili · Rafiki", "🌍", "Speaks Kiswahili",
            "sw-KE-RafikiNeural", "+0%", "+0Hz", "Matthew", 0.95f, 1.0f,
            "Habari yako! Mimi ni MAGIN X. Niko hapa kukusaidia."
        ),
        VoicePreset(
            "story", "Storyteller", "📖", "Rich, cinematic narrator",
            "en-US-GuyNeural", "-6%", "-4Hz", "Matthew", 0.9f, 0.92f,
            "Long ago, in a city of neon and rain, one voice changed everything."
        ),
        VoicePreset(
            "villain", "Dark Villain", "😈", "Cold, slow, menacing",
            "en-GB-ThomasNeural", "-12%", "-16Hz", "Brian", 0.65f, 0.85f,
            "You came all this way. How adorable. Now listen very carefully."
        )
    )

    fun byId(id: String): VoicePreset? = all.firstOrNull { it.id == id }

    /** "Auto" picks a voice that suits the personality. */
    fun forPersona(personaId: String): VoicePreset = byId(
        when (personaId) {
            "mentor" -> "shadow"
            "roast" -> "hype"
            "psychology" -> "calm"
            "learning" -> "bestie"
            "story" -> "story"
            else -> "magin"
        }
    ) ?: all.first()

    fun resolve(choice: String, personaId: String): VoicePreset =
        if (choice == AUTO) forPersona(personaId) else byId(choice) ?: forPersona(personaId)

    private val swahiliWords = setOf(
        "na", "ni", "wa", "ya", "kwa", "za", "la", "sana", "wewe", "mimi", "yako", "yangu", "habari", "karibu",
        "asante", "hii", "hiyo", "kuna", "kama", "lakini", "pia", "sasa", "leo", "kesho", "nini", "vipi", "kweli",
        "rafiki", "sawa", "pole", "nzuri", "kazi", "maisha", "watu", "mtu", "hapa", "huko", "kwamba", "ndio",
        "hapana", "niko", "uko", "tuko", "nataka", "unataka", "naweza", "unaweza", "kufanya", "kusaidia", "jambo"
    )

    /** True when a reply is mostly Kiswahili, so an English voice would mangle it. */
    fun looksSwahili(text: String): Boolean {
        val words = Regex("[a-zA-Z']+").findAll(text.lowercase()).map { it.value }.toList()
        if (words.size < 3) return false
        val hits = words.count { it in swahiliWords }
        return hits * 100 / words.size >= 22
    }

    /** Splits text for streaming playback: a short first piece (fast start), then bigger pieces. */
    fun chunks(text: String, firstMax: Int = 220, max: Int = 450): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            val limit = if (out.isEmpty()) firstMax else max
            if (rest.length <= limit) { out += rest; break }
            val window = rest.take(limit + 1)
            var cut = maxOf(window.lastIndexOf(". "), window.lastIndexOf("! "), window.lastIndexOf("? "))
            if (cut < limit / 3) cut = maxOf(window.lastIndexOf(", "), window.lastIndexOf("; "), window.lastIndexOf(": "))
            if (cut < limit / 3) cut = window.lastIndexOf(' ')
            if (cut <= 0) cut = limit - 1
            out += rest.take(cut + 1).trim()
            rest = rest.drop(cut + 1).trim()
        }
        return out.filter { it.isNotBlank() }
    }
}
