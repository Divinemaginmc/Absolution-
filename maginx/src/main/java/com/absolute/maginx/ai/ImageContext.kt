package com.absolute.maginx.ai

import com.absolute.maginx.data.ChatMsg

/** Resend only an explicitly referenced, recent user image. Never attach an old photo to unrelated chat. */
object ImageContext {
    private val imageReference = Regex("(?i)\\b(image|images|picture|pictures|photo|photos|screenshot|screenshots|pic|pics)\\b")

    fun referencedMessageId(history: List<ChatMsg>, current: ChatMsg): String? {
        if (current.images.isNotEmpty() || !imageReference.containsMatchIn(current.text)) return null
        return history.asSequence().filter { it.id != current.id }.toList().takeLast(6)
            .lastOrNull { it.role == "user" && it.images.isNotEmpty() }?.id
    }
}
