package com.absolute.maginx.ai

/**
 * On-phone knowledge packs (assets/knowledge, one .md per pack). This is retrieval, not training: for each message the
 * most relevant sections are picked by keyword overlap and added to the system prompt.
 * Pure Kotlin so it can be unit-tested without Android.
 */
object Knowledge {

    data class Section(val pack: String, val title: String, val text: String) {
        val haystack: String = (title + "\n" + text).lowercase()
    }

    private val stop = setOf(
        "about", "after", "again", "always", "because", "been", "being", "could", "does", "doing", "every", "from",
        "have", "just", "know", "like", "make", "more", "much", "need", "really", "should", "some", "that", "their",
        "them", "then", "there", "these", "they", "thing", "think", "this", "want", "what", "when", "where", "which",
        "with", "would", "your", "you're", "help", "please", "feel", "feeling", "very", "into", "than", "will"
    )

    /** Splits a Markdown pack into sections at `##` / `###` headings (the `#` title line is skipped). */
    fun parse(pack: String, md: String): List<Section> {
        val out = mutableListOf<Section>()
        var title: String? = null
        val buf = StringBuilder()
        fun flush() {
            val t = title
            if (t != null && buf.isNotBlank()) out += Section(pack, t, buf.toString().trim())
            buf.setLength(0)
        }
        md.lineSequence().forEach { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("## ") || trimmed.startsWith("### ")) {
                flush()
                title = trimmed.trimStart('#').trim()
            } else if (!trimmed.startsWith("# ")) {
                buf.append(line).append('\n')
            }
        }
        flush()
        return out
    }

    /** Lower-cased content words of 4+ letters, cut to a 5-letter stem so "sleeping" matches "sleep". */
    fun terms(text: String): Set<String> =
        Regex("[a-zA-Z']{4,}").findAll(text.lowercase()).map { it.value.trim('\'') }
            .filter { it.length >= 4 && it !in stop }
            .map { if (it.length > 5) it.take(5) else it }
            .toSet()

    fun score(section: Section, terms: Set<String>): Int {
        var s = 0
        for (t in terms) {
            if (section.title.lowercase().contains(t)) s += 3
            if (section.haystack.contains(t)) s += 1
        }
        return s
    }

    /** Best [max] sections for [query] from the given packs, capped at [charBudget] characters in total. */
    fun pick(sections: List<Section>, query: String, packs: Set<String>, max: Int = 2, charBudget: Int = 3200): List<Section> {
        val q = terms(query)
        if (q.isEmpty()) return emptyList()
        val ranked = sections.filter { it.pack in packs }
            .map { it to score(it, q) }
            .filter { it.second >= 2 }
            .sortedByDescending { it.second }
            .map { it.first }
        val out = mutableListOf<Section>()
        var used = 0
        for (s in ranked) {
            if (out.size >= max) break
            val len = s.text.length + s.title.length
            if (used + len > charBudget) continue
            out += s
            used += len
        }
        return out
    }

    private val feelings = listOf(
        "sad", "stress", "anxious", "anxiety", "overwhelm", "lonely", "alone", "depress", "panic", "breakup", "broke up",
        "angry", "worried", "worry", "scared", "afraid", "cry", "hopeless", "overthink", "can't sleep", "cant sleep",
        "insomnia", "heartbroken", "grief", "tired of", "burnout", "burned out", "pressure", "nervous", "exam"
    )

    fun soundsEmotional(text: String): Boolean {
        val t = text.lowercase()
        return feelings.any { t.contains(it) }
    }

    /** Which packs a personality may draw from for this message. */
    fun packsFor(personaId: String, text: String): Set<String> = when (personaId) {
        "psychology" -> setOf("psychology")
        "roast", "mentor" -> if (soundsEmotional(text)) setOf("roast", "psychology") else setOf("roast")
        else -> if (soundsEmotional(text)) setOf("psychology") else emptySet()
    }
}
