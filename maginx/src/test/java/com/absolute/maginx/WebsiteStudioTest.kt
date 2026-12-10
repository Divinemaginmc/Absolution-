package com.absolute.maginx

import com.absolute.maginx.ai.Skills
import com.absolute.maginx.ai.Studio
import com.absolute.maginx.ai.WebsiteFiles
import com.absolute.maginx.data.ChatMsg
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WebsiteStudioTest {
    private val page = "<!doctype html><html><head><meta charset=\"utf-8\"></head><body><h1>Hello</h1></body></html>"
    private fun msg(id: String, role: String, text: String, pending: Boolean = false, error: Boolean = false) =
        ChatMsg(id = id, role = role, text = text, time = 1L, pending = pending, error = error)

    @Test fun websiteRoutingKeepsQuestionsAndNativeRequestsOut() {
        assertTrue(Studio.wants("Build a website for my bakery"))
        assertTrue(Studio.wants("Create a landing page for my product"))
        assertTrue(Studio.wants("Build a website for Android phones"))
        assertFalse(Studio.wants("How do I create a website?"))
        assertFalse(Studio.wants("Build an Android app for my business"))
        assertFalse(Studio.wants("Build an APK for my website"))
        assertEquals(-1, Studio.start(listOf(msg("u", "user", "/vibe build an Android app")), "coder"))
    }

    @Test fun screenshotRequestStartsWebsiteStudio() {
        assertTrue(Studio.wants("Build a portfolio website for minecraft"))
        assertEquals(0, Studio.start(listOf(msg("u", "user", "Build a portfolio website for minecraft")), "default"))
    }

    @Test fun briefIsAnOptInSwitchableSkillAndDoesNotRewriteTheUser() {
        val skill = Skills.byId("website_brief")!!
        assertTrue(skill.defaultOn)
        assertTrue(skill.instruction.contains("Preserve explicit names"))
        assertTrue(skill.instruction.contains("Never silently change the goal"))
        assertFalse(skill.applies("default", "hello"))
        assertTrue(Studio.promptBlock(Studio.Project(emptyList())).contains("one complete index.html"))
    }

    @Test fun websiteCraftIsSwitchableAndOnlyJoinsWebsiteBuildTurns() {
        val craft = Skills.byId("website_craft")!!
        assertTrue(craft.defaultOn)
        assertTrue(craft.instruction.contains("original purpose"))
        assertTrue(craft.instruction.contains("what was actually tested"))
        assertFalse(craft.applies("default", "hello"))
        assertTrue(Skills.websiteBuildSkills({ true }, false).isEmpty())
        assertEquals(listOf("website_brief", "website_craft"), Skills.websiteBuildSkills({ true }, true).map { it.id })
        assertEquals(listOf("website_brief"), Skills.websiteBuildSkills({ it.id != "website_craft" }, true).map { it.id })
        assertTrue(Skills.websiteBuildSkills({ false }, true).isEmpty())
    }

    @Test fun oversizedUnseenFilesMustNotBeRewrittenFromMemory() {
        val version = Studio.Version(1, "a", mapOf("index.html" to "x".repeat(100)), listOf("index.html"))
        val prompt = Studio.promptBlock(Studio.Project(listOf(version)), budget = 20)
        assertTrue(prompt.contains("Never invent or rewrite an unseen file from memory"))
        assertFalse(prompt.contains("rewrite it completely"))
        assertFalse(prompt.contains("--- index.html ---"))
    }

    @Test fun writesActualFileAndDoesNotUseUntrustedIdsAsPaths() {
        val root = Files.createTempDirectory("website-test").toFile()
        try {
            val result = WebsiteFiles.save(root, "../../other", "../one", mapOf("index.html" to page))
            assertTrue(result.isFile)
            assertEquals(page, result.readText())
            assertTrue(result.canonicalPath.startsWith(root.canonicalPath + java.io.File.separator))
            WebsiteFiles.delete(root, "../../other")
            assertFalse(result.exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun concurrentBackgroundAndCardSavesKeepACompleteFile() {
        val root = Files.createTempDirectory("website-save-race").toFile()
        val pool = Executors.newFixedThreadPool(12)
        try {
            repeat(5) { attempt ->
                val start = CountDownLatch(1)
                val futures = (0 until 12).map {
                    pool.submit<java.io.File> {
                        check(start.await(5, TimeUnit.SECONDS))
                        WebsiteFiles.save(root, "thread", "reply-$attempt", mapOf("index.html" to page))
                    }
                }
                start.countDown()
                val files = futures.map { it.get(10, TimeUnit.SECONDS) }
                assertEquals(1, files.map { it.canonicalPath }.distinct().size)
                assertEquals(page, files.first().readText())
                assertEquals(listOf("index.html"), files.first().parentFile.list()?.sorted())
            }
        } finally {
            pool.shutdownNow()
            pool.awaitTermination(5, TimeUnit.SECONDS)
            root.deleteRecursively()
        }
    }

    @Test fun rejectsIncompleteAndMultiFileProjects() {
        assertThrows(IllegalArgumentException::class.java) { WebsiteFiles.html(mapOf("index.html" to "<html>incomplete")) }
        assertThrows(IllegalArgumentException::class.java) { WebsiteFiles.html(mapOf("index.html" to page, "app.js" to "x")) }
        assertThrows(IllegalArgumentException::class.java) { WebsiteFiles.html(mapOf("index.html" to page.replace("</body>", "<script src='app.js'></script></body>"))) }
    }

    @Test fun interruptedRepliesDoNotBecomeWebsiteVersions() {
        val request = msg("u", "user", "Build a website for my bakery")
        val response = "```html\n<!-- index.html -->\n$page\n```"
        assertTrue(Studio.project(listOf(request, msg("p", "assistant", response, pending = true)), "coder").versions.isEmpty())
        assertTrue(Studio.project(listOf(request, msg("e", "assistant", response, error = true)), "coder").versions.isEmpty())
        assertEquals(1, Studio.project(listOf(request, msg("a", "assistant", response)), "coder").versions.size)
    }
}
