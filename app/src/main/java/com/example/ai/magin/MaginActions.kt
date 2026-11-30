package com.example.ai.magin

import java.util.Locale

/** App actions MAGIN-X can trigger with `[ACTION:…]` tags at the end of a reply. */
sealed class MaginAction {
    enum class ThemeKind { SCULK, CYBER, DARK }

    data class Theme(val kind: ThemeKind) : MaginAction()
    data object SpawnDragon : MaginAction()
    data class Sound(val on: Boolean) : MaginAction()
    data object ClearChat : MaginAction()
    data class Image(val query: String) : MaginAction()
}

object MaginActions {
    private val TAG_RE = Regex("""\[\s*ACTION\s*:\s*([A-Za-z_]+)\s*(?::\s*([^\]\n]{0,80}))?\]""", RegexOption.IGNORE_CASE)

    data class Parsed(val text: String, val actions: List<MaginAction>)

    /** Removes every action tag from [raw] and returns the clean text plus the actions, in order. */
    fun parse(raw: String): Parsed {
        val actions = mutableListOf<MaginAction>()
        TAG_RE.findAll(raw).forEach { m ->
            val name = m.groupValues[1].uppercase(Locale.ROOT)
            val arg = m.groupValues.getOrNull(2)?.trim().orEmpty()
            val action = when (name) {
                "THEME_SCULK" -> MaginAction.Theme(MaginAction.ThemeKind.SCULK)
                "THEME_CYBER" -> MaginAction.Theme(MaginAction.ThemeKind.CYBER)
                "THEME_DARK" -> MaginAction.Theme(MaginAction.ThemeKind.DARK)
                "SPAWN_DRAGON" -> MaginAction.SpawnDragon
                "SOUND_ON" -> MaginAction.Sound(true)
                "SOUND_OFF" -> MaginAction.Sound(false)
                "CLEAR_CHAT" -> MaginAction.ClearChat
                "IMAGE" -> arg.trim('<', '>', '"', '\'', ' ').takeIf { it.isNotBlank() && !it.equals("keywords", true) }?.let { MaginAction.Image(it) }
                else -> null
            }
            if (action != null && actions.none { it == action }) actions += action
        }
        val clean = raw.replace(TAG_RE, "")
            .replace(Regex("[ \\t]+\\n"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        return Parsed(clean, actions)
    }

    /** Strips partial tags while a reply is still streaming in (so `[ACTION:SPA` never flashes). */
    fun stripForStreaming(partial: String): String {
        val cleaned = partial.replace(TAG_RE, "")
        val open = cleaned.lastIndexOf('[')
        return if (open >= 0 && cleaned.indexOf(']', open) < 0 && cleaned.length - open < 90) cleaned.substring(0, open).trimEnd() else cleaned
    }
}
