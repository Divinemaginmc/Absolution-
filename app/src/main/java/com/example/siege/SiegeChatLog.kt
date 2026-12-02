package com.example.siege

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 💬 What the mobs SAY during a battle, shown in the chat itself with each speaker's logo.
 * Every character keeps its own brain (MobBrainRouter); this is only the transcript, so a line you
 * hear is also a line you can read. Local to each phone (built from the synced "say" signals),
 * in memory for the current app session, capped per chat.
 *
 * [council] = the FINAL BATTLE: Herobrine, Entity 303 and MAGIN-X speak as one Villain Council
 * (both villains enraged), rendered as a shared card.
 */
object SiegeChatLog {
    data class Line(
        val id: String,
        val conv: String,
        val who: String,
        val text: String,
        val at: Long,
        val council: Boolean
    )

    private const val MAX_PER_CHAT = 40
    private val _lines = MutableStateFlow<Map<String, List<Line>>>(emptyMap())
    val lines: StateFlow<Map<String, List<Line>>> = _lines.asStateFlow()

    @Synchronized
    fun add(conv: String, who: String, text: String, council: Boolean, at: Long = System.currentTimeMillis()): Line? {
        val clean = text.trim()
        if (conv.isBlank() || clean.isBlank()) return null
        val cur = _lines.value[conv].orEmpty()
        // Same speaker + same words within 4 s = a re-delivered signal, not a new line.
        if (cur.any { it.who == who && it.text == clean && at - it.at < 4_000L }) return null
        val line = Line("mob_${at.toString(36)}_${cur.size}_$who", conv, who, clean, at, council)
        _lines.value = _lines.value + (conv to (cur + line).takeLast(MAX_PER_CHAT))
        return line
    }

    @Synchronized
    fun clear(conv: String) {
        if (_lines.value.containsKey(conv)) _lines.value = _lines.value - conv
    }

    /** Villain-side voices that merge into the council card in the final battle. */
    val COUNCIL = setOf("herobrine", "e303", "magin")
}
