package com.absolute.maginx

import com.absolute.maginx.ai.CreativeAdaptation
import com.absolute.maginx.ai.TopicRouter
import org.junit.Assert.*
import org.junit.Test

class CreativeAdaptationTest {
    @Test fun autoKeepsIdentityButReceivesRelevantCraftGuidance() {
        val code = TopicRouter.route("Debug this Kotlin exception")
        assertEquals("coder", code)
        assertTrue(CreativeAdaptation.rule(code, "Debug this Kotlin exception").contains("Never claim"))
        assertTrue(CreativeAdaptation.rule("story", "continue").contains("continuation"))
    }
    @Test fun roastDoesNotOverrideDistressAndIsNotForced() {
        assertTrue(CreativeAdaptation.rule("psychoroast", "I feel lonely, roast me").contains("do not roast vulnerability"))
        assertTrue(CreativeAdaptation.rule("psychoroast", "roast my bad cooking").contains("A roast was requested"))
        assertTrue(CreativeAdaptation.rule("psychoroast", "Why is my friend upset?").contains("Do not force a roast"))
        assertTrue(CreativeAdaptation.rule("psychoroast", "make it shorter", "roast my bad cooking").contains("A roast was requested"))
    }
}
