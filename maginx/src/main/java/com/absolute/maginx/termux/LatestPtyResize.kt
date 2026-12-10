package com.absolute.maginx.termux

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Serializes resizes and retains only the latest pending dimensions during keyboard/rotation changes. */
internal class LatestPtyResize(
    private val scope: CoroutineScope,
    private val onApplied: () -> Unit = {},
    private val onFailure: (Exception) -> Unit = {},
    private val apply: (Int, Int) -> Unit
) {
    private val queue = Channel<Pair<Int, Int>>(Channel.CONFLATED)
    private var worker: Job? = null
    @Volatile private var closed = false

    fun enqueue(cols: Int, rows: Int): Boolean = queue.trySend(cols to rows).isSuccess

    @Synchronized fun start() {
        if (closed || worker != null) return
        worker = scope.launch(Dispatchers.IO) {
            for ((cols, rows) in queue) {
                try {
                    apply(cols, rows)
                    onApplied()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Resizing is idempotent. Do not repeat this request; report the failure and
                    // accept a newer size if the user changes the window again.
                    onFailure(e)
                }
            }
        }
    }

    @Synchronized fun close() {
        closed = true
        queue.cancel()
        worker?.cancel()
    }
}
