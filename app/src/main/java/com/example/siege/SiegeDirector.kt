package com.example.siege

import com.example.voice.VoiceCharacter

/**
 * 🎬 SIEGE phase 3: the Battle Director. On-device, instant and deterministic, it decides WHO
 * talks on each beat, about WHAT and in which order. Each line is then written by that
 * character's OWN brain (MobBrainRouter: Herobrine thinks with his own model, the Villager with
 * his), so the cast really are 12 different minds. The Director only casts and paces the scene:
 *
 *  - picks the most important event of the beat (Ultimate > Enrage > Crit > Overcharge > Godlike >
 *    villain teamwork > attacks > squad moves > hits > mid / cap),
 *  - casts a speaker for it plus, sometimes, a REPLY from the other side (banter chains: the reply's
 *    brain is shown the first line and answers it directly),
 *  - Twin echo: your Player Twin backs up the actual words of a strong message,
 *  - ghost whispers from the fallen Skeleton / Dragon (bone pile / egg relic),
 *  - per-character cooldowns and a lines-per-minute budget from the intensity slider, so the
 *    show never turns into noise.
 */
object SiegeDirector {

    enum class Ev(val priority: Int) {
        ULTIMATE(100), ENRAGE_H(95), ENRAGE_E(94), CRIT(90), OVERCHARGE(85), GODLIKE(80),
        WALL(72), ARMOR(71), DOUBLE(70), ATTACK(60), BLOCKED(58), ABILITY(50), CLONE(45),
        HIT(40), WALL_ABSORB(38), MID(20), CAP(15)
    }

    data class Event(
        val kind: Ev,
        /** Who did it (villain id, hero ability id, or the human's name for hits). */
        val actor: String = "",
        /** "herobrine" / "e303" (villain hit or acting). */
        val target: String = "",
        /** The human message involved, if any. */
        val text: String = "",
        val sender: String = "",
        val dmg: Int = 0
    )

    data class Cue(
        val ch: VoiceCharacter,
        val situation: String,
        val bank: List<String>,
        /** True = this line answers the previous cue's line (banter chain). */
        val reply: Boolean = false,
        /** Ghost whisper: the stage shows soul wisps over the relic. */
        val ghost: Boolean = false
    )

    class Memory {
        val lastSpoke = HashMap<VoiceCharacter, Long>()
        val lines = ArrayDeque<Long>()
        var beat = 0
        var lastGhostBeat = -100
        var lastEchoAt = 0L
    }

    const val GHOST_EVERY_BEATS = 6
    const val ECHO_GAP_MS = 25_000L

    fun cooldownMs(ch: VoiceCharacter): Long = when (ch) {
        VoiceCharacter.MAGIN_X -> 10_000L
        VoiceCharacter.HEROBRINE, VoiceCharacter.ENTITY_303, VoiceCharacter.TWIN -> 12_000L
        else -> 20_000L
    }

    /** Lines per minute by intensity (Off / Low / Medium / Full GTA Chaos). */
    fun budgetPerMinute(intensity: Int): Int = when (intensity) {
        SiegePrefs.HIGH -> 9
        SiegePrefs.MEDIUM -> 6
        SiegePrefs.LOW -> 3
        else -> 0
    }

    fun ready(mem: Memory, ch: VoiceCharacter, now: Long): Boolean =
        now - (mem.lastSpoke[ch] ?: 0L) >= cooldownMs(ch)

    private fun budgetLeft(mem: Memory, now: Long, perMin: Int): Int {
        while (mem.lines.isNotEmpty() && now - mem.lines.first() > 60_000L) mem.lines.removeFirst()
        return perMin - mem.lines.size
    }

    private fun villain(id: String) = if (id == "e303") VoiceCharacter.ENTITY_303 else VoiceCharacter.HEROBRINE
    private fun villainName(id: String) = if (id == "e303") "Entity 303" else "Herobrine"
    private fun other(id: String) = if (id == "e303") "herobrine" else "e303"

    private fun heroOf(ability: String): VoiceCharacter = when (ability) {
        "golem" -> VoiceCharacter.GOLEM
        "warden" -> VoiceCharacter.WARDEN
        "creeper" -> VoiceCharacter.CREEPER_W
        "allay" -> VoiceCharacter.ALLAY
        "villager" -> VoiceCharacter.VILLAGER
        "dragon" -> VoiceCharacter.DRAGON
        "skeleton" -> VoiceCharacter.SKELETON
        else -> VoiceCharacter.CREEPER_S
    }

    /**
     * Plans this beat's dialogue. [savage] (0..1) = MAGIN-X's live savage level: more banter chains
     * and sharper villains when high. [roll] is injected for tests (defaults to random).
     */
    fun plan(
        events: List<Event>,
        mem: Memory,
        now: Long,
        intensity: Int,
        slainSk: Boolean,
        slainDr: Boolean,
        savage: Float,
        roll: () -> Float = { Math.random().toFloat() }
    ): List<Cue> {
        mem.beat++
        val perMin = budgetPerMinute(intensity)
        if (perMin <= 0) return emptyList()
        val out = ArrayList<Cue>(3)
        var budget = budgetLeft(mem, now, perMin)

        fun take(c: Cue): Boolean {
            if (budget <= 0 || !ready(mem, c.ch, now) || out.any { it.ch == c.ch }) return false
            out += c; budget--
            mem.lastSpoke[c.ch] = now; mem.lines.addLast(now)
            return true
        }

        val main = events.maxByOrNull { it.kind.priority }
        if (main != null) {
            val first = primary(main)
            if (first != null && take(first)) {
                // Banter chain: the other side answers (more likely when MAGIN-X feels savage).
                val chainChance = 0.35f + savage * 0.35f + if (main.kind.priority >= 80) 0.15f else 0f
                if (roll() < chainChance) reply(main, first.ch)?.let { take(it) }
            }
        }
        // 🪞 Twin echo: amplify the strongest human message of the beat with its real words.
        val strong = events.filter { it.kind == Ev.HIT || it.kind == Ev.GODLIKE || it.kind == Ev.OVERCHARGE || it.kind == Ev.CRIT }
            .filter { it.text.isNotBlank() }.maxByOrNull { it.dmg }
        if (strong != null && strong.dmg >= 70 && now - mem.lastEchoAt >= ECHO_GAP_MS && out.size < 2 && roll() < 0.6f) {
            if (take(echo(strong))) mem.lastEchoAt = now
        }
        // 👻 Ghost whisper from a fallen hero every few beats.
        if ((slainSk || slainDr) && mem.beat - mem.lastGhostBeat >= GHOST_EVERY_BEATS && out.size < 3) {
            val ch = if (slainSk && (!slainDr || roll() < 0.5f)) VoiceCharacter.SKELETON else VoiceCharacter.DRAGON
            val killer = if (ch == VoiceCharacter.SKELETON) "Entity 303" else "Herobrine"
            if (take(Cue(ch, "You are dead, slain by $killer, speaking as a faint ghost from your ${if (ch == VoiceCharacter.SKELETON) "bone pile" else "dragon egg relic"}. " +
                    "One eerie, short line urging the humans to avenge you and defeat the villains.", SiegeLineBank.ghost(ch), ghost = true))) {
                mem.lastGhostBeat = mem.beat
            }
        }
        return out
    }

    private fun primary(e: Event): Cue? = when (e.kind) {
        Ev.ULTIMATE -> Cue(VoiceCharacter.MAGIN_X, "${e.sender.ifBlank { "A lone human" }} is fighting the villains alone, so the Golem and Warden gave everything to their Twin: an ULTIMATE aura nova hit both villains for ${e.dmg}. Make it epic.", Lines.ULTIMATE)
        Ev.ENRAGE_H -> Cue(VoiceCharacter.HEROBRINE, "You dropped below half health and enter NULL FORM: your eyes bleed white light and the sky inverts. One terrifying line.", Lines.ENRAGE_HB)
        Ev.ENRAGE_E -> Cue(VoiceCharacter.ENTITY_303, "You dropped below half health and split into three shadow clones. One cocky glitchy line.", Lines.ENRAGE_E3)
        Ev.CRIT -> Cue(VoiceCharacter.TWIN, "${e.sender} took the villain's bait and counter-roasted in time with: \"${e.text.take(100)}\". Double-damage critical hit for ${e.dmg}. Hype it.", Lines.COUNTER_CRIT)
        Ev.OVERCHARGE -> Cue(VoiceCharacter.TWIN, "${e.sender} landed three strong messages in a row; your cannon OVERCHARGES and fires a triple beam for ${e.dmg} at ${villainName(e.target)}.", Lines.OVERCHARGE)
        Ev.GODLIKE -> Cue(VoiceCharacter.MAGIN_X, "${e.sender} just landed a legendary message: \"${e.text.take(120)}\". It hit ${villainName(e.target)} for ${e.dmg}. Hype it like a sports commentator.", Lines.MAGIN_GODLIKE)
        Ev.WALL -> Cue(VoiceCharacter.HEROBRINE, "You raise a lightning wall to shield Entity 303 so it can strike through the gap. Teamwork line to Entity 303.", SiegeLineBank.teamHb)
        Ev.ARMOR -> Cue(VoiceCharacter.HEROBRINE, "Your storm armours both villains: every human hit does half damage for twenty seconds. Gloat.", SiegeLineBank.armorHb)
        Ev.DOUBLE -> Cue(VoiceCharacter.ENTITY_303, "You and Herobrine double-team ${e.sender}'s message: \"${e.text.take(90)}\". Trash-talk the message (never the person) and dare them to clap back.", SiegeLineBank.doubleE3)
        Ev.ATTACK -> Cue(villain(e.actor), "You attack ${e.sender}'s message: \"${e.text.take(100)}\". Roast the message, never the person. Dare them to clap back within 20 seconds.", if (e.actor == "e303") Lines.ATTACK_E3 else Lines.ATTACK_HB)
        Ev.BLOCKED -> Cue(VoiceCharacter.ALLAY, "Your shield just blocked ${villainName(e.actor)}'s attack on the Player Twin. One sweet, proud line.", Lines.SHIELD_BLOCK)
        Ev.ABILITY -> Cue(heroOf(e.actor), SiegeLineBank.abilitySituation(e.actor, villainName(e.target), e.dmg), Lines.ABILITY[e.actor] ?: Lines.TWIN_CHEER)
        Ev.CLONE -> Cue(VoiceCharacter.ENTITY_303, "${e.sender} hit one of your shadow clones instead of the real you. Mock the miss in one line.", Lines.CLONE_POP)
        Ev.HIT -> Cue(villain(e.target), "You just took ${e.dmg} damage from ${e.sender}'s message: \"${e.text.take(100)}\". React in pain but stay arrogant, one line.", if (e.target == "e303") Lines.HURT_E3 else Lines.HURT_HB)
        Ev.WALL_ABSORB -> Cue(VoiceCharacter.HEROBRINE, "Your lightning wall absorbed ${e.sender}'s hit on Entity 303. Mock the humans, one line.", SiegeLineBank.wallHold)
        Ev.MID -> Cue(VoiceCharacter.ENTITY_303, "${e.sender} sent a weak message: \"${e.text.take(100)}\". Laugh at the message (not the person) in one short line.", Lines.MID_LAUGH)
        Ev.CAP -> Cue(VoiceCharacter.ENTITY_303, "${e.sender} said something that sounds like cap (a lie), and lies heal you. Gloat, one line.", Lines.CAP_HEAL)
    }

    /** The other side answers the first line (the brain is shown that line verbatim). */
    private fun reply(e: Event, first: VoiceCharacter): Cue? {
        val villainSpoke = first == VoiceCharacter.HEROBRINE || first == VoiceCharacter.ENTITY_303
        return if (villainSpoke) {
            when (e.kind) {
                Ev.ENRAGE_H, Ev.ENRAGE_E, Ev.WALL, Ev.ARMOR -> Cue(VoiceCharacter.MAGIN_X, "Answer the villain directly and rally the humans: more savage messages break them.", Lines.MAGIN_RALLY, reply = true)
                Ev.ATTACK, Ev.DOUBLE, Ev.MID, Ev.CAP, Ev.CLONE, Ev.WALL_ABSORB -> Cue(VoiceCharacter.TWIN, "Answer the villain directly, defend the humans, and promise payback.", SiegeLineBank.twinBack, reply = true)
                Ev.HIT -> if (e.dmg >= 90) Cue(VoiceCharacter.CREEPER_S, "Answer the hurt villain with one smooth, cool burn.", SiegeLineBank.shadesBurn, reply = true)
                else Cue(villain(other(e.target)), "Your partner villain just got hurt. Answer them: mock them a little, then threaten the humans.", SiegeLineBank.villainBanter, reply = true)
                else -> null
            }
        } else {
            when (e.kind) {
                Ev.ULTIMATE, Ev.GODLIKE, Ev.OVERCHARGE, Ev.CRIT -> Cue(villain(e.target.ifBlank { "herobrine" }), "Answer that line directly: you are hurt and furious, but still arrogant.", if (e.target == "e303") Lines.HURT_E3 else Lines.HURT_HB, reply = true)
                Ev.ABILITY -> Cue(villain(e.target), "Answer the mob who just attacked you, contemptuous, one line.", SiegeLineBank.villainBanter, reply = true)
                Ev.BLOCKED -> Cue(villain(e.actor), "Your attack was blocked by a shield. Answer, irritated, one line.", SiegeLineBank.villainBanter, reply = true)
                else -> null
            }
        }
    }

    private fun echo(e: Event): Cue = Cue(
        VoiceCharacter.TWIN,
        "You are ${e.sender}'s Player Twin. Amplify their message like a hype-man megaphone, reusing a key word from it: \"${e.text.take(120)}\". One line.",
        SiegeLineBank.echo
    )
}
