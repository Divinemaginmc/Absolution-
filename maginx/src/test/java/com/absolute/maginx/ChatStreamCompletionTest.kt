package com.absolute.maginx

import com.absolute.maginx.ai.ChatEngine
import com.absolute.maginx.ai.Gateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Real HTTP/SSE sockets with simulated providers; no external models or user data involved. */
@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
class ChatStreamCompletionTest {
    private class Server(private val reply: (Socket) -> Unit) : AutoCloseable {
        private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val url get() = "http://127.0.0.1:${server.localPort}/v1/chat/completions"
        init {
            Thread {
                val socket = runCatching { server.accept() }.getOrNull() ?: return@Thread
                socket.use { s ->
                    try {
                        val input = BufferedInputStream(s.getInputStream())
                        fun line(): String {
                            val b = StringBuilder()
                            while (true) { val c = input.read(); if (c < 0 || c == 10) break; if (c != 13) b.append(c.toChar()) }
                            return b.toString()
                        }
                        line()
                        var length = 0
                        while (true) {
                            val l = line(); if (l.isEmpty()) break
                            if (l.startsWith("content-length:", true)) length = l.substringAfter(':').trim().toInt()
                        }
                        repeat(length) { input.read() }
                        s.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\n\r\n".toByteArray()); flush()
                        }
                        reply(s)
                    } catch (_: Exception) { }
                }
            }.apply { isDaemon = true; start() }
        }
        override fun close() { server.close() }
    }

    private fun event(s: Socket, json: String) {
        val data = "data: $json\n\n".toByteArray()
        s.getOutputStream().apply { write("${data.size.toString(16)}\r\n".toByteArray()); write(data); write("\r\n".toByteArray()); flush() }
    }
    private fun gateway(id: String, url: String) = Gateway(id, id, url, null, listOf("test"))
    private val messages = listOf(ChatEngine.Msg("user", "hello"))
    private fun withMain(block: suspend () -> Unit) {
        val main = newSingleThreadContext("test-main")
        Dispatchers.setMain(main)
        try { runBlocking { block() } } finally { Dispatchers.resetMain(); main.close() }
    }

    @Test fun finishReasonEndsAnOpenStreamWithoutWaitingForDone() = withMain {
        val hold = CountDownLatch(1)
        Server { s ->
            event(s, """{"choices":[{"delta":{"content":"Hello."},"finish_reason":null}]}""")
            event(s, """{"choices":[{"delta":{},"finish_reason":"stop"}]}""")
            hold.await(6, TimeUnit.SECONDS)
        }.use { server ->
            val engine = ChatEngine(gatewayProvider = { listOf(gateway("fast", server.url)) }, keyOf = { "" })
            val start = System.nanoTime()
            val result = withTimeout(4_000) { engine.complete(messages, 0.0, "auto", false) { _, _ -> } }
            assertEquals("Hello.", result?.text)
            assertFalse(result!!.partial)
            assertTrue("completed stream stayed open too long", (System.nanoTime() - start) / 1_000_000 < 2_500)
            hold.countDown()
        }
    }

    @Test fun losingBlockedRequestIsCancelledBeforeReturningWinner() = withMain {
        val ready = CountDownLatch(1)
        val hold = CountDownLatch(1)
        Server { s -> ready.await(4, TimeUnit.SECONDS); event(s, """{"choices":[{"delta":{"content":"Done"},"finish_reason":"stop"}]}"""); hold.await(6, TimeUnit.SECONDS) }.use { fast ->
            Server { _ -> ready.countDown(); hold.await(6, TimeUnit.SECONDS) }.use { slow ->
                val engine = ChatEngine(gatewayProvider = { listOf(gateway("fast", fast.url), gateway("slow", slow.url)) }, keyOf = { "" })
                val start = System.nanoTime()
                val result = withTimeout(4_000) { engine.complete(messages, 0.0, "auto", false, hedgeMs = 25) { _, _ -> } }
                assertEquals("Done", result?.text)
                assertTrue("slow losing request delayed completion", (System.nanoTime() - start) / 1_000_000 < 2_500)
                hold.countDown()
            }
        }
    }

    @Test fun interruptedStreamIsNotReportedAsComplete() = withMain {
        Server { s ->
            event(s, """{"choices":[{"delta":{"content":"An unfinished"},"finish_reason":null}]}""")
            s.getOutputStream().apply { write("0\r\n\r\n".toByteArray()); flush() }
        }.use { server ->
            val engine = ChatEngine(gatewayProvider = { listOf(gateway("one", server.url)) }, keyOf = { "" })
            val result = withTimeout(4_000) { engine.complete(messages, 0.0, "auto", false) { _, _ -> } }
            assertEquals("An unfinished", result?.text)
            assertTrue("EOF without a completion marker is partial", result!!.partial)
        }
    }

    @Test fun splitToolArgumentsAreKeptAndFinalDeltaIsProcessed() = withMain {
        val hold = CountDownLatch(1)
        Server { s ->
            event(s, """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call1","function":{"name":"lookup","arguments":"{\"q\":"}}]},"finish_reason":null}]}""")
            event(s, """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"hello\"}"}}]},"finish_reason":"tool_calls"}]}""")
            hold.await(6, TimeUnit.SECONDS)
        }.use { server ->
            val engine = ChatEngine(gatewayProvider = { listOf(gateway("tools", server.url)) }, keyOf = { "" })
            val tools = listOf(mapOf<String, Any?>("type" to "function", "function" to mapOf("name" to "lookup")))
            val result = withTimeout(4_000) { engine.complete(messages, 0.0, "auto", false, tools = tools) { _, _ -> } }
            assertEquals("lookup", result?.toolCalls?.single()?.name)
            assertEquals("{\"q\":\"hello\"}", result?.toolCalls?.single()?.arguments)
            assertFalse(result!!.partial)
            hold.countDown()
        }
    }

    @Test fun lengthFinishIsPartialAndCannotExecuteTruncatedToolCalls() = withMain {
        val hold = CountDownLatch(1)
        Server { s ->
            event(s, """{"choices":[{"delta":{"content":"Partial ","tool_calls":[{"index":0,"id":"call1","function":{"name":"lookup","arguments":"{"}}]},"finish_reason":"length"}]}""")
            hold.await(6, TimeUnit.SECONDS)
        }.use { server ->
            val engine = ChatEngine(gatewayProvider = { listOf(gateway("cut", server.url)) }, keyOf = { "" })
            val tools = listOf(mapOf<String, Any?>("type" to "function", "function" to mapOf("name" to "lookup")))
            val result = withTimeout(4_000) { engine.complete(messages, 0.0, "auto", false, tools = tools) { _, _ -> } }
            assertEquals("Partial ", result?.text)
            assertTrue(result!!.partial)
            assertTrue(result.toolCalls.isEmpty())
            hold.countDown()
        }
    }

    @Test fun keepalivesDoNotPreventStallRecovery() = withMain {
        Server { s ->
            event(s, """{"choices":[{"delta":{"content":"Partial"},"finish_reason":null}]}""")
            repeat(15) { Thread.sleep(600); event(s, """{"choices":[]}""") }
        }.use { server ->
            val engine = ChatEngine(gatewayProvider = { listOf(gateway("stall", server.url)) }, keyOf = { "" })
            val result = withTimeout(10_000) { engine.complete(messages, 0.0, "auto", false) { _, _ -> } }
            assertEquals("Partial", result?.text)
            assertTrue(result!!.partial)
        }
    }

    @Test fun stoppingBlockedRequestReturnsPromptly() = withMain {
        val ready = CountDownLatch(1)
        val hold = CountDownLatch(1)
        Server { _ -> ready.countDown(); hold.await(6, TimeUnit.SECONDS) }.use { server ->
            val engine = ChatEngine(gatewayProvider = { listOf(gateway("one", server.url)) }, keyOf = { "" })
            kotlinx.coroutines.coroutineScope {
                val job = async { engine.complete(messages, 0.0, "auto", false) { _, _ -> } }
                assertTrue(kotlinx.coroutines.withContext(Dispatchers.IO) { ready.await(3, TimeUnit.SECONDS) })
                withTimeout(2_500) { job.cancelAndJoin() }
            }
            hold.countDown()
        }
    }
}
