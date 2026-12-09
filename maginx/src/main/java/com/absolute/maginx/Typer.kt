package com.absolute.maginx

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Reveals received text in word-sized bursts. It cannot invent tokens while a provider is stalled. */
class Typer(private val scope: CoroutineScope, private val show: (String, String) -> Unit) {
    @Volatile private var target = ""
    @Volatile private var thinking = ""
    private var shown = ""
    private var shownThinking = ""
    private var job: Job? = null

    fun push(text: String, think: String) {
        target = text
        thinking = think
        if (job?.isActive == true) return
        // The worker stays alive until drain/stop. This prevents a push arriving between its last
        // check and completion from getting stranded forever while job.isActive is still true.
        job = scope.launch {
            var lastTarget = ""
            var unchangedMs = 0L
            while (isActive) {
                val t = target
                unchangedMs = if (t == lastTarget) unchangedMs + FRAME_MS else 0L
                lastTarget = t
                if (!t.startsWith(shown)) shown = t.commonPrefixWith(shown)
                val end = StreamReveal.next(t, shown.length, unchangedMs >= PARTIAL_WAIT_MS)
                if (end > shown.length) shown = t.substring(0, end)
                val th = thinking
                if (shown != lastShown || th != shownThinking) {
                    lastShown = shown
                    shownThinking = th
                    show(shown, th)
                }
                delay(FRAME_MS)
            }
        }
    }

    private var lastShown = ""

    /** Finish only text actually received, without holding the completed reply behind an animation. */
    suspend fun drain(maxMs: Long = 450L) {
        withTimeoutOrNull(maxMs) {
            while (shown != target) delay(FRAME_MS)
        }
        job?.cancel()
        shown = target
        lastShown = shown
        shownThinking = thinking
        show(shown, thinking)
    }

    fun stop() { job?.cancel() }

    private companion object {
        const val FRAME_MS = 35L
        const val PARTIAL_WAIT_MS = 175L
    }
}

/** Pure boundary logic; never separates surrogate pairs and doesn't normally stop in the middle of a word. */
internal object StreamReveal {
    fun next(text: String, start: Int, allowPartial: Boolean): Int {
        if (start >= text.length) return text.length
        val target = (start + maxOf(12, (text.length - start) / 3)).coerceAtMost(text.length)
        var end = target
        while (end < text.length && !text[end - 1].isWhitespace()) end++
        // A trailing fragment may still be growing. Give it a short chance to complete.
        if (end == text.length && text.isNotEmpty() && !text.last().isWhitespace() && !allowPartial) {
            var boundary = text.length
            while (boundary > start && !text[boundary - 1].isWhitespace()) boundary--
            end = boundary
        }
        if (end < text.length && end > 0 && Character.isHighSurrogate(text[end - 1]) && Character.isLowSurrogate(text[end])) end++
        return end.coerceIn(start, text.length)
    }
}
