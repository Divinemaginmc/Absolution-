package com.example

import com.example.ui.chat.CheatCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 🪄 Cheat-code parsing: plain-words summons, aliases, typos and autocomplete. */
class CheatCodesTest {

    @Test fun plainWordsInTheAiChannelBecomeCodes() {
        assertEquals("/summon entity303", CheatCodes.natural("Ok unionize then I want team fight summon entity 303"))
        assertEquals("/summon herobrine", CheatCodes.natural("summon herobrine"))
        assertEquals("/summon warden", CheatCodes.natural("bring in the warden"))
        assertEquals("/battle", CheatCodes.natural("let's start a war"))
        assertEquals("/battle", CheatCodes.natural("I want team fight"))
        assertEquals("/surrender", CheatCodes.natural("ok i surrender"))
        assertNull(CheatCodes.natural("how was your day"))
        assertNull(CheatCodes.natural("what's a team player"))
    }

    @Test fun aliasesAndMobNamesResolve() {
        assertEquals("battle", CheatCodes.find("war")?.name)
        assertEquals("battle", CheatCodes.find("/teamfight")?.name)
        assertEquals("nuke", CheatCodes.find("ultimate")?.name)
        assertEquals("help", CheatCodes.find("cheats")?.name)
        assertEquals("e303", CheatCodes.mobId("entity 303"))
        assertEquals("e303", CheatCodes.mobId("Entity303"))
        assertEquals("herobrine", CheatCodes.mobId("hb"))
        assertEquals("shades", CheatCodes.mobId("sunglasses"))
    }

    /** v-2:4 cast names resolve to the same internal ids (old names keep working too). */
    @Test fun newCastNamesAreAliases() {
        assertEquals("e303", CheatCodes.mobId("Razz"))
        assertEquals("herobrine", CheatCodes.mobId("vael"))
        assertEquals("dragon", CheatCodes.mobId("Nyxara"))
        assertEquals("warden", CheatCodes.mobId("thrum"))
        assertEquals("golem", CheatCodes.mobId("ferro"))
        assertEquals("creeper", CheatCodes.mobId("ruckus"))
        assertEquals("shades", CheatCodes.mobId("slick"))
        assertEquals("allay", CheatCodes.mobId("lumi"))
        assertEquals("villager", CheatCodes.mobId("barto"))
        assertEquals("skeleton", CheatCodes.mobId("rattles"))
        assertEquals("/summon razz", CheatCodes.natural("summon razz now"))
        assertEquals("/summon entity303", CheatCodes.natural("summon entity 303"))
    }

    @Test fun registryHasNoClashes() {
        val words = CheatCodes.ALL.flatMap { listOf(it.name) + it.aliases }
        assertEquals(words.size, words.toSet().size)
        assertTrue(CheatCodes.ALL.size >= 70)
    }

    @Test fun typosAndAutocomplete() {
        assertEquals("summon", CheatCodes.closest("sumon")?.name)
        assertEquals("summon", CheatCodes.suggest("/su").first().name)
        assertEquals(listOf("summon"), CheatCodes.suggest("/summon e").map { it.name })
        assertTrue(CheatCodes.suggest("/").map { it.name }.containsAll(listOf("battle", "summon", "help")))
        assertTrue(CheatCodes.suggest("hello").isEmpty())
    }
}
