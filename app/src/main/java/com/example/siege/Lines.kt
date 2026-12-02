package com.example.siege

import kotlin.random.Random

/** Offline line banks: instant openers and the fallback whenever a brain is unreachable. */
internal object Lines {
    /** No-repeat shuffle-bag pick (every line once before any repeats). */
    fun pick(bank: List<String>): String = com.example.ai.brains.Variety.pick(bank)

    val AMBUSH_HB = listOf(
        "Did you think the sky was empty? Look up.",
        "I have walked a thousand worlds. Yours is next.",
        "Mortals, your chat has a new owner.",
        "Your little chat is mine now, mortals.",
        "You called for chaos. I answered.",
        "The sky is mine. So is this conversation.",
        "Kneel. The storm has arrived."
    )
    val SLAY_SK = listOf(
        "Rattle rattle, game over.",
        "Your archer missed his last chance.",
        "Bone pile delivered. Signature required.",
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
        "Every roast is a weapon now. Aim well.",
        "Do not feed them cap. Feed them facts.",
        "Group chat, assemble. We fight with words.",
        "Humans, listen. Every savage message hits them. Make it count.",
        "We are under siege. Bring your best lines and we end this.",
        "They took the Skeleton and the Dragon. Talk them back to life.",
        "Battle mode online. Funny is damage. Cap heals them. Choose wisely."
    )
    val MAGIN_GODLIKE = listOf(
        "Put that message in a museum.",
        "That was not a message. That was a meteor.",
        "Godlike. That message just rewrote the battlefield.",
        "Two hundred damage. I felt that one in my core.",
        "Legendary hit. Somebody frame that message.",
        "That is how you fight a god. Again."
    )
    val HURT_HB = listOf(
        "A scratch. Merely a scratch.",
        "You will regret finding your voice.",
        "That word cut deeper than steel.",
        "Impossible. A mortal's words wound me?",
        "You sting. Briefly.",
        "Enjoy that. It will not happen twice.",
        "Hm. You've learned some teeth."
    )
    val HURT_E3 = listOf(
        "Segmentation fault in my pride.",
        "Who patched the humans? That hurt.",
        "Ow. Okay. Respect. Still evil though.",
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
        "Thunder corrects your grammar.",
        "Mortal words, mortal consequences.",
        "Silence, mortal.",
        "That message offends the storm.",
        "Strike, and fall.",
        "Your words crumble like sand."
    )
    val ATTACK_E3 = listOf(
        "Ctrl X on that message.",
        "Your bubble just blue-screened.",
        "Slash. Your bubble is mine.",
        "Hacked that message. Respectfully.",
        "Too slow. Way too slow.",
        "Crimson dash, coming through."
    )
    val TWIN_CHEER = listOf(
        "Charging the next shot. Keep feeding me bars.",
        "That's the voice of a champion.",
        "Beam's hot. Say something legendary.",
        "Direct hit. Keep it coming.",
        "That's my player. Again.",
        "Locked on. Firing.",
        "We are winning this. Talk louder."
    )
    val FORFEIT_HB = listOf(
        "The storm retreats. But storms return.",
        "You fought well. For mortals.",
        "This chat is beneath me. We leave.",
        "Enough. You win this storm.",
        "Remember this day, mortals. I will.",
        "Retreat. For now."
    )
    val RESURRECT = listOf(
        "The golden beam answers. Welcome back, friends.",
        "Bones reassemble, the egg cracks. We are whole again.",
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
        "shades" to listOf("Drive-by distraction. Hit them now!", "Rolling through. Damage window open.", "Too cool to miss. Times one point five."),
        "dragon" to listOf("Feel the End, villain.", "From the sky, for the humans!", "My beam, your doom."),
        "skeleton" to listOf("Three arrows, zero misses.", "Rattle rattle, take that!", "Headshot. Bone-afide.")
    )
    val SHIELD_BLOCK = listOf(
        "Blocked! Not today.",
        "Allay shield says no.",
        "Bounced right off."
    )
    /** You dropped to 0 HP: your Player Twin covers you until you revive. */
    val TWIN_COVER = listOf(
        "You're down! I've got you, hold the line.",
        "Stay back, I'll cover you. Thirty seconds.",
        "They got you? Not on my watch.",
        "Breathe. I'm tanking for both of us."
    )
    val MVP = listOf(
        "And the crown goes to the MVP. Plus five hundred aura.",
        "MVP of the siege. Bow down, everyone.",
        "Most damage, most aura. Crown them."
    )

    /** Every offline line in this object (the ability map included). */
    fun count(): Int = listOf(
        AMBUSH_HB, SLAY_SK, SLAY_DR, MAGIN_RALLY, MAGIN_GODLIKE, HURT_HB, HURT_E3, CAP_HEAL, ATTACK_HB, ATTACK_E3,
        TWIN_CHEER, FORFEIT_HB, RESURRECT, ALLAY_KIND, CREEPER_SMOOTH, OVERCHARGE, ENRAGE_HB, ENRAGE_E3, CLONE_POP,
        TAUNT, COUNTER_CRIT, MID_LAUGH, MAGIN_ROAST_VILLAIN, ULTIMATE, SHIELD_BLOCK, MVP
    ).sumOf { it.size } + ABILITY.values.sumOf { it.size }
}
