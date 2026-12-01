package com.example.voice

/** Studio FX preset names understood by `assets/mobs3d/voice.js`. */
object VoiceFx {
    const val STUDIO = "studio"      // shared EQ + de-esser + comp + limiter
    const val CAVERN = "cavern"      // + cavern reverb + −1 octave sub layer (MAGIN-X, Herobrine)
    const val ABYSS = "abyss"        // heavier cavern + sub + rumble (Warden)
    const val GLITCH = "glitch"      // 4 kHz presence + slapback echo (Entity 303)
    const val SHIMMER = "shimmer"    // chorus + shimmer (Allay)
    const val DRAGON = "dragon"      // chorus + shimmer + light sub (Ender Dragon)
    const val BONE = "bone"          // dry, bright, a little click (Skeleton)
}

/**
 * The 12-voice cast. One row per character: Edge neural voice (online, primary), Kokoro voice
 * (offline pack), Polly voice (StreamElements fallback), prosody, studio FX and the 3D rig facts the
 * jaw-sync engine needs. Ranks are the power hierarchy shown in the 🧠 Brains drawer.
 */
enum class VoiceCharacter(
    val id: String,
    val displayName: String,
    val emoji: String,
    val rank: Int,
    val edgeVoice: String,
    val rate: String,
    val pitch: String,
    val kokoroVoice: String,
    val kokoroSpeed: Double,
    val pollyVoice: String,
    val fx: String,
    /** True = hinged jaw in 3D (jaw lerp); false = head tilt / squash / glow only. */
    val jawed: Boolean,
    /** Android TextToSpeech last-resort prosody. */
    val ttsPitch: Float,
    val ttsRate: Float,
    val villain: Boolean = false
) {
    MAGIN_X("magin", "MAGIN-X", "🤖", 1, "en-US-ChristopherNeural", "-3%", "-4Hz", "am_michael", 0.95, "Matthew", VoiceFx.CAVERN, true, 0.62f, 1.0f),
    HEROBRINE("herobrine", "Herobrine", "⚡", 2, "en-GB-RyanNeural", "-8%", "-7Hz", "bm_george", 0.88, "Brian", VoiceFx.CAVERN, true, 0.6f, 0.92f, villain = true),
    ENTITY_303("e303", "Entity 303", "🩸", 3, "en-US-AndrewNeural", "+8%", "-2Hz", "am_puck", 1.1, "Joey", VoiceFx.GLITCH, true, 0.8f, 1.1f, villain = true),
    TWIN("twin", "Player Twin", "🪞", 4, "en-US-GuyNeural", "+4%", "+0Hz", "am_fenrir", 1.05, "Justin", VoiceFx.STUDIO, true, 1.0f, 1.05f),
    WARDEN("warden", "Warden", "🫀", 5, "en-US-EricNeural", "-14%", "-14Hz", "am_onyx", 0.85, "Matthew", VoiceFx.ABYSS, true, 0.5f, 0.85f),
    DRAGON("dragon", "Ender Dragon", "🐉", 6, "en-GB-SoniaNeural", "-10%", "-10Hz", "bf_emma", 0.85, "Amy", VoiceFx.DRAGON, true, 0.7f, 0.85f),
    GOLEM("golem", "Iron Golem", "🛡️", 7, "en-ZA-LukeNeural", "-6%", "-6Hz", "bm_fable", 0.9, "Russell", VoiceFx.STUDIO, false, 0.7f, 0.9f),
    CREEPER_S("creeper_s", "Sunglasses Creeper", "😎", 8, "en-US-SteffanNeural", "-2%", "-2Hz", "am_echo", 0.95, "Joey", VoiceFx.STUDIO, false, 0.9f, 0.96f),
    SKELETON("skeleton", "Skeleton", "💀", 9, "en-AU-WilliamNeural", "+6%", "+2Hz", "bm_lewis", 1.05, "Russell", VoiceFx.BONE, true, 1.05f, 1.06f),
    CREEPER_W("creeper_w", "Wild Creeper", "💥", 10, "en-US-RogerNeural", "+12%", "+4Hz", "am_liam", 1.15, "Justin", VoiceFx.STUDIO, false, 1.15f, 1.18f),
    ALLAY("allay", "Allay", "💙", 11, "en-US-EmmaNeural", "+6%", "+10Hz", "af_heart", 1.05, "Ivy", VoiceFx.SHIMMER, false, 1.4f, 1.06f),
    VILLAGER("villager", "Villager", "🧑‍🌾", 12, "en-IE-ConnorNeural", "+2%", "+0Hz", "bm_daniel", 1.0, "Geraint", VoiceFx.STUDIO, false, 1.1f, 1.0f);

    companion object {
        fun of(id: String?): VoiceCharacter? = entries.firstOrNull { it.id == id }
        val ranked: List<VoiceCharacter> get() = entries.sortedBy { it.rank }
    }
}
