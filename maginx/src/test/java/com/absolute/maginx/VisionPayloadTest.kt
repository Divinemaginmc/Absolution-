package com.absolute.maginx

import com.absolute.maginx.ai.ChatEngine
import com.absolute.maginx.ai.Gateways
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VisionPayloadTest {
    @Test fun imageBytesStayOnTheUserTurnWithAndWithoutTools() {
        val engine = ChatEngine { "" }
        val gateway = Gateways.all.first { it.id == "kilo" }
        val messages = listOf(ChatEngine.Msg("system", "Answer the question"),
            ChatEngine.Msg("user", "What is in this?", listOf("encoded-photo-1", "encoded-photo-2")))
        for (plain in listOf(false, true)) {
            val wire = JSONObject(engine.payload("model", messages, 0.4, gateway, false,
                tools = if (plain) listOf(mapOf("type" to "function")) else emptyList(), plain = plain))
            val user = wire.getJSONArray("messages").getJSONObject(1)
            assertEquals("user", user.getString("role"))
            val parts = user.getJSONArray("content")
            assertEquals("What is in this?", parts.getJSONObject(0).getString("text"))
            assertEquals("data:image/jpeg;base64,encoded-photo-1", parts.getJSONObject(1).getJSONObject("image_url").getString("url"))
            assertEquals("data:image/jpeg;base64,encoded-photo-2", parts.getJSONObject(2).getJSONObject("image_url").getString("url"))
        }
    }

    @Test fun genericAutoTextGatewayIsNotASelectionForVision() {
        assertTrue(Gateways.all.first { it.id == "grexlabs" }.vision.isEmpty())
        assertTrue(ChatEngine { "" }.candidates("auto", false, true).none { it.first.id == "grexlabs" })
    }
}
