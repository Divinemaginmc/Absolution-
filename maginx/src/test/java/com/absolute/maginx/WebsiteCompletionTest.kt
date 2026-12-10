package com.absolute.maginx

import com.absolute.maginx.ai.ChatEngine
import com.absolute.maginx.ai.Studio
import com.absolute.maginx.ai.WebsiteCompletion
import com.absolute.maginx.data.ChatMsg
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WebsiteCompletionTest {
    private fun result(text: String, partial: Boolean = false) = ChatEngine.Result(text, "", "test", 1L, partial = partial)
    private val incomplete = "Here's your site:\n```html\n<!-- index.html -->\n<!doctype html><html><body>unfinished"
    private val incompleteClosed = "$incomplete\n```"
    private val complete = "Built it:\n```html\n<!-- index.html -->\n<!doctype html><html><body>Complete</body></html>\n```"
    private fun msg(id: String, role: String, text: String) = ChatMsg(id = id, role = role, text = text, time = 1L)

    @Test fun onlyFirstPlainIncompleteHtmlIsEligible() {
        assertTrue(WebsiteCompletion.shouldRetry(result(incomplete, true), false, true))
        assertTrue(WebsiteCompletion.shouldRetry(result(incomplete), false, true))
        assertTrue(WebsiteCompletion.shouldRetry(result(incompleteClosed), false, true))
        assertTrue(WebsiteCompletion.shouldRetry(result("```html\n<!doctype html><head>\n```"), false, true))
        assertFalse(WebsiteCompletion.shouldRetry(result(complete), false, true))
        assertFalse(WebsiteCompletion.shouldRetry(result("What name should I use?"), false, true))
        assertFalse(WebsiteCompletion.shouldRetry(result(incomplete, true), true, true))
        assertFalse(WebsiteCompletion.shouldRetry(result(incomplete, true), false, false))
        assertFalse(WebsiteCompletion.shouldRetry(result("```css\nbody {\n```"), false, true))
    }

    @Test fun acceptsOnlyValidNonpartialStandaloneFileAndRetriesOnce() = runBlocking {
        val original = result(incomplete, true)
        var calls = 0
        val improved = WebsiteCompletion.recover(original, false, true) { instruction ->
            calls++
            assertTrue(instruction.contains("visual direction and colors"))
            result(complete)
        }
        assertEquals(1, calls)
        assertEquals(complete, improved.text)
        assertTrue(WebsiteCompletion.isUsableRetry(improved))
        assertFalse(WebsiteCompletion.isUsableRetry(result(complete, true)))
        assertFalse(WebsiteCompletion.isUsableRetry(result(incompleteClosed)))
        assertFalse(WebsiteCompletion.isUsableRetry(result(complete.replace("</body>", "<script src='app.js'></script></body>"))))
        assertSame(original, WebsiteCompletion.recover(original, false, true) { calls++; result(incompleteClosed) })
        assertEquals(2, calls)
        assertSame(original, WebsiteCompletion.recover(original, true, true) { fail("must not rewrite existing project"); null })
        assertSame(original, WebsiteCompletion.recover(original, false, false) { fail("must not rerun tool tasks"); null })
        assertSame(original, WebsiteCompletion.recover(original, false, true) { null })
    }

    @Test fun incompleteHtmlCannotReplaceLastProjectVersion() {
        val u = msg("u", "user", "Build a portfolio website for minecraft")
        val good = msg("a1", "assistant", complete)
        val bad = msg("a2", "assistant", incompleteClosed)
        assertTrue(Studio.project(listOf(u, bad), "default").versions.isEmpty())
        val project = Studio.project(listOf(u, good, bad), "default")
        assertEquals(1, project.versions.size)
        assertEquals("a1", project.head?.msgId)
        assertTrue(project.head!!.files.getValue("index.html").contains("Complete"))
    }
}
