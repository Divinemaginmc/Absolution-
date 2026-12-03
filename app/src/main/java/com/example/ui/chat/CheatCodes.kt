package com.example.ui.chat

import android.content.Context
import androidx.compose.ui.geometry.Rect
import com.example.siege.SiegeEngine
import com.example.siege.SiegePrefs
import com.example.voice.VoiceCharacter
import com.example.voice.VoiceQueueManager
import java.util.Locale
import kotlin.random.Random

/**
 * 🪄 CHEAT CODES: Minecraft-style slash commands typed in any chat (and the MAGIN-X AI channel).
 *
 *   /summon entity303   /battle   /nuke   /godmode   /dragon   /dance   /game flappy   /roll 20 …
 *
 * One registry ([ALL]) feeds three things: the executor ([run]), the live autocomplete strip above
 * the chat input ([suggest]) and the /help cheat sheet. In the MAGIN-X DM plain words also work
 * ("summon entity 303", "start a team fight") via [natural]. Every code reuses a real engine:
 * SiegeEngine (war), MobStage events and skits (stage FX), the arcade, chat games and voices.
 * Cheats never count towards the siege MVP, and war-level cheats are announced in shared chats.
 */
object CheatCodes {

    enum class Cat(val label: String, val emoji: String) {
        WAR("War", "⚔️"), SUMMON("Summon", "🪄"), FX("Stage FX", "🎬"), SKIT("Mob skits", "🎭"),
        GAME("Games", "🎮"), MAGIN("MAGIN-X", "🤖"), VOICE("Voices", "🎙️"), PARTY("Party", "🎲"), SYSTEM("System", "⚙️")
    }

    data class Code(val name: String, val args: String, val desc: String, val cat: Cat, val aliases: List<String> = emptyList()) {
        val usage: String get() = "/$name" + if (args.isNotBlank()) " $args" else ""
    }

    /** What the chat screen gives the executor (all UI work goes through these callbacks). */
    class Ctx(
        val context: Context,
        val conversationId: String,
        val isMaginDm: Boolean,
        val isRoom: Boolean,
        val myName: String,
        val lastMessageId: String?,
        val lastRect: Rect?,
        val lastSide: String,
        val headerPx: Float,
        val inputPx: Float,
        val soundOn: Boolean,
        val toast: (String) -> Unit,
        /** Posts a normal visible message as me (party results, cheat announcements). */
        val post: (String) -> Unit,
        val toggleSound: () -> Unit,
        val openArcade: (String?) -> Unit,
        val openVault: () -> Unit,
        val openAr: () -> Unit,
        val openHelp: () -> Unit,
        val startTrivia: () -> Unit,
        val impact: () -> Unit
    )

    sealed class Result {
        /** Done: nothing is sent. */
        object Handled : Result()
        /** Send this text instead (e.g. /roast → "@ai roast …"). */
        data class Rewrite(val text: String) : Result()
        /** Not a cheat: send normally. */
        object NotCheat : Result()
    }

    // ================================================================== the registry
    val ALL: List<Code> = listOf(
        // ⚔️ WAR
        Code("battle", "", "Begin the greatest war: Vael + Razz invade NOW", Cat.WAR, listOf("war", "siege", "ambush", "teamfight", "fight", "invade", "raid")),
        Code("nuke", "", "Squad ultimate: 250 damage to BOTH villains", Cat.WAR, listOf("ultimate", "ult", "orbital")),
        Code("smite", "herobrine|e303 [dmg]", "Strike one villain directly (default 150)", Cat.WAR, listOf("hit", "attack", "slash", "strike")),
        Code("godmode", "[seconds]", "Your messages land GODLIKE (200 dmg) for 45 s", Cat.WAR, listOf("god", "iddqd")),
        Code("enrage", "", "Push both villains into their rage forms (Null Vael, 303 clones)", Cat.WAR, listOf("rage")),
        Code("surrender", "", "The villains forfeit, the slain squad resurrects", Cat.WAR, listOf("forfeit", "peace", "resurrect", "endwar", "ceasefire")),
        Code("meter", "0-100", "Set the 🔥 savage meter (100 = instant ambush)", Cat.WAR, listOf("savage")),
        Code("status", "", "War report: villain HP, rage, savage meter", Cat.WAR, listOf("hp", "report")),
        Code("roastbattle", "[@name]", "1v1 roast battle (in the MAGIN-X channel: the villains come for you)", Cat.WAR),
        // 🪄 SUMMON
        Code("summon", "<mob>", "razz · vael · villains · nyxara · thrum · ferro · ruckus · slick · lumi · barto · rattles · twin", Cat.SUMMON, listOf("spawn", "call")),
        // 🎬 STAGE FX
        Code("dragon", "", "Nyxara flyby: full-width beam + screen pulse", Cat.FX, listOf("flyby", "beam")),
        Code("strafe", "", "Nyxara beams the last message (savage roast FX)", Cat.FX, listOf("roasted")),
        Code("wasted", "", "WASTED stamp on the last message", Cat.FX),
        Code("cutscene", "[kind]", "Play a 3D cutscene now (killSkeleton, beatTwin, mvp, golem… blank = random)", Cat.FX, listOf("cut", "cinema", "movie")),
        Code("missionpassed", "", "MISSION PASSED + respect", Cat.FX, listOf("passed", "mission")),
        Code("wanted", "", "5-star police chase", Cat.FX, listOf("police", "chase", "pursuit")),
        Code("sirens", "", "Red-blue sirens wash the chat", Cat.FX, listOf("siren", "cops")),
        Code("heli", "", "Helicopter spotlight hunts the chat", Cat.FX, listOf("helicopter", "spotlight")),
        Code("lowrider", "", "Lowrider cruise-by with hydraulics", Cat.FX, listOf("cruise")),
        Code("finisher", "", "Street finisher move on the last message", Cat.FX, listOf("fatality", "finishhim")),
        Code("chest", "", "Loot chest drop", Cat.FX, listOf("loot")),
        Code("xp", "", "XP orb burst", Cat.FX, listOf("levelup")),
        Code("victory", "", "Victory fireworks", Cat.FX, listOf("win", "gg")),
        Code("aura", "[+n]", "Aura farm FX on the last message", Cat.FX),
        Code("cap", "", "🧢 CAP detector on the last message", Cat.FX, listOf("lie", "sus")),
        Code("respect", "", "Ferro salutes the last message", Cat.FX, listOf("salute", "w")),
        Code("hype", "", "Hype laugh riot", Cat.FX, listOf("lol", "lmao")),
        Code("cool", "", "Slick cool vibe", Cat.FX, listOf("drip")),
        Code("creeper", "", "Ssssss… (it hisses)", Cat.FX, listOf("sss", "hiss")),
        Code("argument", "", "Mobs pick sides in an argument", Cat.FX, listOf("beef")),
        Code("comfort", "", "Lumi comforts the chat", Cat.FX, listOf("hug", "support")),
        Code("topic", "", "Nyxara beams a topic divider", Cat.FX, listOf("newtopic")),
        // 🎭 MOB SKITS
        Code("dance", "", "Mob dance party", Cat.SKIT, listOf("party")),
        Code("sleep", "", "Rattles naps (with snores)", Cat.SKIT, listOf("nap")),
        Code("tnt", "", "Somebody lit TNT…", Cat.SKIT, listOf("boom2")),
        Code("boom", "", "Ruckus boom", Cat.SKIT, listOf("explode", "kaboom")),
        Code("selfie", "", "Mob group selfie", Cat.SKIT),
        Code("gossip", "", "Mobs gossip about the chat", Cat.SKIT, listOf("tea")),
        Code("anvil", "", "Anvil drop", Cat.SKIT),
        Code("kneel", "", "Mobs kneel before you", Cat.SKIT, listOf("bow")),
        Code("orbit", "", "Lumi orbit show", Cat.SKIT),
        Code("sniff", "", "Wolf sniffs around", Cat.SKIT),
        Code("foam", "", "Foam party", Cat.SKIT),
        Code("coop", "", "Co-op mob scene", Cat.SKIT),
        Code("ender", "", "Void-walker teleport prank", Cat.SKIT, listOf("enderman", "teleport")),
        Code("hrmm", "", "Barto: hrmmm", Cat.SKIT, listOf("hmm")),
        Code("dragoncircle", "", "Nyxara circles the chat", Cat.SKIT, listOf("circle")),
        Code("peek", "", "Nyxara peeks in", Cat.SKIT, listOf("dragonpeek")),
        Code("creeperhype", "", "Ruckus hype squad", Cat.SKIT),
        // 🎮 GAMES
        Code("game", "[reflex|ttt|trivia|hockey|arena|flappy|beam]", "Start a live arcade game (or pick one)", Cat.GAME, listOf("games", "arcade", "play")),
        Code("trivia", "", "Room speed trivia hosted by MAGIN-X", Cat.GAME, listOf("quiz")),
        Code("ar", "", "AR battle through your camera", Cat.GAME, listOf("arbattle")),
        Code("vault", "", "Open the vault", Cat.GAME),
        // 🤖 MAGIN-X
        Code("roast", "[name]", "MAGIN-X roasts someone (or you)", Cat.MAGIN, listOf("burn", "cook")),
        Code("hypeup", "", "MAGIN-X hypes the chat up", Cat.MAGIN, listOf("gas")),
        Code("judge", "", "MAGIN-X judges who's winning the argument", Cat.MAGIN, listOf("verdict", "whowon")),
        Code("tldr", "", "MAGIN-X summarises the chat", Cat.MAGIN, listOf("summary", "summarize", "recap")),
        Code("ask", "<question>", "Ask MAGIN-X anything", Cat.MAGIN, listOf("ai", "magin")),
        Code("lore", "", "The lore of Vael vs Razz", Cat.MAGIN, listOf("story")),
        // 🎙️ VOICES
        Code("say", "<mob> <text>", "Make any mob say anything (voiced)", Cat.VOICE, listOf("speak", "tts")),
        Code("mute", "", "Mute chat sounds & voices", Cat.VOICE),
        Code("unmute", "", "Unmute chat sounds & voices", Cat.VOICE),
        Code("shush", "", "Stop whoever is talking", Cat.VOICE, listOf("stfu", "quiet", "shutup")),
        Code("cast", "", "List the 12 voiced mobs", Cat.VOICE, listOf("voices")),
        // 🎲 PARTY
        Code("roll", "[sides]", "Roll a die (default d6)", Cat.PARTY, listOf("dice", "d20")),
        Code("flip", "", "Flip a coin", Cat.PARTY, listOf("coin", "coinflip")),
        Code("8ball", "<question>", "Magic 8-ball", Cat.PARTY, listOf("eightball", "oracle")),
        Code("rps", "rock|paper|scissors", "Rock-paper-scissors vs MAGIN-X", Cat.PARTY),
        Code("ship", "<a> <b>", "Love-o-meter for two names", Cat.PARTY, listOf("love")),
        Code("rate", "<thing>", "MAGIN-X rates anything out of 10", Cat.PARTY),
        Code("pick", "<a> | <b> | …", "Pick one for me", Cat.PARTY, listOf("choose")),
        // ⚙️ SYSTEM
        Code("help", "", "The full cheat sheet", Cat.SYSTEM, listOf("cheats", "codes", "commands", "?")),
        Code("chaos", "off|low|medium|high", "War intensity (how often villains ambush)", Cat.SYSTEM, listOf("intensity")),
        Code("mobs", "calm|normal|wild", "How busy the stage mobs are", Cat.SYSTEM, listOf("mobchaos"))
    )

    private val index: Map<String, Code> = buildMap {
        ALL.forEach { c -> put(c.name, c); c.aliases.forEach { a -> putIfAbsent(a, c) } }
    }

    fun find(word: String): Code? = index[word.lowercase(Locale.ROOT).removePrefix("/")]

    /** Autocomplete for the input strip: name/alias prefix first, then description matches. */
    fun suggest(input: String, limit: Int = 8): List<Code> {
        if (!input.startsWith("/")) return emptyList()
        val head = input.removePrefix("/").substringBefore(' ').lowercase(Locale.ROOT)
        if (input.contains(' ')) return listOfNotNull(find(head)) // typing args: show the usage
        if (head.isEmpty()) return listOf("battle", "summon", "nuke", "godmode", "dragon", "game", "roast", "help").mapNotNull { index[it] }
        val byName = ALL.filter { it.name.startsWith(head) || it.aliases.any { a -> a.startsWith(head) } }
            .sortedWith(compareBy({ if (it.name.startsWith(head)) 0 else 1 }, { HOT.indexOf(it.name).let { i -> if (i < 0) 99 else i } }))
        val byDesc = ALL.filter { it !in byName && it.desc.lowercase(Locale.ROOT).contains(head) }
        return (byName + byDesc).take(limit)
    }

    private val HOT = listOf("battle", "summon", "nuke", "godmode", "smite", "dragon", "game", "roast", "surrender", "wasted", "dance", "help")

    /** Closest code for a typo (/sumon → /summon). */
    fun closest(word: String): Code? {
        val w = word.lowercase(Locale.ROOT)
        return index.entries.minByOrNull { lev(it.key, w) }?.takeIf { lev(it.key, w) <= 2 }?.value
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    // ================================================================== mob names
    /** Every way people write a mob → canonical id. */
    private val MOB = mapOf(
        "entity303" to "e303", "entity" to "e303", "e303" to "e303", "303" to "e303", "entity_303" to "e303", "entity-303" to "e303",
        "herobrine" to "herobrine", "hb" to "herobrine", "hero" to "herobrine", "brine" to "herobrine",
        "villains" to "villains", "both" to "villains", "bosses" to "villains", "boss" to "villains",
        "dragon" to "dragon", "enderdragon" to "dragon", "ender_dragon" to "dragon",
        "warden" to "warden", "golem" to "golem", "irongolem" to "golem", "iron_golem" to "golem",
        "creeper" to "creeper", "wildcreeper" to "creeper", "shades" to "shades", "sunglasses" to "shades", "shadescreeper" to "shades", "coolcreeper" to "shades",
        "allay" to "allay", "villager" to "villager", "skeleton" to "skeleton", "skelly" to "skeleton", "twin" to "twin", "playertwin" to "twin", "me" to "twin",
        "magin" to "magin", "magin-x" to "magin", "maginx" to "magin", "enderman" to "enderman", "wolf" to "wolf",
        // v-2:4 cast names (old names above stay as aliases)
        "razz" to "e303", "vael" to "herobrine", "nyxara" to "dragon", "thrum" to "warden", "ferro" to "golem",
        "ruckus" to "creeper", "slick" to "shades", "lumi" to "allay", "barto" to "villager", "rattles" to "skeleton",
        "voidwalker" to "enderman"
    )

    fun mobId(raw: String): String? {
        val k = raw.lowercase(Locale.ROOT).replace(" ", "").replace("@", "")
        return MOB[k] ?: MOB.entries.firstOrNull { k.startsWith(it.key) && it.key.length >= 4 }?.value
    }

    private fun voiceFor(id: String): VoiceCharacter? = when (id) {
        "e303" -> VoiceCharacter.ENTITY_303; "herobrine" -> VoiceCharacter.HEROBRINE; "magin" -> VoiceCharacter.MAGIN_X
        "twin" -> VoiceCharacter.TWIN; "warden" -> VoiceCharacter.WARDEN; "dragon" -> VoiceCharacter.DRAGON
        "golem" -> VoiceCharacter.GOLEM; "shades" -> VoiceCharacter.CREEPER_S; "skeleton" -> VoiceCharacter.SKELETON
        "creeper" -> VoiceCharacter.CREEPER_W; "allay" -> VoiceCharacter.ALLAY; "villager" -> VoiceCharacter.VILLAGER
        else -> null
    }

    // ================================================================== natural language (MAGIN-X DM)
    private val NAT_SUMMON = Regex("\\b(summon|spawn|call|bring( in| out)?|release|unleash)\\s+(the\\s+)?(entity\\s*-?\\s*303|e\\s*303|303|herobrine|villains|bosses|ender\\s*dragon|dragon|warden|iron\\s*golem|golem|creeper|allay|villager|skeleton|twin|razz|vael|nyxara|thrum|ferro|ruckus|slick|lumi|barto|rattles)\\b", RegexOption.IGNORE_CASE)
    private val NAT_WAR = Regex("\\b(start|begin|launch|let'?s|lets|i want( a)?|time for( a)?|declare)\\s+(a\\s+|the\\s+)?(team\\s*fight|battle|war|siege|raid|greatest war|boss fight|fight)\\b|\\bteam\\s*fight\\b", RegexOption.IGNORE_CASE)
    private val NAT_END = Regex("\\b(i surrender|end the (war|battle|fight)|ceasefire|stop the (war|battle|fight))\\b", RegexOption.IGNORE_CASE)

    /** "summon entity 303" / "I want team fight" → the cheat line to run (DM only). */
    fun natural(text: String): String? {
        val t = text.trim()
        if (t.startsWith("/") || t.length > 220) return null
        NAT_SUMMON.find(t)?.let { m -> return "/summon " + m.groupValues[4].replace(Regex("\\s+"), "") }
        if (NAT_END.containsMatchIn(t)) return "/surrender"
        if (NAT_WAR.containsMatchIn(t)) return "/battle"
        return null
    }

    // ================================================================== the executor
    fun run(ctx: Ctx, raw: String): Result {
        val input = raw.trim()
        if (!input.startsWith("/") || input.length < 2) return Result.NotCheat
        val word = input.removePrefix("/").substringBefore(' ').trim()
        val arg = input.substringAfter(' ', "").trim()
        val code = find(word) ?: run {
            // Not ours: "/shrug"-style text or a link → send it normally; obvious typos → hint.
            val near = closest(word)
            if (near != null && word.length >= 3) { ctx.toast("Unknown code /$word. Did you mean ${near.usage}?"); return Result.Handled }
            if (word.all { it.isLetterOrDigit() } && word.length in 2..16) { ctx.toast("Unknown code /$word. Type /help for the cheat sheet"); return Result.Handled }
            return Result.NotCheat
        }
        return runCatching { exec(ctx, code, arg) }.getOrElse {
            ctx.toast("That code glitched: ${it.message ?: "try again"}")
            Result.Handled
        }
    }

    private fun exec(ctx: Ctx, code: Code, arg: String): Result {
        val conv = ctx.conversationId
        fun needWar(): Boolean {
            if (SiegeEngine.isLive(conv)) return true
            ctx.toast("Turn on the 👁️ AI referee (chat header) to unlock wars here")
            return false
        }
        fun done(msg: String?, announce: String? = null): Result {
            if (msg != null) ctx.toast(msg)
            if (announce != null && !ctx.isMaginDm) ctx.post("🪄 ${ctx.myName.ifBlank { "Someone" }} used $announce")
            return Result.Handled
        }
        fun fx(event: String, sign: String? = null, onLast: Boolean = true, savage: Boolean = false, aura: Int = 0): Result {
            MobStage.play(
                event,
                messageId = if (onLast) ctx.lastMessageId else null,
                rectPx = if (onLast) ctx.lastRect else null,
                side = ctx.lastSide,
                headerPx = ctx.headerPx.takeIf { it > 0f } ?: MobStage.headerPx,
                inputPx = ctx.inputPx.takeIf { it > 0f } ?: MobStage.inputPx,
                sign = sign, savage = savage, aura = aura, sound = ctx.soundOn, cheer = true
            )
            return Result.Handled
        }
        fun magin(prompt: String): Result = Result.Rewrite(if (ctx.isMaginDm) prompt else "@ai $prompt")

        return when (code.name) {
            // ---------------------------------------------------------------- ⚔️ war
            "battle" -> {
                if (!needWar()) return Result.Handled
                if (SiegeEngine.inBattle(conv)) return done("⚔️ The war is already raging. /status for HP")
                SiegeEngine.forceAmbush(conv); ctx.impact()
                done("⚔️ THE GREATEST WAR BEGINS. Roast hard: savage messages hit the villains", "/battle ⚔️")
            }
            "summon" -> summon(ctx, arg, ::needWar, ::fx)
            "nuke" -> if (!needWar()) Result.Handled else SiegeEngine.cheatUltimate(conv)?.let { done(it) } ?: run { ctx.impact(); done("☢️ NUKE: 250 damage to both villains", "/nuke ☢️") }
            "smite" -> {
                if (!needWar()) return Result.Handled
                val parts = arg.split(Regex("\\s+")).filter { it.isNotBlank() }
                val target = parts.firstOrNull()?.let { mobId(it) }?.takeIf { it == "e303" || it == "herobrine" } ?: "herobrine"
                val dmg = parts.getOrNull(1)?.toIntOrNull() ?: parts.firstOrNull()?.toIntOrNull() ?: 150
                SiegeEngine.cheatSmite(conv, target, dmg.coerceIn(1, 400))?.let { done(it) } ?: done("⚔️ ${dmg.coerceIn(1, 400)} damage to ${if (target == "e303") "Entity 303" else "Herobrine"}", "/smite ⚔️")
            }
            "godmode" -> {
                if (!needWar()) return Result.Handled
                val sec = arg.toLongOrNull()?.coerceIn(10, 120) ?: 45
                SiegeEngine.cheatGodmode(conv, sec * 1000)?.let { done(it) } ?: done("✨ GOD MODE for ${sec}s: every message lands GODLIKE", "/godmode ✨")
            }
            "enrage" -> if (!needWar()) Result.Handled else SiegeEngine.cheatEnrage(conv)?.let { done(it) } ?: done("😈 The villains are ENRAGED", "/enrage 😈")
            "surrender" -> if (!needWar()) Result.Handled else SiegeEngine.cheatForfeit(conv)?.let { done(it) } ?: done("🏳️ The villains retreat. The squad resurrects", "/surrender 🏳️")
            "meter" -> {
                if (!needWar()) return Result.Handled
                val v = arg.removeSuffix("%").toIntOrNull() ?: 100
                SiegeEngine.cheatMeter(conv, v)?.let { done(it) } ?: done(if (v >= 100) "🔥 Meter maxed: VILLAINS INCOMING" else "🔥 Savage meter → $v")
            }
            "status" -> done(if (SiegeEngine.isLive(conv)) SiegeEngine.status(conv) else "🕊️ No war here (turn on the 👁️ AI referee first)")
            "roastbattle" -> Result.NotCheat // handled by the chat screen (needs the member directory)

            // ---------------------------------------------------------------- 🎬 stage FX
            "dragon" -> if (SiegeEngine.dragonSlain(conv)) done("🐉 Nyxara is slain until the villains forfeit") else fx("DRAGON_FLYBY", onLast = false)
            "strafe" -> if (SiegeEngine.dragonSlain(conv)) done("🐉 Nyxara is slain until the villains forfeit") else fx("DRAGON_STRAFE", sign = "🔥 ROASTED", savage = true)
            "wasted" -> fx("GTA_WASTED", sign = "💀 WASTED", savage = true)
            "cutscene" -> {
                val all = com.example.ui.cinema.CutsceneDirector.BIG_KINDS + com.example.ui.cinema.CutsceneDirector.MICRO_KINDS
                val want = arg.split(' ').firstOrNull().orEmpty()
                val kind = if (want.isBlank()) all.random() else all.firstOrNull { it.equals(want, ignoreCase = true) }
                    ?: return done("🎬 Cutscenes: " + all.joinToString(", "))
                val villain = if (arg.contains("303") || arg.contains("e303", true) || arg.contains("razz", true)) "e303" else if (kind == "killSkeleton") "e303" else "herobrine"
                if (com.example.ui.cinema.CutsceneRuntime.force(kind, villain, ctx.myName)) done(null) else done("🎬 Cinema is off (Settings → Cinema)")
            }
            "missionpassed" -> fx("MISSION_PASSED", sign = "MISSION PASSED", aura = 100)
            "wanted" -> fx("GTA_PURSUIT", sign = "⭐⭐⭐⭐⭐")
            "sirens" -> fx("SIRENS", onLast = false)
            "heli" -> fx("HELI_SPOTLIGHT", onLast = false)
            "lowrider" -> fx("LOWRIDER", onLast = false)
            "finisher" -> fx("GTA_FINISHER", savage = true)
            "chest" -> fx("CHEST_DROP", sign = "📦 LOOT")
            "xp" -> fx("XP_BURST")
            "victory" -> fx("VICTORY", sign = "🏆 GG")
            "aura" -> fx("AURA", aura = arg.removePrefix("+").toIntOrNull()?.coerceIn(-9999, 9999) ?: 1000)
            "cap" -> fx("CAP_DETECTED", sign = "🧢 CAP")
            "respect" -> fx("RESPECT", sign = "🫡 RESPECT", aura = 50)
            "hype" -> fx("HYPE_LAUGH")
            "cool" -> fx("COOL_VIBE", sign = "😎 COOL")
            "creeper" -> fx("CREEPER_HISS", onLast = false)
            "argument" -> fx("ARGUMENT")
            "comfort" -> fx("EMOTIONAL_SUPPORT")
            "topic" -> if (SiegeEngine.dragonSlain(conv)) done("🐉 Nyxara is slain until the villains forfeit") else fx("TOPIC_SHIFT")

            // ---------------------------------------------------------------- 🎭 skits
            "dance", "sleep", "tnt", "boom", "selfie", "gossip", "anvil", "kneel", "orbit", "sniff", "foam", "coop", "ender", "hrmm" -> { MobStage.skit(code.name); Result.Handled }
            "dragoncircle" -> { MobStage.skit("dragonCircle"); Result.Handled }
            "peek" -> { MobStage.skit("dragonPeek"); Result.Handled }
            "creeperhype" -> { MobStage.skit("creeperHype"); Result.Handled }

            // ---------------------------------------------------------------- 🎮 games
            "game" -> {
                val id = arg.lowercase(Locale.ROOT).let { a ->
                    when {
                        a.isBlank() -> null
                        a.startsWith("tic") || a == "xo" -> "ttt"
                        a.startsWith("air") -> "hockey"
                        a.startsWith("flap") -> "flappy"
                        a.startsWith("tug") -> "beam"
                        a.startsWith("warden") || a.startsWith("surviv") -> "arena"
                        else -> com.example.social.ArcadeGames.ALL.firstOrNull { it.id.startsWith(a) || it.title.lowercase(Locale.ROOT).contains(a) }?.id
                    }
                }
                if (arg.isNotBlank() && id == null) ctx.toast("No game \"$arg\". Pick one below")
                ctx.openArcade(id); Result.Handled
            }
            "trivia" -> { ctx.startTrivia(); Result.Handled }
            "ar" -> { ctx.openAr(); Result.Handled }
            "vault" -> { ctx.openVault(); Result.Handled }

            // ---------------------------------------------------------------- 🤖 MAGIN-X
            "roast" -> magin(if (arg.isBlank()) "Roast me. Savage level 10, no mercy, be creative." else "Roast ${arg.removePrefix("@")} brutally but playfully, one killer paragraph.")
            "hypeup" -> magin("Hype this chat up like a stadium announcer. Go big.")
            "judge" -> magin("Judge the last argument in this chat: who's winning and why? Give a verdict and a score.")
            "tldr" -> magin("TL;DR the recent chat in 3 punchy bullet points.")
            "ask" -> if (arg.isBlank()) done("Usage: /ask <question>") else magin(arg)
            "lore" -> magin("Tell the dark lore of Vael vs Razz and how they keep invading Absolution chats. Make it cinematic, 5 sentences.")

            // ---------------------------------------------------------------- 🎙️ voices
            "say" -> {
                val who = arg.substringBefore(' ')
                val text = arg.substringAfter(' ', "").trim()
                val ch = mobId(who)?.let { voiceFor(it) }
                when {
                    ch == null -> done("Usage: /say <mob> <text>. Mobs: magin, herobrine, e303, twin, warden, dragon, golem, shades, skeleton, creeper, allay, villager")
                    text.isBlank() -> done("What should ${ch.displayName} say?")
                    !ctx.soundOn -> done("Sounds are muted. /unmute first")
                    else -> { VoiceQueueManager.say(ch, text.take(200), VoiceQueueManager.Priority.REPLY, force = true); done("${ch.emoji} ${ch.displayName}: \"${text.take(60)}\"") }
                }
            }
            "mute" -> { if (ctx.soundOn) ctx.toggleSound(); VoiceQueueManager.stopAll(); done("🔇 Muted") }
            "unmute" -> { if (!ctx.soundOn) ctx.toggleSound(); done("🔊 Sounds on") }
            "shush" -> { VoiceQueueManager.stopAll(); done("🤫 Shhh") }
            "cast" -> done(VoiceCharacter.entries.joinToString(" · ") { "${it.emoji} ${it.displayName}" })

            // ---------------------------------------------------------------- 🎲 party
            "roll" -> {
                val sides = Regex("\\d+").find(arg)?.value?.toIntOrNull()?.coerceIn(2, 1000) ?: 6
                val n = Random.nextInt(1, sides + 1)
                ctx.post("🎲 rolled a d$sides → $n${if (n == sides) " CRITICAL!" else if (n == 1) " … oof" else ""}"); Result.Handled
            }
            "flip" -> { ctx.post("🪙 coin flip → ${if (Random.nextBoolean()) "HEADS" else "TAILS"}"); Result.Handled }
            "8ball" -> {
                if (arg.isBlank()) return done("Ask a question: /8ball will I win?")
                val a = listOf("It is certain.", "Without a doubt.", "Vael says yes.", "Ask again after the war.", "Thrum heard that… no.", "Outlook not so good.", "Razz laughed. That's a no.", "Signs point to yes.", "Very doubtful.", "Lumi believes in you. Yes.").random()
                ctx.post("🎱 \"${arg.take(120)}\" → $a"); Result.Handled
            }
            "rps" -> {
                val opts = listOf("rock", "paper", "scissors")
                val me = opts.firstOrNull { arg.lowercase(Locale.ROOT).startsWith(it.take(1)) && arg.isNotBlank() } ?: return done("Usage: /rps rock|paper|scissors")
                val bot = opts.random()
                val res = when { me == bot -> "draw 🤝"; (me == "rock" && bot == "scissors") || (me == "paper" && bot == "rock") || (me == "scissors" && bot == "paper") -> "YOU WIN 🏆"; else -> "MAGIN-X wins 🤖" }
                ctx.post("✊✋✌️ $me vs MAGIN-X's $bot → $res"); Result.Handled
            }
            "ship" -> {
                val names = arg.split(Regex("\\s*(?:\\+|&|x|and|,|\\s)\\s*")).filter { it.isNotBlank() }
                if (names.size < 2) return done("Usage: /ship <name> <name>")
                val pct = ((names[0].lowercase().hashCode() xor names[1].lowercase().hashCode() * 31).let { if (it < 0) -it else it } % 101)
                val verdict = when { pct >= 90 -> "soulmates 💍"; pct >= 70 -> "it's giving couple 💞"; pct >= 45 -> "situationship 🫠"; pct >= 20 -> "friendzone 🧊"; else -> "Vael forbids it ⚡" }
                ctx.post("💘 ${names[0]} × ${names[1]} = $pct% · $verdict"); Result.Handled
            }
            "rate" -> {
                if (arg.isBlank()) return done("Usage: /rate <anything>")
                val n = (arg.lowercase().hashCode().let { if (it < 0) -it else it } % 11)
                ctx.post("📊 MAGIN-X rates \"${arg.take(80)}\" → $n/10 ${if (n >= 9) "🔥" else if (n <= 2) "💀" else ""}"); Result.Handled
            }
            "pick" -> {
                val opts = arg.split(Regex("\\s*(?:\\||,| or )\\s*")).filter { it.isNotBlank() }
                if (opts.size < 2) return done("Usage: /pick pizza | burger | sushi")
                ctx.post("🎯 I pick → ${opts.random()}"); Result.Handled
            }

            // ---------------------------------------------------------------- ⚙️ system
            "help" -> { ctx.openHelp(); Result.Handled }
            "chaos" -> {
                val lv = when (arg.lowercase(Locale.ROOT)) { "off", "0" -> SiegePrefs.OFF; "low", "1" -> SiegePrefs.LOW; "medium", "med", "mid", "2" -> SiegePrefs.MEDIUM; "high", "max", "gta", "3" -> SiegePrefs.HIGH; else -> -1 }
                if (lv < 0) done("Usage: /chaos off|low|medium|high (now: ${listOf("off", "low", "medium", "high")[SiegePrefs.intensity(ctx.context)]})")
                else { SiegePrefs.setIntensity(ctx.context, lv); done("⚔️ War intensity → ${listOf("OFF", "LOW", "MEDIUM", "HIGH · Full GTA Chaos")[lv]}") }
            }
            "mobs" -> {
                val lv = when (arg.lowercase(Locale.ROOT)) { "calm", "low", "0" -> 0; "normal", "1" -> 1; "wild", "high", "2" -> 2; else -> -1 }
                if (lv < 0) done("Usage: /mobs calm|normal|wild") else { ChatFxPrefs.setMobChaos(ctx.context, lv); done("🎭 Stage mobs → ${listOf("calm", "normal", "wild")[lv]}") }
            }
            else -> Result.NotCheat
        }
    }

    private fun summon(ctx: Ctx, arg: String, needWar: () -> Boolean, fx: (String, String?, Boolean, Boolean, Int) -> Result): Result {
        val conv = ctx.conversationId
        val id = mobId(arg.ifBlank { "villains" }) ?: run {
            ctx.toast("Summon who? razz · vael · nyxara · thrum · ferro · ruckus · slick · lumi · barto · rattles · twin")
            return Result.Handled
        }
        val battle = SiegeEngine.inBattle(conv)
        fun ability(who: String, label: String): Result {
            if (!needWar()) return Result.Handled
            SiegeEngine.cheatAbility(conv, who)?.let { ctx.toast(it) } ?: ctx.toast("$label joins the fight!")
            return Result.Handled
        }
        return when (id) {
            "e303", "herobrine", "villains" -> {
                if (!needWar()) return Result.Handled
                if (battle) { ctx.toast("They're already here. /smite ${if (id == "e303") "razz" else "vael"} to hit them"); return Result.Handled }
                SiegeEngine.forceAmbush(conv, lead = if (id == "e303") "e303" else "herobrine")
                ctx.impact()
                val who = when (id) { "e303" -> "🩸 RAZZ answers… and drags Vael with him"; "herobrine" -> "⚡ VAEL descends… Razz follows"; else -> "⚔️ Both villains summoned" }
                ctx.toast("$who. Roast them to deal damage!")
                if (!ctx.isMaginDm) ctx.post("🪄 ${ctx.myName.ifBlank { "Someone" }} used /summon ${when (id) { "e303" -> "razz"; "herobrine" -> "vael"; else -> id }} ⚔️")
                Result.Handled
            }
            "warden" -> if (battle) ability("warden", "🫀 Thrum") else { MobStage.cameo("warden"); Result.Handled }
            "golem" -> if (battle) ability("golem", "🛡️ Ferro") else fx("RESPECT", "🛡️ SUMMONED", true, false, 0)
            "creeper" -> if (battle) ability("creeper", "💥 Ruckus") else fx("CREEPER_HISS", null, false, false, 0)
            "shades" -> if (battle) ability("shades", "😎 Slick (drive-by ×1.5)") else fx("COOL_VIBE", "😎 SUMMONED", true, false, 0)
            "allay" -> if (battle) ability("allay", "💙 Lumi (shield up)") else { MobStage.cameo("allay"); Result.Handled }
            "villager" -> if (battle) ability("villager", "🧑‍🌾 Barto (life charm up)") else { MobStage.skit("hrmm"); Result.Handled }
            "dragon" -> when {
                SiegeEngine.dragonSlain(conv) -> { ctx.toast("🐉 Nyxara is slain until the villains forfeit (/surrender)"); Result.Handled }
                battle -> ability("dragon", "🐉 Nyxara (sky beam)")
                else -> fx("DRAGON_FLYBY", null, false, false, 0)
            }
            "skeleton" -> when {
                battle && !SiegeEngine.canAct(conv, "skeleton") -> { ctx.toast("💀 Razz slew Rattles. It returns when the villains forfeit"); Result.Handled }
                battle -> ability("skeleton", "💀 Rattles (arrow volley)")
                else -> { MobStage.skit("xp"); Result.Handled }
            }
            "enderman" -> { MobStage.skit("ender"); Result.Handled }
            "wolf" -> { MobStage.skit("sniff"); Result.Handled }
            "twin" -> {
                if (battle) VoiceQueueManager.say(VoiceCharacter.TWIN, "You called? I've got your back. Let's end them.", VoiceQueueManager.Priority.REPLY, force = true)
                ctx.toast(if (battle) "🪞 Your Twin is fighting beside you" else "🪞 Your Twin joins every war. /battle to see it fight")
                Result.Handled
            }
            "magin" -> {
                VoiceQueueManager.say(VoiceCharacter.MAGIN_X, "You rang? I'm always here. Try slash battle if you want chaos.", VoiceQueueManager.Priority.REPLY, force = true)
                Result.Handled
            }
            else -> Result.Handled
        }
    }

    /** MAGIN-X world knowledge for its prompt (so it never says "what is Entity 303?"). */
    const val WORLD_LORE: String =
        "[ABSOLUTION WORLD] You are MAGIN-X, the AI that runs the Absolution chat app's living blocky world. " +
            "Your crew lives on the chat screen: Vael (white-eyed villain) and Razz (red-eyed glitch villain) invade chats in SIEGE wars; " +
            "the squad that fights them: Ferro, Thrum, Ruckus, Slick (the creeper in shades), Lumi, Barto, Rattles, Nyxara, plus the user's Player Twin. " +
            "Savage messages deal damage (SAVAGE 90, GODLIKE 200); a 🔥 savage meter fills as people roast, and at 100 the villains ambush. " +
            "Users can type cheat codes: /battle (start the war), /summon razz, /summon vael, /nuke, /smite, /godmode, /surrender, /dragon, /wasted, /dance, /game, /roast, /help for all. " +
            "If the user asks for a fight, a summon or chaos, it is ALREADY happening on their screen (the app ran the code): react in character, hype it, taunt the villains, " +
            "and mention a fitting next cheat code. Never say you don't know Razz, Vael or the squad."
}
