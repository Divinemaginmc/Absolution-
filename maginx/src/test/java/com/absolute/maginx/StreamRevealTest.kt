package com.absolute.maginx

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class StreamRevealTest {
    @Test fun waitsBrieflyForAWordAndFlushesWithoutBreakingEmoji() {
        assertEquals(0, StreamReveal.next("hello", 0, false))
        assertEquals(5, StreamReveal.next("hello", 0, true))
        val text = "A complete word and a finalfrag"
        val end = StreamReveal.next(text, 0, false)
        assertTrue(end > 0 && text[end - 1].isWhitespace())
        val emoji = "hello 😀"
        assertEquals(emoji.length, StreamReveal.next(emoji, 0, true))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun newTextAfterIdleIsNeverStrandedAndFinalTextIsFlushed() = runTest {
        val updates = mutableListOf<String>()
        val typer = Typer(this) { text, _ -> updates += text }
        typer.push("Hello ", "")
        runCurrent()
        assertEquals("Hello ", updates.last())
        advanceTimeBy(300); runCurrent()
        typer.push("Hello world", "")
        advanceTimeBy(280); runCurrent()
        assertEquals("Hello world", updates.last())
        typer.push("Hello world!", "")
        typer.drain()
        assertEquals("Hello world!", updates.last())
        typer.stop()
    }
}
