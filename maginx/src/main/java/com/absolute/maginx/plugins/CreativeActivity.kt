package com.absolute.maginx.plugins

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Actual Creative Studio calls, including calls initiated by chat. Not FFmpeg progress. */
data class CreativeEvent(
    val id: Long, val tool: String, val input: String?, val output: String?,
    val running: Boolean, val ok: Boolean? = null, val result: String = ""
)

object CreativeActivity {
    private var nextId = 0L
    private val mutable = MutableStateFlow<List<CreativeEvent>>(emptyList())
    val events: StateFlow<List<CreativeEvent>> = mutable

    @Synchronized fun start(tool: String, args: Map<String, Any?>): Long {
        val id = ++nextId
        val event = CreativeEvent(id, tool, args["input"] as? String, args["output"] as? String, true)
        // Keep running jobs even if there are many completed events.
        mutable.value = (mutable.value + event).let { events ->
            events.filter { it.running } + events.filterNot { it.running }.takeLast(30)
        }.sortedBy { it.id }
        return id
    }

    @Synchronized fun finish(id: Long, result: ToolResult) {
        mutable.value = mutable.value.map {
            if (it.id == id) it.copy(running = false, ok = !result.isError, result = result.text.take(1200)) else it
        }
    }
}
