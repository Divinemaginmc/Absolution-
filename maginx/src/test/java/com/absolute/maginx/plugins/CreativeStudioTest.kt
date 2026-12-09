package com.absolute.maginx.plugins

import com.absolute.maginx.ai.Risk
import com.absolute.maginx.data.ToolUse
import org.junit.Assert.*
import org.junit.Test

class CreativeStudioTest {
    private fun use(tool: String, ok: Boolean, result: String = "result") = ToolUse("Creative Studio", "🎬", tool, "", result, ok, 1)
    private val keys = setOf("Creative Studio" to "status", "Creative Studio" to "trim_video", "Creative Studio" to "write_document")

    @Test fun routesCreativeActionsButNotGeneralConversation() {
        assertTrue(CreativeStudioIntent.wantsFile("Trim my video to ten seconds"))
        assertTrue(CreativeStudioIntent.wantsFile("make a DOCX document"))
        assertTrue(CreativeStudioIntent.wantsFile("resize this photo"))
        assertFalse(CreativeStudioIntent.wantsFile("what is FFmpeg?"))
    }
    @Test fun onlySuccessfulCreativeOutputIsEvidence() {
        assertNotNull(CreativeStudioIntent.warning(emptyList(), keys))
        assertNotNull(CreativeStudioIntent.warning(listOf(use("status", true)), keys))
        assertTrue(CreativeStudioIntent.warning(listOf(use("trim_video", false, "missing input")), keys)!!.contains("missing input"))
        assertNull(CreativeStudioIntent.warning(listOf(use("trim_video", true)), keys))
        assertNotNull(CreativeStudioIntent.warning(listOf(use("trim_video", true), use("status", false)), keys))
    }
    @Test fun writingSharedDownloadsRequiresConfirmationWhenEnabled() {
        val server = CreativeStudioServer { null }
        val edit = server.tools.first { it.name == "trim_video" }
        val read = server.tools.first { it.name == "inspect_video" }
        assertTrue(Risk.sensitive(ExposedTool("creative__trim_video", Catalog.creativeStudio, edit)))
        assertFalse(Risk.sensitive(ExposedTool("creative__inspect_video", Catalog.creativeStudio, read)))
    }
}
