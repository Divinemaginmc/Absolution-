package com.absolute.maginx.termux

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Serializes keyboard input for a single PTY. Input can be queued while the shell starts. */
internal class OrderedPtyInput(private val scope: CoroutineScope, private val send: (String) -> Unit) {
    private val queue = Channel<String>(Channel.UNLIMITED)
    private var worker: Job? = null
    @Volatile private var closed = false

    fun enqueue(data: String): Boolean = queue.trySend(data).isSuccess

    /** Start only after the PTY is ready: early keystrokes wait instead of racing startup. */
    @Synchronized fun start() {
        if (closed || worker != null) return
        worker = scope.launch(Dispatchers.IO) {
            for (data in queue) send(data)
        }
    }

    /** A closed/disconnected session must never replay unsent keys into a future shell. */
    @Synchronized fun close() {
        closed = true
        queue.cancel()
        worker?.cancel()
    }
}
