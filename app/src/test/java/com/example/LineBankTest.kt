package com.example

import com.example.engine.cinema.LineBank
import com.example.ui.cinema.CutsceneLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v-2:4 Cinema line bank: placeholders, and the inline fallback when the bank isn't loaded. */
class LineBankTest {
    @Test fun fillsPlaceholders() {
        val v = mapOf("name" to "Kai", "villain" to "Vael", "partner" to "Razz")
        assertEquals("Kai, you just made Vael angry. Razz too.", LineBank.fill("{name}, you just made {villain} angry. {partner} too.", v))
        assertEquals("No placeholders here.", LineBank.fill("No placeholders here.", v))
    }

    @Test fun skipsLinesWithMissingValues() {
        assertNull(LineBank.fill("{name}, legend.", mapOf("name" to "")))
        assertNull(LineBank.fill("{name}, legend.", emptyMap()))
    }

    @Test fun scriptFallsBackToInlineLinesWhenBankMissing() {
        val beats = CutsceneLines.script("mvp", name = "Kai")
        assertEquals(2, beats.size)
        assertTrue(beats.all { it.bank.isNotEmpty() })
    }
}
