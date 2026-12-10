package com.absolute.maginx

import com.absolute.maginx.linux.Linux
import com.absolute.maginx.linux.LinuxLink
import com.absolute.maginx.termux.PtyStartPolicy
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class TerminalStabilityTest {
    @Test fun retryOnlyWhenBridgeDefinitelyRejectedEndpoint() {
        assertTrue(PtyStartPolicy.missingEndpoint(Linux.BridgeError("Unknown endpoint POST /pty/start", 404)))
        assertFalse(PtyStartPolicy.missingEndpoint(Linux.BridgeError("The Linux took too long to answer.")))
        assertFalse(PtyStartPolicy.missingEndpoint(Linux.BridgeError("Lost connection to pty", 0)))
        assertFalse(PtyStartPolicy.missingEndpoint(Linux.BridgeError("No terminal t1", 404)))
        assertFalse(PtyStartPolicy.missingEndpoint(Linux.BridgeError("Unknown endpoint", 500)))
    }

    @Test fun changingLinkNeverReusesOldBridgeFreshness() {
        val checks = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/healthy") { x ->
            val body = "{\"ok\":true}".toByteArray()
            x.sendResponseHeaders(200, body.size.toLong()); x.responseBody.use { it.write(body) }
        }
        server.createContext("/bad/health") { x ->
            checks.incrementAndGet(); x.sendResponseHeaders(503, -1); x.close()
        }
        server.start()
        val oldWake = Linux.wake
        val oldTier = Linux.tier
        val oldFresh = Linux.freshMs
        try {
            Linux.wake = null; Linux.tier = Linux.TERMUX; Linux.freshMs = 120_000
            val base = "http://127.0.0.1:${server.address.port}"
            val a = LinuxLink(Linux.TERMUX, base, "a")
            val b = LinuxLink(Linux.TERMUX, "$base/bad", "b")
            Linux.connect(a)
            Linux.call("/healthy", null, l = a)
            assertEquals(a, Linux.ensure())
            Linux.connect(b)
            try { Linux.ensure(); fail("A different bridge must be checked") } catch (_: Linux.BridgeError) { }
            assertEquals(1, checks.get())
        } finally {
            Linux.connect(null); Linux.wake = oldWake; Linux.tier = oldTier; Linux.freshMs = oldFresh; server.stop(0)
        }
    }

    @Test fun lateResponseFromOldBridgeCannotMarkNewBridgeFresh() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val checks = AtomicInteger()
        val executor = Executors.newCachedThreadPool()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = executor
        server.createContext("/slow") { x ->
            entered.countDown(); release.await(5, TimeUnit.SECONDS)
            val body = "{\"ok\":true}".toByteArray()
            x.sendResponseHeaders(200, body.size.toLong()); x.responseBody.use { it.write(body) }
        }
        server.createContext("/bad/health") { x -> checks.incrementAndGet(); x.sendResponseHeaders(503, -1); x.close() }
        server.start()
        val oldWake = Linux.wake; val oldTier = Linux.tier; val oldFresh = Linux.freshMs
        try {
            Linux.wake = null; Linux.tier = Linux.TERMUX; Linux.freshMs = 120_000
            val base = "http://127.0.0.1:${server.address.port}"
            val a = LinuxLink(Linux.TERMUX, base, "a"); val b = LinuxLink(Linux.TERMUX, "$base/bad", "b")
            Linux.connect(a)
            val pending = executor.submit { Linux.call("/slow", null, l = a) }
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            Linux.connect(b); release.countDown(); pending.get(5, TimeUnit.SECONDS)
            try { Linux.ensure(); fail("Late response must not make the new bridge fresh") } catch (_: Linux.BridgeError) { }
            assertEquals(1, checks.get())
        } finally {
            release.countDown(); Linux.connect(null); Linux.wake = oldWake; Linux.tier = oldTier; Linux.freshMs = oldFresh
            server.stop(0); executor.shutdownNow()
        }
    }
}
