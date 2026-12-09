package com.absolute.maginx.plugins

import org.junit.Assert.*
import org.junit.Test

class CreativeActivityTest {
    @Test fun recordsRealConcurrentActionsAndTheirResults() {
        val a = CreativeActivity.start("trim_video", mapOf("input" to "a.mp4", "output" to "cut.mp4"))
        val b = CreativeActivity.start("inspect_video", mapOf("input" to "b.mp4"))
        CreativeActivity.finish(b, ToolResult("bad file", true))
        assertTrue(CreativeActivity.events.value.first { it.id == a }.running)
        assertEquals(false, CreativeActivity.events.value.first { it.id == b }.ok)
        CreativeActivity.finish(a, ToolResult("{\"file\":\"cut.mp4\"}"))
        val saved = CreativeActivity.events.value.first { it.id == a }
        assertFalse(saved.running)
        assertEquals(true, saved.ok)
        assertEquals("a.mp4", saved.input)
        assertEquals("cut.mp4", saved.output)
        assertTrue(saved.result.contains("cut.mp4"))
    }
    @Test fun keepsRunningEventsWhenHistoryIsTrimmed() {
        val running = CreativeActivity.start("trim_video", emptyMap())
        repeat(35) { val id = CreativeActivity.start("status", emptyMap()); CreativeActivity.finish(id, ToolResult("ok")) }
        assertTrue(CreativeActivity.events.value.any { it.id == running && it.running })
        CreativeActivity.finish(running, ToolResult("ok"))
    }
}
