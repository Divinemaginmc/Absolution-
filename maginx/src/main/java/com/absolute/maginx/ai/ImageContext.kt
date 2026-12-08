package com.absolute.maginx.ai

import com.absolute.maginx.data.ChatMsg

/** Resend only an explicitly referenced, recent user image. Never attach an old photo to unrelated chat. */
object ImageContext {
    private val imageReference = Regex("(?i)\\b(image|images|picture|pictures|photo|photos|screenshot|screenshots|pic|pics)\\b")

    /** Current uploads take priority; a referenced earlier upload is resent on the current user turn. */
    fun pathsForTurn(history: List<ChatMsg>, current: ChatMsg): List<String> =
        current.images.ifEmpty {
            val id = referencedMessageId(history, current)
            history.firstOrNull { it.id == id }?.images.orEmpty()
        }

    // A vision provider may accept a multimodal payload yet say it received no image.
    // This is a conservative retry signal, not proof that other descriptions are accurate.
    fun deniesReceivingImage(text: String): Boolean {
        val s = text.lowercase()
        val image = "(?:image|photo|picture|attachment|screenshot)"
        return Regex("\\b(?:no|without)\\s+(?:(?:attached|uploaded)\\s+)?$image\\b").containsMatchIn(s) ||
            Regex("\\b(?:don't see|dont see|can't see|cannot see|unable to see)\\s+(?:(?:the|your|an?|any)\\s+)?$image\\b").containsMatchIn(s) ||
            Regex("\\b$image\\b.{0,35}\\b(?:not attached|not provided|wasn't attached|isn't attached|not visible|not received|missing)\\b").containsMatchIn(s)

    }

    fun referencedMessageId(history: List<ChatMsg>, current: ChatMsg): String? {
        if (current.images.isNotEmpty() || !imageReference.containsMatchIn(current.text)) return null
        return history.asSequence().filter { it.id != current.id }.toList().takeLast(6)
            .lastOrNull { it.role == "user" && it.images.isNotEmpty() }?.id
    }
}
