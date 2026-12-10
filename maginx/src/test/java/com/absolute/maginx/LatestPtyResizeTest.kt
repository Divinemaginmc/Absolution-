package com.absolute.maginx

import com.absolute.maginx.termux.LatestPtyResize
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LatestPtyResizeTest {
    @Test fun queuedUntilReadyAndOnlyLatestPendingSizeIsApplied() = runBlocking {
        val calls = Collections.synchronizedList(mutableListOf<Pair<Int, Int>>())
        val started = CountDownLatch(1); val release = CountDownLatch(1); val done = CompletableDeferred<Unit>()
        val q = LatestPtyResize(this) { c, r ->
            calls.add(c to r)
            if (c == 80) { started.countDown(); release.await(3, TimeUnit.SECONDS) }
            if (c == 100) done.complete(Unit)
        }
        assertTrue(q.enqueue(80, 24)); assertTrue(calls.isEmpty()); q.start()
        assertTrue(started.await(3, TimeUnit.SECONDS))
        q.enqueue(90, 25); q.enqueue(95, 26); q.enqueue(100, 27)
        release.countDown(); withTimeout(3_000) { done.await() }
        assertEquals(listOf(80 to 24, 100 to 27), calls.toList())
        q.close(); assertFalse(q.enqueue(120, 30))
    }

    @Test fun closeBeforeStartDropsPendingResize() = runBlocking {
        val calls = mutableListOf<Pair<Int, Int>>()
        val q = LatestPtyResize(this) { c, r -> calls.add(c to r) }
        q.enqueue(80, 24); q.close(); q.start()
        assertTrue(calls.isEmpty()); assertFalse(q.enqueue(90, 30))
    }

    @Test fun resizeFailureIsReportedAndNewSizeCanStillRun() = runBlocking {
        val failed = CompletableDeferred<Unit>(); val done = CompletableDeferred<Unit>()
        val q = LatestPtyResize(this, onFailure = { failed.complete(Unit) }) { c, _ ->
            if (c == 80) throw java.io.IOException("bridge failed") else done.complete(Unit)
        }
        q.enqueue(80, 24); q.start(); withTimeout(3_000) { failed.await() }
        q.enqueue(100, 27); withTimeout(3_000) { done.await() }; q.close()
    }
}
