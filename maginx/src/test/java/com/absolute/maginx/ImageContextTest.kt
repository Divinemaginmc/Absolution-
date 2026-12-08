package com.absolute.maginx

import com.absolute.maginx.ai.ImageContext
import com.absolute.maginx.data.ChatMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageContextTest {
    private fun message(id: String, text: String, role: String = "user", images: List<String> = emptyList()) =
        ChatMsg(id = id, role = role, text = text, time = 0, images = images)

    @Test fun onlyExplicitReferencesReuseRecentUserImages() {
        val photo = message("p", "compare these", images = listOf("photo.jpg"))
        val response = message("a", "Here is my comparison", "assistant", listOf("generated.jpg"))
        val followUp = message("q", "What does the screenshot say about MAGIN X?")
        assertEquals("p", ImageContext.referencedMessageId(listOf(photo, response, followUp), followUp))
        assertNull(ImageContext.referencedMessageId(listOf(photo, response), message("q", "How are you?")))
        assertNull(ImageContext.referencedMessageId(listOf(photo, response), message("q", "Compare the image", images = listOf("new.jpg"))))
        assertNull(ImageContext.referencedMessageId(listOf(response), followUp))
        val old = listOf(photo) + (1..7).map { message("$it", "more chat") }
        assertNull(ImageContext.referencedMessageId(old, followUp))
    }
}
