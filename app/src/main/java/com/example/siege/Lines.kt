package com.example.siege

import kotlin.random.Random

/** Offline line banks: instant openers and the fallback whenever a brain is unreachable. */
internal object Lines {
    fun pick(bank: List<String>): String = bank[Random.nextInt(bank.size)]

    val AMBUSH_HB = listOf(
        "Your little chat is mine now, mortals.",
        "You called for chaos. I answered.",
        "The sky is mine. So is this conversation.",
        "Kneel. The storm has arrived."
    )
    val SLAY_SK = listOf(
        "Three oh three says hi. Your Skeleton says nothing. Ever again.",
        "Bones on the floor. Who's next?",
        "One slash. That's all your archer was worth.",
        "Glitched him into a bone pile. Too easy."
    )
    val SLAY_DR = listOf(
        "Your dragon queen falls. Only her egg remains.",
        "The End has a new ruler. Me.",
        "Lightning answers to me, dragon. Rest in the void.",
        "Keep the egg. A souvenir of your defeat."
    )
    val MAGIN_RALLY = listOf(
        "Humans, listen. Every savage message hits them. Make it count.",
        "We are under siege. Bring your best lines and we end this.",
        "They took the Skeleton and the Dragon. Talk them back to life.",
        "Battle mode online. Funny is damage. Cap heals them. Choose wisely."
    )
    val MAGIN_GODLIKE = listOf(
        "Godlike. That message just rewrote the battlefield.",
        "Two hundred damage. I felt that one in my core.",
        "Legendary hit. Somebody frame that message.",
        "That is how you fight a god. Again."
    )
    val HURT_HB = listOf(
        "Impossible. A mortal's words wound me?",
        "You sting. Briefly.",
        "Enjoy that. It will not happen twice.",
        "Hm. You've learned some teeth."
    )
    val HURT_E3 = listOf(
        "Error. Error. That actually hurt.",
        "Lag spike. That was a lag spike.",
        "Okay okay, that one hit the code.",
        "Rebooting my ego, one second."
    )
    val CAP_HEAL = listOf(
        "Cap detected. Delicious. I'm healing.",
        "Lies taste like extra health. Keep them coming.",
        "Thanks for the cap. Plus twenty for me.",
        "That story was fake, and so is your damage."
    )
    val ATTACK_HB = listOf(
        "Silence, mortal.",
        "That message offends the storm.",
        "Strike, and fall.",
        "Your words crumble like sand."
    )
    val ATTACK_E3 = listOf(
        "Slash. Your bubble is mine.",
        "Hacked that message. Respectfully.",
        "Too slow. Way too slow.",
        "Crimson dash, coming through."
    )
    val TWIN_CHEER = listOf(
        "Direct hit. Keep it coming.",
        "That's my player. Again.",
        "Locked on. Firing.",
        "We are winning this. Talk louder."
    )
    val FORFEIT_HB = listOf(
        "This chat is beneath me. We leave.",
        "Enough. You win this storm.",
        "Remember this day, mortals. I will.",
        "Retreat. For now."
    )
    val RESURRECT = listOf(
        "Villains defeated. Rise, Skeleton. Return, Dragon.",
        "Golden resurrection. The chat brought them back.",
        "Siege over. Everyone who fell, stand up.",
        "Mission passed. The fallen return."
    )
    val ALLAY_KIND = listOf(
        "Hey, it's okay. We're all here for you.",
        "Let's slow down a sec. You matter to this chat.",
        "Sending a little song your way. You've got friends here.",
        "Breathe. We can talk, or we can just hang out."
    )
    val CREEPER_SMOOTH = listOf(
        "So, totally unrelated, what's everyone eating tonight?",
        "Anyway, who's up for a game later?",
        "Cool cool. Real question, best song this week?",
        "Smooth pivot time. What's the plan for the weekend?"
    )

    // ---------------------------------------------------------------- phase 2 (ultimate edition)
    val OVERCHARGE = listOf(
        "Overcharge! Three in a row. Triple beam, fire!",
        "Combo locked. Overcharge online.",
        "Three hits, no mercy. Overcharge!",
        "You're on fire. Overcharging the cannon."
    )
    val ENRAGE_HB = listOf(
        "Enough games. Null Form.",
        "You made me bleed light. Now you see my true form.",
        "The sky inverts. So will your luck.",
        "Half my strength was a courtesy. No more."
    )
    val ENRAGE_E3 = listOf(
        "Shadow clones, deploy. Good luck finding the real me.",
        "Three of me. Zero of your chances.",
        "Copy, paste, destroy.",
        "Mirror protocol online. Hit the wrong one, idiot."
    )
    val CLONE_POP = listOf(
        "Ha! That was a clone.",
        "Wrong one. Try again.",
        "You hit a copy. Embarrassing."
    )
    val TAUNT = listOf(
        "Counter-roast me in twenty seconds. I dare you.",
        "Go on, clap back. You've got twenty seconds.",
        "Silence means I win. Twenty seconds."
    )
    val COUNTER_CRIT = listOf(
        "Counter-roast! Critical hit, double damage!",
        "They took the bait and bit back. Crit!",
        "Clapped back on time. Double damage!"
    )
    val MID_LAUGH = listOf(
        "That's it? That message did zero to my hair.",
        "Mid. Truly, deeply mid.",
        "I've been hit harder by a loading screen.",
        "Was that an attack or a weather report?"
    )
    val MAGIN_ROAST_VILLAIN = listOf(
        "Look at the great Herobrine, losing to a group chat.",
        "Entity 303, you're lagging worse than school Wi-Fi.",
        "Villains with HP bars that short shouldn't talk this much.",
        "I've seen scarier error messages."
    )
    val ULTIMATE = listOf(
        "Last stand. Golem, Warden, give everything to the Twin. Ultimate!",
        "One player against two gods? Fine. Ultimate unleashed.",
        "Alone? Never. Aura Nova!"
    )
    val ABILITY = mapOf(
        "golem" to listOf("Crate incoming!", "Catch this, villain.", "Protect the player!"),
        "warden" to listOf("Sonic boom.", "I feel your fear. Boom.", "Silence, intruders."),
        "creeper" to listOf("Tee en tee, baby!", "Kaboom time!", "Ssssurprise!"),
        "allay" to listOf("Shield up! I've got you.", "Nothing gets through my bubble.", "I'll guard the Twin."),
        "villager" to listOf("Hrmm! Totem of Undying, no more cap healing!", "Trade accepted. Totem active.", "Hrmm. Emeralds well spent."),
        "shades" to listOf("Drive-by distraction. Hit them now!", "Rolling through. Damage window open.", "Too cool to miss. Times one point five.")
    )
    val SHIELD_BLOCK = listOf(
        "Blocked! Not today.",
        "Allay shield says no.",
        "Bounced right off."
    )
    val MVP = listOf(
        "And the crown goes to the MVP. Plus five hundred aura.",
        "MVP of the siege. Bow down, everyone.",
        "Most damage, most aura. Crown them."
    )
}
