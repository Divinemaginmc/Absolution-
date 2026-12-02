package com.example.siege

import com.example.voice.VoiceCharacter

/**
 * 📚 Phase 3 offline line banks (with [Lines] that's 200+ curated lines). They answer instantly
 * when a character's own brain is unreachable or offline, so the battle never goes quiet.
 */
internal object SiegeLineBank {

    val teamHb = listOf(
        "Three oh three, strike through the gap. I'll hold the storm.",
        "Lightning wall up. Go, my glitched friend.",
        "Behind my wall, three oh three. Make it hurt.",
        "The storm shields you. Now slash.",
        "Stand behind the thunder, partner. Your turn.",
        "No mortal word passes this wall."
    )
    val armorHb = listOf(
        "Storm armour. Your words now land at half strength.",
        "Feel that? Your hits are whispers now.",
        "Twenty seconds of thunder plating. Try harder, mortals.",
        "Armoured by the sky itself. Good luck.",
        "Half damage. Full disappointment."
    )
    val doubleE3 = listOf(
        "Double team! That message never stood a chance.",
        "Me and the big guy, same target. Unlucky.",
        "Two villains, one bubble, zero survivors.",
        "Combo attack. Clap back if you dare.",
        "Tag team special on that weak message.",
        "Herobrine holds it, I slash it. Teamwork."
    )
    val wallHold = listOf(
        "Your words break on my wall like rain.",
        "The wall holds. As do I.",
        "Lightning eats your little message.",
        "Absorbed. Pathetic.",
        "You struck thunder. Thunder wins."
    )
    val twinBack = listOf(
        "Talk all you want. My player's coming for you.",
        "You picked the wrong chat, villain.",
        "Payback's loading. Watch this.",
        "Nobody roasts my player but my player.",
        "Bold words from someone with half a health bar.",
        "Keep talking. Every word makes our comeback louder."
    )
    val shadesBurn = listOf(
        "Ouch. That one's going on the highlight reel.",
        "Smooth. Like butter. Painful butter.",
        "Should've stayed in the Nether, big guy.",
        "That hit had style. You didn't.",
        "Cool message, hot damage. Classic."
    )
    val villainBanter = listOf(
        "Stop flinching, partner. They're only words.",
        "You let a group chat hurt you? Embarrassing.",
        "Get up. We have a chat to conquer.",
        "Pathetic mob. Is that all your village has?",
        "A Golem's crate? Adorable.",
        "Blocked? Lucky. It won't happen twice.",
        "I will remember this, little Allay.",
        "Fine. Round two."
    )
    val echo = listOf(
        "You heard my player. Say it louder for the villains in the back!",
        "Megaphone on. That's the energy we need.",
        "Every word of that, double damage. Facts.",
        "That's what I'm talking about! Again!",
        "Amplifying. Villains, you felt that one.",
        "My player speaks, the sky listens."
    )
    private val ghostSk = listOf(
        "Avenge my bones, archers of the chat.",
        "I can't hold a bow anymore. You can still hit them.",
        "Entity three oh three. Remember that name. End it.",
        "From the bone pile, I'm still rattling for you.",
        "Bring me back. Win this.",
        "My last arrow is your next message."
    )
    private val ghostDr = listOf(
        "The End remembers. Defeat Herobrine and wake me.",
        "My egg is warm. Your victory will hatch it.",
        "A queen falls, but never forever.",
        "Win, and I will fly again.",
        "Herobrine stole my sky. Take it back.",
        "From the void, I believe in you."
    )
    fun ghost(ch: VoiceCharacter): List<String> = if (ch == VoiceCharacter.SKELETON) ghostSk else ghostDr

    fun abilitySituation(who: String, villain: String, dmg: Int): String = when (who) {
        "golem" -> "You rip a supply crate off the stack and hurl it at $villain for $dmg damage. Gentle giant, few words."
        "warden" -> "You sense the villains' heartbeats and unleash a Sonic Boom at $villain for $dmg damage, shoving every crate. Heavy, primal."
        "creeper" -> "You charge in, explode with TNT and launch a crate into $villain for $dmg damage. Hyper and chaotic."
        "allay" -> "You raise a glowing shield bubble around the Player Twin; it will block the next villain attack. Sweet and brave."
        "villager" -> "You trade emeralds for a Totem of Undying: the villains' next cap heal is blocked. Hrmm, comic."
        "dragon" -> "You circle the sky above the chat, then dive and breathe an End beam at $villain for $dmg damage. Ancient, regal, fighting for the humans."
        "skeleton" -> "You nock three arrows from the lane and rattle a volley into $villain for $dmg damage. Cocky, bony jokes."
        else -> "You roll through in a lowrider drive-by: villains look away and every hit does one and a half times damage for 30 seconds. Smooth."
    }

    /** Total offline lines across both banks (for the drawer / tests). */
    fun total(): Int = teamHb.size + armorHb.size + doubleE3.size + wallHold.size + twinBack.size + shadesBurn.size +
        villainBanter.size + echo.size + ghostSk.size + ghostDr.size + Lines.count()
}
