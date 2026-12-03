package com.absolute.maginx

import com.absolute.maginx.ai.Gateways
import com.absolute.maginx.ai.Personas
import com.absolute.maginx.ai.PromptBuilder
import com.absolute.maginx.data.Source
import com.absolute.maginx.ui.MdBlock
import com.absolute.maginx.ui.MdParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaginXLogicTest {

    @Test
    fun allRequiredPersonalitiesExist() {
        val ids = Personas.all.map { it.id }
        for (id in listOf("default", "psychology", "mentor", "roast", "search", "learning")) {
            assertTrue("missing $id", id in ids)
        }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(Personas.byId("search").alwaysSearch)
        assertEquals("default", Personas.byId("nope").id)
        Personas.all.forEach { assertTrue(it.suggestions.size >= 3) }
    }

    @Test
    fun psychologyHasSafetyLanguage() {
        val p = Personas.byId("psychology").prompt.lowercase()
        assertTrue(p.contains("not a licensed therapist"))
        assertTrue(p.contains("emergency"))
    }

    @Test
    fun fallbackOrderStartsWithGeminiThenGrexAndEndsWithPollinations() {
        val ids = Gateways.all.map { it.id }
        assertEquals("gemini", ids.first())
        assertEquals("grexlabs", ids[1])
        assertEquals("pollinations", ids.last())
        assertTrue(Gateways.all.filter { it.id == "grexlabs" }.all { g -> g.models.all { it.endsWith(":free") } })
    }

    @Test
    fun systemPromptIncludesEverything() {
        val s = PromptBuilder.system(
            Personas.byId("mentor"), "Ade", "Student", "Short answers", listOf("Loves phonk"), "Use Swahili",
            listOf(Source("Wiki", "https://w.org", "snippet")), "Monday 1 December 2026"
        )
        assertTrue(s.contains("Ade"))
        assertTrue(s.contains("Loves phonk"))
        assertTrue(s.contains("Use Swahili"))
        assertTrue(s.contains("[1] Wiki"))
        assertTrue(s.contains("Short answers"))
    }

    @Test
    fun titles() {
        assertEquals("New chat", PromptBuilder.titleFrom("   "))
        assertEquals("Hello there.", PromptBuilder.titleFrom("hello there. how are you"))
        assertTrue(PromptBuilder.titleFrom("a".repeat(100)).endsWith("…"))
    }

    @Test
    fun memoryCommands() {
        assertEquals("I love phonk", PromptBuilder.memoryCommand("Remember that I love phonk."))
        assertEquals("my cat is Luna", PromptBuilder.memoryCommand("please remember my cat is Luna"))
        assertNull(PromptBuilder.memoryCommand("Do you remember the song?"))
    }

    @Test
    fun imagePromptsAndSearchIntent() {
        assertEquals("a red fox", PromptBuilder.imagePrompt("/image a red fox"))
        assertEquals("a dragon at sunset", PromptBuilder.imagePrompt("Draw me a picture of a dragon at sunset"))
        assertNull(PromptBuilder.imagePrompt("How do I draw better?"))
        assertTrue(PromptBuilder.wantsSearch("What's the latest news on AI"))
        assertFalse(PromptBuilder.wantsSearch("Explain recursion"))
    }

    @Test
    fun thinkSplitting() {
        assertEquals("Answer" to "hmm", PromptBuilder.splitThink("<think>hmm</think>Answer"))
        assertEquals("" to "still going", PromptBuilder.splitThink("<think>still going"))
        assertEquals("plain" to "", PromptBuilder.splitThink("plain"))
    }

    @Test
    fun speakableStripsMarkdown() {
        val s = PromptBuilder.speakable("# Hi\n**bold** [link](https://x.y) [1]\n```kotlin\nval x = 1\n```")
        assertFalse(s.contains("*"))
        assertFalse(s.contains("https"))
        assertTrue(s.contains("link"))
        assertTrue(s.contains("(code block)"))
    }

    @Test
    fun markdownParser() {
        val md = "# Title\n\nSome **text**\nmore\n\n- one\n- two\n1. first\n\n```kotlin\nval a = 1\n```\n\n| A | B |\n|---|---|\n| 1 | 2 |\n\n> quote\n---"
        val b = MdParser.parse(md)
        assertEquals(MdBlock.Heading(1, "Title"), b[0])
        assertEquals(MdBlock.Para("Some **text**\nmore"), b[1])
        assertEquals(MdBlock.Bullet("one", null, 0), b[2])
        assertEquals(MdBlock.Bullet("first", "1", 0), b[4])
        assertEquals(MdBlock.Code("kotlin", "val a = 1"), b[5])
        assertEquals(MdBlock.Table(listOf(listOf("A", "B"), listOf("1", "2"))), b[6])
        assertEquals(MdBlock.Quote("quote"), b[7])
        assertEquals(MdBlock.Rule, b[8])
        assertEquals(9, b.size)
    }

    @Test
    fun unfinishedCodeFenceWhileStreaming() {
        val b = MdParser.parse("Here:\n```py\nprint(1)")
        assertEquals(MdBlock.Code("py", "print(1)"), b.last())
    }
}
