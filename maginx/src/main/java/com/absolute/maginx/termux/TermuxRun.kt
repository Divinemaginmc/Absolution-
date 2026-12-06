package com.absolute.maginx.termux

import com.absolute.maginx.linux.Linux
import com.absolute.maginx.plugins.bool
import com.absolute.maginx.plugins.int
import com.absolute.maginx.plugins.str

/**
 * One streaming job in the user's Linux (the bridge keeps background processes and serves their output through
 * /proc/start + /proc/logs). Blocking, pure JVM — the console drives it from a coroutine and calls [poll] every
 * ~0.7 s so the user sees what's happening while the command runs (installs, builds, monitors, anything).
 */
class TermuxJob(val cmd: String) {
    var id: String = ""
        private set
    var running: Boolean = false
        private set
    var exit: Int? = null
        private set
    private var lastLines: List<String> = emptyList()
    private var failedPolls = 0

    /** Starts the command in the background. Throws [Linux.BridgeError] when the Linux is down (the wake-up runs first). */
    fun start() {
        val o = Linux.call("/proc/start", linkedMapOf("cmd" to cmd, "name" to "console"))
        id = o.str("id").orEmpty()
        running = id.isNotBlank()
    }

    /**
     * Polls once and hands the NEW output lines to [onLines]. False when the process has finished ([exit] is set),
     * true while it's still running. Survives a dropped poll (3 in a row means the Linux is really gone).
     */
    fun poll(onLines: (List<String>) -> Unit): Boolean {
        val o = try {
            Linux.call("/proc/logs", mapOf("id" to id, "lines" to 80), timeoutMs = 15_000)
        } catch (e: Linux.BridgeError) {
            if (++failedPolls >= 3) { running = false; exit = -1; onLines(listOf("✖ lost the connection to the Linux (${e.message})")); return false }
            return true
        }
        failedPolls = 0
        running = o.bool("running") == true
        if (!running) exit = o.int("exit") ?: exit ?: 0
        val t = o.str("logs")
        if (!t.isNullOrBlank()) {
            val lines = t.split('\n')
            // How much of the previous window (ring of 300 lines) still sits at the start of this one; the rest is new.
            var overlap = 0
            val max = minOf(lastLines.size, lines.size)
            for (n in max downTo 0) {
                if (lastLines.takeLast(n) == lines.take(n)) { overlap = n; break }
            }
            if (lines.size > overlap) onLines(lines.drop(overlap))
            lastLines = lines
        }
        return running
    }

    fun stop() {
        runCatching { Linux.call("/proc/stop", mapOf("id" to id), timeoutMs = 15_000) }
        running = false
    }
}
