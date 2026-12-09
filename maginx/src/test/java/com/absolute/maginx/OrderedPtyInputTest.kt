package com.absolute.maginx

import com.absolute.maginx.termux.OrderedPtyInput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class OrderedPtyInputTest {
    @Test fun queuesBeforeStartAndPreservesOrderDuringSlowWrites() = runBlocking {
        val written = Collections.synchronizedList(mutableListOf<String>())
        val firstStarted = CountDownLatch(1)
        val release = CountDownLatch(1)
        val done = CompletableDeferred<Unit>()
        val input = OrderedPtyInput(this) { data ->
            if (data == "a") { firstStarted.countDown(); release.await(2, TimeUnit.SECONDS) }
            written.add(data)
            if (data == "\r") done.complete(Unit)
        }
        assertTrue(input.enqueue("a"))
        assertTrue(input.enqueue("b"))
        assertTrue(written.isEmpty())
        input.start()
        assertTrue(firstStarted.await(2, TimeUnit.SECONDS))
        assertTrue(input.enqueue("c"))
        assertTrue(input.enqueue("\r"))
        release.countDown()
        withTimeout(3_000) { done.await() }
        assertEquals(listOf("a", "b", "c", "\r"), written.toList())
        input.close()
        assertFalse(input.enqueue("lost"))
    }

    @Test fun closedBeforeStartupDoesNotReplayKeys() = runBlocking {
        val written = Collections.synchronizedList(mutableListOf<String>())
        val input = OrderedPtyInput(this) { written.add(it) }
        input.enqueue("must not run")
        input.close()
        // A late startup callback must not drain stale input from a closed session.
        input.start()
        assertFalse(input.enqueue("also lost"))
        assertTrue(written.isEmpty())
    }
    @Test fun failedWriteStopsQueueWithoutRetry() = runBlocking {
        val calls = Collections.synchronizedList(mutableListOf<String>())
        val failed = CompletableDeferred<Unit>()
        val input = OrderedPtyInput(this, onFailure = { failed.complete(Unit) }) { data ->
            calls.add(data)
            throw java.io.IOException("response lost")
        }
        input.enqueue("first")
        input.enqueue("second")
        input.start()
        withTimeout(3_000) { failed.await() }
        assertEquals(listOf("first"), calls.toList())
        assertFalse(input.enqueue("third"))
        input.close()
    }
}
