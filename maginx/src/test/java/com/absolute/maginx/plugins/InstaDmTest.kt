package com.absolute.maginx.plugins

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class InstaDmTest {
    private class FakeReader : InstaDmReader {
        val calls = mutableListOf<String>()
        override fun mailbox(limit: Int): String { calls += "mailbox:$limit"; return "{\"threads\":[]}" }
        override fun thread(threadId: String, limit: Int): String { calls += "thread:$threadId:$limit"; return "{\"messages\":[]}" }
    }

    @Test fun optInAndNotConnectedByDefault() {
        val dir = Files.createTempDirectory("instadm-test").toFile()
        try {
            val host = PluginHost(dir.resolve("plugins"), dir.resolve("workspace"))
            host.ensureStarter()
            assertFalse(host.isInstalled(Catalog.instaDmExperimental.id))
            val p = host.install(Catalog.instaDmExperimental)
            assertEquals(setOf("list_threads", "read_thread"), host.exposed().filter { it.plugin.id == p.id }.map { it.tool.name }.toSet())
            val tool = host.exposed().first { it.plugin.id == p.id && it.tool.name == "list_threads" }
            val result = host.call(tool.fn, "{}", listOf(tool)).second
            assertTrue(result.isError)
            assertTrue(result.text.contains("not connected"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun killSwitchRejectsCachedToolListAndDoesNotDisableOtherPlugins() {
        val dir = Files.createTempDirectory("instadm-kill").toFile()
        try {
            val host = PluginHost(dir.resolve("plugins"), dir.resolve("workspace"))
            val other = host.install(Catalog.fetch)
            val p = host.install(Catalog.instaDmExperimental)
            val fake = FakeReader()
            host.instaDmReader = fake
            val cached = host.exposed()
            val fn = cached.first { it.plugin.id == p.id && it.tool.name == "list_threads" }.fn
            assertFalse(host.call(fn, "{}", cached).second.isError)
            host.setEnabled(p.id, false)
            assertTrue(host.isEnabled(other.id))
            assertTrue(host.call(fn, "{}", cached).second.isError)
            assertEquals(listOf("mailbox:20"), fake.calls)
            host.setEnabled(p.id, true)
            assertFalse(host.call(fn, "{}", cached).second.isError)
            host.uninstall(p.id)
            assertTrue(host.call(fn, "{}", cached).second.isError)
            assertEquals(2, fake.calls.size)
        } finally { dir.deleteRecursively() }
    }

    @Test fun readOnlyExactIdBoundedAndErrorsNeverLeak() {
        val fake = FakeReader()
        val server = InstaDmServer { fake }
        assertTrue(server.call("send_text", mapOf("thread_id" to "123", "text" to "hi")).isError)
        assertTrue(server.call("read_thread", mapOf("thread_id" to "group title")).isError)
        assertTrue(server.call("read_thread", emptyMap()).isError)
        assertFalse(server.call("read_thread", mapOf("thread_id" to "123", "limit" to 999)).isError)
        assertEquals(listOf("thread:123:50"), fake.calls)
        val bad = InstaDmServer { object : InstaDmReader {
            override fun mailbox(limit: Int): String = throw IllegalStateException("secret cookie value")
            override fun thread(threadId: String, limit: Int): String = error("secret cookie value")
        } }
        val result = bad.call("list_threads", emptyMap())
        assertTrue(result.isError)
        assertFalse(result.text.contains("secret"))
    }
}
