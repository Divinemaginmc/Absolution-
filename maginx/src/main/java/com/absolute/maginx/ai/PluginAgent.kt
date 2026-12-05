package com.absolute.maginx.ai

import com.absolute.maginx.data.ToolUse
import com.absolute.maginx.plugins.ExposedTool
import com.absolute.maginx.plugins.PJson
import com.absolute.maginx.plugins.PluginHost
import com.absolute.maginx.plugins.ToolImage
import com.absolute.maginx.plugins.ToolResult
import com.absolute.maginx.plugins.ToolText
import com.absolute.maginx.plugins.asObj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The tool-calling loop: ask the model (with the installed plugins' tools), run whatever tools it calls, give it the
 * results, repeat until it answers in words. The last round goes out without tools so it always ends with an answer.
 */
class PluginAgent(private val engine: ChatEngine, private val host: PluginHost) {

    /** [images] = local files of pictures the tools returned, shown under the reply. */
    data class Outcome(val result: ChatEngine.Result?, val tools: List<ToolUse>, val thoughts: String, val images: List<String> = emptyList())

    suspend fun run(
        base: List<ChatEngine.Msg>,
        temperature: Double,
        pinned: String,
        deep: Boolean,
        exposed: List<ExposedTool>,
        onText: (text: String, thinking: String) -> Unit,
        onStatus: (String) -> Unit,
        onTools: (List<ToolUse>) -> Unit,
        /** Saves one tool image to a local file (null = it couldn't be fetched/decoded). */
        saveImage: (ToolImage) -> String? = { null },
        onImages: (List<String>) -> Unit = {},
        /** Tools run by the app itself (plugin kind "local": installer, skills). Name -> handler. */
        local: Map<String, suspend (Map<String, Any?>) -> ToolResult> = emptyMap(),
        /** Called after a local tool ran: returns the tool list again, so plugins installed mid-task can be used at once. */
        refresh: (suspend () -> List<ExposedTool>)? = null,
        /** Agent mode: many more rounds and calls, so it can work until the job is done. */
        maxRounds: Int = MAX_ROUNDS,
        maxCalls: Int = MAX_CALLS
    ): Outcome {
        var exposed = exposed
        var specs = host.openAiTools(exposed)
        var fallback = ToolText.fallback(exposed)
        val convo = base.toMutableList()
        val uses = ArrayList<ToolUse>()
        val thoughts = StringBuilder()
        var prefer: Pair<String, String>? = null
        var calls = 0
        val pics = ArrayList<String>()
        for (round in 0 until maxRounds) {
            val withTools = specs.isNotEmpty() && round < maxRounds - 1 && calls < maxCalls
            val r = engine.complete(
                convo, temperature, pinned, deep,
                tools = if (withTools) specs else emptyList(),
                toolPrompt = if (withTools) fallback else "",
                prefer = prefer
            ) { text, thinking ->
                val th = listOf(thoughts.toString().trim(), thinking).filter { it.isNotBlank() }.joinToString("\n\n")
                onText(text, th)
            } ?: return Outcome(null, uses, thoughts.toString().trim(), pics.toList())
            if (r.toolCalls.isEmpty() || !withTools) {
                val th = listOf(thoughts.toString().trim(), r.reasoning).filter { it.isNotBlank() }.joinToString("\n\n")
                return Outcome(r.copy(reasoning = th), uses, thoughts.toString().trim(), pics.toList())
            }
            prefer = r.gatewayId to r.model
            convo += ChatEngine.Msg("assistant", r.text, toolCalls = r.toolCalls, gatewayId = r.gatewayId)
            var changed = false
            for (call in r.toolCalls) {
                calls++
                val t = exposed.firstOrNull { it.fn == call.name } ?: exposed.firstOrNull { it.tool.name == call.name }
                val label = t?.plugin?.name ?: call.name
                onStatus(statusFor(t, call.arguments))
                val running = ToolUse(label, t?.plugin?.icon ?: "🧩", t?.tool?.name ?: call.name, argSummary(call.arguments), "", true, -1L)
                onTools(uses + running)
                val started = System.currentTimeMillis()
                val mine = local[call.name] ?: t?.takeIf { it.plugin.kind == "local" }?.let { local[it.fn] }
                val res = if (mine != null) {
                    changed = true
                    val args = PluginHost.parseArgs(call.arguments)
                    if (args == null) ToolResult("The arguments were not valid JSON: ${call.arguments.take(200)}", true)
                    else withTimeoutOrNull(TOOL_TIMEOUT_MS) { runCatching { mine(args) }.getOrElse { e -> ToolResult("${t?.tool?.name ?: call.name} failed: ${e.message ?: e.javaClass.simpleName}", true) } }
                        ?: ToolResult("$label didn't finish within ${TOOL_TIMEOUT_MS / 1000} seconds.", true)
                } else withContext(Dispatchers.IO) {
                    withTimeoutOrNull(TOOL_TIMEOUT_MS) { host.call(call.name, call.arguments, exposed).second }
                } ?: ToolResult("$label didn't answer within ${TOOL_TIMEOUT_MS / 1000} seconds.", true)
                if (t?.tool?.name == "sequentialthinking") {
                    val a = PluginHost.parseArgs(call.arguments).orEmpty()
                    val n = a["thoughtNumber"]?.toString()?.substringBefore('.') ?: "?"
                    val total = a["totalThoughts"]?.toString()?.substringBefore('.') ?: "?"
                    thoughts.append("💭 ").append(n).append('/').append(total).append("  ").append(a["thought"]?.toString().orEmpty()).append("\n\n")
                    onText("", thoughts.toString().trim())
                }
                var forModel = res.text
                if (res.images.isNotEmpty()) {
                    onStatus("Loading the image…")
                    val saved = withContext(Dispatchers.IO) { res.images.mapNotNull { img -> runCatching { saveImage(img) }.getOrNull() } }
                    pics += saved
                    if (saved.isNotEmpty()) onImages(pics.toList())
                    forModel += imageNote(res.images.size, saved.size)
                }
                uses += running.copy(result = res.text.take(600), ok = !res.isError, ms = System.currentTimeMillis() - started)
                onTools(uses.toList())
                convo += ChatEngine.Msg("tool", forModel, toolCallId = call.id, toolName = call.name)
            }
            if (changed && refresh != null) {
                // The installer may have added plugins: their tools join the very next round ("upgrades").
                runCatching { refresh() }.getOrNull()?.let { fresh ->
                    if (fresh.map { it.fn } != exposed.map { it.fn }) {
                        exposed = fresh
                        specs = host.openAiTools(fresh)
                        fallback = ToolText.fallback(fresh)
                    }
                }
            }
            onStatus(if (maxRounds > MAX_ROUNDS) "Agent · step ${round + 2}…" else "Thinking…")
        }
        return Outcome(null, uses, thoughts.toString().trim(), pics.toList())
    }

    companion object {
        /** What the model is told about the pictures a tool returned, so it never invents (or denies) them. */
        fun imageNote(returned: Int, shown: Int): String = when {
            returned == 0 -> ""
            shown == 0 -> "\n\n[Note from MAGIN X: the tool sent an image but it could not be loaded, so the user can NOT see it. " +
                "Say so honestly and offer to try again. Don't say it's above, in a widget or downloadable.]"
            else -> "\n\n[Note from MAGIN X: ${if (shown == 1) "the image is" else "$shown images are"} now shown to the user directly under your reply" +
                (if (shown < returned) " (${returned - shown} more couldn't be loaded)" else "") +
                ". MAGIN X has no widgets: don't mention a widget, \"above\", or a download button. Just say briefly what you made; " +
                "the user can tap the picture to open, save or share it.]"
        }

        const val MAX_ROUNDS = 8
        const val MAX_CALLS = 16
        /** Agent mode: keeps going until the job is done (or these run out; the last round always answers in words). */
        const val AGENT_ROUNDS = 30
        const val AGENT_CALLS = 80
        const val TOOL_TIMEOUT_MS = 100_000L

        fun statusFor(t: ExposedTool?, args: String): String {
            val a = PluginHost.parseArgs(args).orEmpty()
            val p = t?.plugin?.name ?: "plugin"
            return when (t?.tool?.name) {
                "install" -> "Installing ${a["source"]?.toString()?.take(40) ?: "a plugin"}…"
                "find_plugins" -> "Searching plugins…"
                "load_skill" -> "Opening skill ${a["name"]?.toString()?.take(30).orEmpty()}…"
                "list_installed" -> "Checking what's installed…"
                "uninstall" -> "Removing ${a["id"]?.toString()?.take(30).orEmpty()}…"
                "fetch" -> "Reading ${a["url"]?.toString()?.substringAfter("://")?.substringBefore('/') ?: "the page"}…"
                "sequentialthinking" -> "Thinking step by step…"
                "search_nodes", "read_graph", "open_nodes" -> "Checking memory…"
                "create_entities", "add_observations", "create_relations" -> "Saving to memory…"
                "write_file", "edit_file" -> "Writing ${a["path"] ?: "the file"}…"
                "read_text_file", "read_multiple_files", "list_directory", "search_files", "directory_tree" -> "Looking through your files…"
                null -> "Using $p…"
                else -> "Using $p · ${t.tool.name.replace('_', ' ')}…"
            }
        }

        /** "url: github.com/x" style one-liner for the "Used plugins" list. */
        fun argSummary(args: String): String {
            val a = PluginHost.parseArgs(args) ?: return args.take(80)
            if (a.isEmpty()) return ""
            val main = listOf("url", "query", "path", "name", "names", "thought", "owner", "title", "entities").firstOrNull { a.containsKey(it) }
            val v = a[main ?: a.keys.first()]
            val text = when (v) {
                is String -> v
                is List<*> -> v.joinToString { x -> x.asObj()?.get("name")?.toString() ?: x.toString() }
                null -> ""
                else -> PJson.str(v)
            }
            return (if (main == "owner") "${a["owner"]}/${a["repo"] ?: ""}" else text).replace(Regex("\\s+"), " ").take(90)
        }
    }
}
