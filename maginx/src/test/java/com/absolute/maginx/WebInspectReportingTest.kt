package com.absolute.maginx

import com.absolute.maginx.plugins.WebInspectServer
import com.absolute.maginx.plugins.WebProbe
import org.junit.Assert.*
import org.junit.Test

class WebInspectReportingTest {
    private val page = """<!doctype html><html><head><title>Sample</title><meta charset="utf-8"><meta name="viewport" content="width=device-width"><style>body{margin:0}</style></head><body><h1>Test</h1></body></html>"""

    @Test fun failedOrIncompleteBrowserCheckNeverClaimsLiveSuccess() {
        val failed = WebInspectServer { null }.call("inspect_page", mapOf("html" to page))
        assertTrue(failed.text.contains("static checks only"))
        assertFalse(failed.text.contains("Live browser check (Android WebView"))
        val empty = WebInspectServer { WebProbe { _, _, _ -> emptyMap() } }.call("inspect_page", mapOf("html" to page))
        assertTrue(empty.text.contains("incomplete or timed out"))
        assertFalse(empty.text.contains("No script or loading errors"))
    }

    @Test fun successfulCheckIsExplicitlyLimitedAndReportsObservedErrors() {
        val ok = WebInspectServer { WebProbe { _, _, _ -> mapOf("width" to 412, "scrollWidth" to 412, "errors" to emptyList<String>()) } }
            .call("inspect_page", mapOf("html" to page))
        assertTrue(ok.text.contains("No script or loading errors observed"))
        assertTrue(ok.text.contains("interactions were not tested"))
        val bad = WebInspectServer { WebProbe { _, _, _ -> mapOf("width" to 412, "scrollWidth" to 600, "errors" to listOf("script failed")) } }
            .call("inspect_page", mapOf("html" to page))
        assertTrue(bad.text.contains("script failed"))
        assertTrue(bad.text.contains("Horizontal overflow"))
    }

    @Test fun cleanStaticLintIsNotCalledAFullAudit() {
        val result = WebInspectServer { null }.call("lint_html", mapOf("html" to page))
        assertTrue(result.text.contains("limited static checks"))
        assertTrue(result.text.contains("not a functionality, security or accessibility audit"))
    }
}
