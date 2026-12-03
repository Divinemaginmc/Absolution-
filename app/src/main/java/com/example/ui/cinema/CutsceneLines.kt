package com.example.ui.cinema

/**
 * 🎬🗣️ Who speaks in each cutscene: a situation for the mob's own Groq brain plus a bank fallback.
 * Speaker ids = VoiceCharacter ids (magin, herobrine, e303, twin, warden, dragon, golem, creeper_s,
 * skeleton, creeper_w, allay, villager). The wolf has no voice: its cut is pure action.
 *
 * Lines SiegeEngine already speaks at that moment (slay, enrage, forfeit) are NOT repeated here: these
 * are the extra reactions that make the scene talk.
 */
object CutsceneLines {

    data class Beat(val who: String, val situation: String, val bank: List<String>)

    private fun villainName(id: String) = if (id == "e303") "Razz" else "Vael"
    private fun other(id: String) = if (id == "e303") "herobrine" else "e303"

    /** 0–3 beats for [kind]; [a]/[b] = actors (villain ids), [name] = player / MVP name. */
    fun script(kind: String, a: String = "", b: String = "", name: String = ""): List<Beat> {
        val v = if (a == "e303" || a == "herobrine") a else "herobrine"
        // v-2:4: the 40-per-kind line bank (assets) replaces the short inline lists when it's loaded.
        val values = mapOf("name" to name, "villain" to villainName(v), "partner" to villainName(other(v)))
        return beats(kind, v, name).map { beat ->
            val bank = com.example.engine.cinema.LineBank.lines(kind, beat.who, values)
            if (bank.isEmpty()) beat else beat.copy(bank = bank)
        }
    }

    private fun beats(kind: String, v: String, name: String): List<Beat> {
        val who = name.ifBlank { "the squad" }
        return when (kind) {
            "ambush" -> listOf(
                Beat("magin", "Cutscene: Vael and Razz just dropped into the chat to ambush everyone. Rally the squad in one short battle cry.",
                    listOf("Squad, up! Every roast is a weapon now.", "They picked the wrong chat. Roast them into the void.", "Villains on the lane. Phones up, roasts loaded!")),
            )
            "killSkeleton" -> listOf(
                Beat("magin", "Cutscene: Razz just shattered Rattles into a bone pile. React with grief turned into fury, one line.",
                    listOf("Not Rattles. Avenge him, squad.", "You broke my archer. Now I break you.", "Bone pile today, revenge tonight.")),
                Beat("twin", "Cutscene: Rattles just died. You're the player's Twin. Promise payback, one line.",
                    listOf("I'll finish what he started.", "He covered me a hundred times. My turn.", "Rest, bone boy. I've got this.")),
            )
            "killDragon" -> listOf(
                Beat("magin", "Cutscene: Vael just killed Nyxara, our ally. React in one line.",
                    listOf("Nyxara fell. Vael pays for that.", "Only the egg is left. We fight for it.", "He grounded our dragon. Ground him.")),
                Beat("warden", "Cutscene: Nyxara just died. You're Thrum. One low furious line.",
                    listOf("I felt that fall. Someone pays.", "The ground shook. Now he shakes.", "Nyxara gone. Thrum awake.")),
            )
            "beatTwin" -> listOf(
                Beat(v, "Cutscene: you just landed a brutal move on the player's Twin and their HP dropped. Gloat in one short line.",
                    if (v == "e303") listOf("Glitched you. Again.", "Your twin bleeds pixels.", "Stay down. It's faster.", "Error 303: you.")
                    else listOf("Kneel. It suits you.", "Your copy breaks easier than you.", "Lightning remembers your name.", "That was the gentle one.")),
                Beat("twin", "Cutscene: a villain just smashed you, the player's Twin, but you're still standing. One defiant line.",
                    listOf("That all you got?", "Still standing. Try harder.", "I learned that move. Thanks.", "Ow. Okay. My turn.")),
            )
            "doubleTeam" -> listOf(
                Beat("e303", "Cutscene: you and Vael just double-teamed the player's Twin. One smug teamwork line.",
                    listOf("Two of us. One of you. Maths.", "Teamwork makes the screen dark.", "Vael, your turn to laugh.")),
                Beat("herobrine", "Cutscene: you and Razz just double-teamed the Twin. Answer your partner in one line.",
                    listOf("Together we're a storm.", "Fall twice, cry once.", "Nice glitch. My lightning was better.")),
            )
            "transform" -> listOf(
                Beat(v, "Cutscene: you just transformed into your RAGE form at low health. One terrifying line.",
                    if (v == "e303") listOf("Now I stop holding back.", "Rage form loaded. Your chat isn't.", "Corruption complete.")
                    else listOf("Null form. No more mercy.", "You woke the real me.", "Now the sky is mine.")),
                Beat("magin", "Cutscene: a villain just entered rage form. Warn the squad, one line.",
                    listOf("He's enraged. Hit harder, not faster.", "Rage form! Shields up, roasts sharp.", "That's their last form. Finish it.")),
            )
            "stagger" -> listOf(
                Beat(v, "Cutscene: a GODLIKE roast from $who just staggered you. One shocked, wounded line.",
                    listOf("Who taught them that?", "That... actually hurt.", "Impossible. A mortal did this?", "My ears. My pride.")),
            )
            "twinDown" -> listOf(
                Beat(v, "Cutscene: the player's Twin just hit 0 HP and fell. One cruel victory line.",
                    listOf("Down goes the copy.", "Thirty seconds of silence. Enjoy.", "Even your twin quit.")),
                Beat("allay", "Cutscene: the player's Twin fell. You're Lumi, promise to bring them back, one gentle line.",
                    listOf("Hold on, I've got you.", "Thirty seconds. I'll keep you warm.", "Breathe. You're coming back.")),
            )
            "defeat" -> listOf(
                Beat("magin", "Cutscene: $who landed the final hit and ${villainName(v)} is defeated. Celebrate in one line.",
                    listOf("$who, that was legendary.", "Villain down! Chat saved.", "That's how this squad roasts.")),
                Beat(other(v), "Cutscene: your partner ${villainName(v)} was just defeated. One bitter line.",
                    listOf("This isn't over.", "Enjoy it. It won't last.", "We'll be back, louder.")),
            )
            "mvp" -> listOf(
                Beat("twin", "Cutscene: $who is the battle MVP. You're the Twin, hype them in one line.",
                    listOf("$who carried. Bow down.", "MVP! Plus five hundred aura!", "Top damage. Top drip.")),
                Beat("villager", "Cutscene: $who won MVP. You're Barto, one amazed hrmm line.",
                    listOf("Hrmm! Legend!", "Hrmm, aura gems for $who!", "Hrrrmm! The hero!")),
            )
            "escape" -> listOf(
                Beat("herobrine", "Cutscene: you and Razz retreat through a portal. One ominous parting line.",
                    listOf("We will return.", "Sleep lightly, chat.", "This was a rehearsal.")),
            )
            "golem" -> listOf(Beat("golem", "Micro cutscene: you throw a crate and heal the squad. One sturdy line.", listOf("Iron holds.", "Patch up, team.", "Crate delivery!")))
            "warden" -> listOf(Beat("warden", "Micro cutscene: your Sonic Boom pierces the villain's wall. One rumbling line.", listOf("Hear this.", "Silence breaks now.", "Feel the boom.")))
            "creeper" -> listOf(Beat("creeper_w", "Micro cutscene: you run at the villain and explode. One frantic line.", listOf("Sssurprise!", "Kaboom time!", "Hugs!")))
            "shades" -> listOf(Beat("creeper_s", "Micro cutscene: drive-by roast from your car. One cool line.", listOf("Stay cool, villain.", "Drive-by, baby.", "Shades on, damage up.")))
            "allay" -> listOf(Beat("allay", "Micro cutscene: you put a shield on the squad. One sweet line.", listOf("Shield up!", "Nothing gets through.", "I've got you.")))
            "villager" -> listOf(Beat("villager", "Micro cutscene: you hand out a life charm (a second chance). One hrmm line.", listOf("Hrmm, spare life charm!", "Hrmm, don't die.", "Hrrm, free life!")))
            "dragon" -> listOf(Beat("dragon", "Micro cutscene: you fire a sky beam at the villain. One ancient roar line.", listOf("Burn from above.", "The sky answers.", "Feel the End.")))
            "skeleton" -> listOf(Beat("skeleton", "Micro cutscene: you land a headshot on the villain. One cocky line.", listOf("Headshot.", "Didn't even aim.", "Bullseye, bone style.")))
            "ultimate" -> listOf(Beat("magin", "Micro cutscene: the whole squad fires an ultimate at both villains. One epic line.", listOf("Squad ultimate! Now!", "Everyone, together!", "Full power, full roast!")))
            "rally" -> listOf(Beat("magin", "Micro cutscene: you rally the squad mid-battle. One line.", listOf("On me, squad!", "Again! Harder!", "Don't stop now!")))
            "ghost" -> listOf(Beat("skeleton", "Micro cutscene: you came back as a ghost to haunt the villain. One spooky line.", listOf("Boo. Missed me?", "Dead, not done.", "Haunting hours.")))
            else -> emptyList()
        }
    }
}
