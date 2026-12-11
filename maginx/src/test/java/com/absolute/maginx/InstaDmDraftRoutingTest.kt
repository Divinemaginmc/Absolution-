package com.absolute.maginx

import com.absolute.maginx.ai.InstaDmDraftRouting
import org.junit.Assert.assertEquals
import org.junit.Test

class InstaDmDraftRoutingTest {
    @Test fun doesNotSilentlySwitchBetweenAvailableInboxes() {
        assertEquals(InstaDmDraftRouting.Choice.ASK, InstaDmDraftRouting.choose("Draft a reply", true, true, emptySet()))
        assertEquals(InstaDmDraftRouting.Choice.INSTADM, InstaDmDraftRouting.choose("Draft a reply", true, true, setOf("instadm")))
        assertEquals(InstaDmDraftRouting.Choice.ZERNIO, InstaDmDraftRouting.choose("Draft a reply", true, true, setOf("zernio")))
        assertEquals(InstaDmDraftRouting.Choice.ASK, InstaDmDraftRouting.choose("Draft a reply", true, true, setOf("zernio", "instadm")))
        assertEquals(InstaDmDraftRouting.Choice.INSTADM, InstaDmDraftRouting.choose("Use InstaDM to draft", true, true, setOf("zernio")))
        assertEquals(InstaDmDraftRouting.Choice.ZERNIO, InstaDmDraftRouting.choose("Use Zernio", true, true, setOf("instadm")))
        assertEquals(InstaDmDraftRouting.Choice.ASK, InstaDmDraftRouting.choose("Use InstaDM", false, true, emptySet()))
    }
}
