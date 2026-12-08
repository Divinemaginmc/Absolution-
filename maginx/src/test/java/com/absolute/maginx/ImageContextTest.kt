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

    @Test fun currentUploadWinsAndExplicitFollowupReusesIt() {
        val photo = message("p", "", images = listOf("first.jpg", "second.jpg"))
        val reply = message("a", "Here it is", "assistant")
        val current = message("q", "what is in the picture?", images = listOf("new.jpg"))
        assertEquals(listOf("new.jpg"), ImageContext.pathsForTurn(listOf(photo, reply, current), current))
        val follow = message("f", "what does this screenshot say?")
        assertEquals(listOf("first.jpg", "second.jpg"), ImageContext.pathsForTurn(listOf(photo, reply, follow), follow))
        assertEquals(emptyList<String>(), ImageContext.pathsForTurn(listOf(photo, reply), message("q", "hello")))
        assertEquals(listOf("new.jpg"), ImageContext.pathsForTurn(emptyList(), current))
    }

    @Test fun identifiesMissingImageResponsesWithoutFlaggingOrdinaryDescriptions() {
        listOf("There's no image attached to your message.", "I can't see the image.",
            "The screenshot was not received.").forEach { org.junit.Assert.assertTrue(it, ImageContext.deniesReceivingImage(it)) }
        listOf("The image shows no people.", "I can't see the text clearly in the picture.",
            "There is no battery icon in this image.").forEach { org.junit.Assert.assertFalse(it, ImageContext.deniesReceivingImage(it)) }
    }
}
