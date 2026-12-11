package com.absolute.maginx.ai

/** Avoid silently switching to a different inbox when both Instagram connectors are enabled. */
internal object InstaDmDraftRouting {
    enum class Choice { INSTADM, ZERNIO, ASK }
    fun choose(text: String, instaAvailable: Boolean, zernioAvailable: Boolean, recentSources: Set<String>): Choice {
        val mentionsInstaDm = Regex("(?i)\\binstadm\\b").containsMatchIn(text)
        val mentionsZernio = Regex("(?i)\\bzernio\\b").containsMatchIn(text)
        if (mentionsInstaDm && mentionsZernio) return Choice.ASK
        if (mentionsZernio) return Choice.ZERNIO
        if (mentionsInstaDm) return if (instaAvailable) Choice.INSTADM else Choice.ASK
        if (!instaAvailable) return Choice.ZERNIO
        if (!zernioAvailable) return Choice.INSTADM
        return when (recentSources) {
            setOf("instadm") -> Choice.INSTADM
            setOf("zernio") -> Choice.ZERNIO
            else -> Choice.ASK
        }
    }
}
