package com.absolute.maginx.plugins

import com.absolute.maginx.linux.Linux
import com.absolute.maginx.linux.LinuxRules

/** Local Termux tools with explicit structured arguments; no model-provided shell commands. */
class CreativeStudioServer(private val script: () -> String?) : NativeRuntime {
    private val num = mapOf("type" to "number", "description" to "Seconds; non-negative")
    private val input = s("Exact file name from creative__list_files (not a path).")
    private val output = s("New output file name; existing files cannot be overwritten.")
    private val width = n("Maximum width in pixels (16–4096).")
    private val height = n("Maximum height in pixels (16–4096).")

    override val tools = listOf(
        ToolDef("status", "Check local Creative Studio dependencies and the Downloads folder. Never claim a feature works until its tool succeeds.", obj(), readOnly = true),
        ToolDef("list_files", "List files the user placed in Downloads/MAGIN-X-Creative. Never guess filenames.", obj(), readOnly = true),
        ToolDef("inspect_video", "Inspect duration, codecs, audio and dimensions of a local video; requires ffprobe.", obj("input" to input, required = listOf("input")), readOnly = true),
        ToolDef("trim_video", "Create an MP4 clip from an existing video using local FFmpeg. Times are seconds. Input stays unchanged. Up to 55 seconds of processing; does not generate video.",
            obj("input" to input, "output" to output, "start" to num, "duration" to num, required = listOf("input", "output", "start", "duration"))),
        ToolDef("resize_video", "Trim and fit an existing video inside even width/height, preserving aspect ratio, to a new MP4. Requires local FFmpeg.",
            obj("input" to input, "output" to output, "start" to num, "duration" to num, "width" to width, "height" to height,
                required = listOf("input", "output", "start", "duration", "width", "height"))),
        ToolDef("resize_image", "Resize a local JPG, PNG or WebP into a new image using ImageMagick. Keeps the original and strips output metadata.",
            obj("input" to input, "output" to output, "width" to width, "height" to height, required = listOf("input", "output", "width", "height"))),
        ToolDef("read_document", "Read local TXT, Markdown, DOCX text or selectable PDF text. PDF needs pdftotext. Not OCR; DOCX layout is not retained.",
            obj("input" to input, required = listOf("input")), readOnly = true),
        ToolDef("write_document", "Create a new TXT, Markdown or basic DOCX from text. Never overwrites or edits an existing file; cannot create PDFs.",
            obj("output" to output, "text" to s("The full document text."), required = listOf("output", "text")))
    )

    override fun call(tool: String, args: Map<String, Any?>): ToolResult {
        val id = CreativeActivity.start(tool, args)
        val result = try { callInternal(tool, args) } catch (e: Exception) {
            ToolResult("Creative Studio couldn't run: " + (e.message ?: e.javaClass.simpleName), true)
        }
        CreativeActivity.finish(id, result)
        return result
    }

    private fun callInternal(tool: String, args: Map<String, Any?>): ToolResult {
        if (tools.none { it.name == tool }) return ToolResult("Unknown Creative Studio tool.", true)
        val cfg = LinuxRules.config
        if (!cfg.on || !cfg.termux) return ToolResult("Phone Linux is disabled by the owner's settings; Creative Studio did not run.", true)
        return try {
            val l = Linux.ensure()
            if (l.tier != Linux.TERMUX) return ToolResult("Creative Studio is phone-only. Connect Settings → Linux → This phone (Termux).", true)
            val program = script() ?: return ToolResult("Creative Studio's bundled script is missing. Update MAGIN X.", true)
            val payload = PJson.str(mapOf("tool" to tool, "arguments" to args))
            if (payload.toByteArray(Charsets.UTF_8).size > 1_000_000) return ToolResult("The creative request is too large.", true)
            val command = "python3 ~/.maginx/creative-tools.py"
            val policy = LinuxRules.decide(command, cfg)
            if (policy.verdict != LinuxRules.Verdict.AUTO) return ToolResult("Creative Studio is restricted by the owner's Linux rules: ${policy.reason}", true)
            val executables = when (tool) {
                "inspect_video" -> listOf("ffprobe")
                "trim_video", "resize_video" -> listOf("ffmpeg", "ffprobe")
                "resize_image" -> listOf("magick", "convert")
                "read_document" -> if (args.str("input").orEmpty().endsWith(".pdf", true)) listOf("pdftotext") else emptyList()
                else -> emptyList()
            }
            if (executables.any { LinuxRules.decide(it, cfg).blocked }) return ToolResult("Creative Studio is blocked by the owner's Linux rules for a required executable.", true)
            val folderPolicy = LinuxRules.forTool("list_files", mapOf("path" to "~/storage/downloads/MAGIN-X-Creative"), cfg)
            val helperPolicy = LinuxRules.forTool("write_file", mapOf("path" to "~/.maginx/creative-tools.py"), cfg)
            if (folderPolicy.blocked || helperPolicy.blocked) return ToolResult("Creative Studio is blocked by the owner's Linux file rules.", true)
            for (key in listOf("input", "output")) {
                val name = args.str(key) ?: continue
                val filePolicy = LinuxRules.forTool(if (key == "input") "read_file" else "write_file", mapOf("path" to "~/storage/downloads/MAGIN-X-Creative/$name"), cfg)
                if (filePolicy.blocked) return ToolResult("Creative Studio file access was blocked by the owner's Linux rules.", true)
            }
            // This app-managed helper contains only fixed, structured operations; user data goes over stdin, not through a shell.
            Linux.call("/write", mapOf("path" to "~/.maginx/creative-tools.py", "content" to program), timeoutMs = 15_000, l = l)
            val result = Linux.call("/run", mapOf("cmd" to command, "stdin" to payload, "timeout" to 85), timeoutMs = 94_000, l = l)
            if (result.bool("timedOut") == true) return ToolResult("Creative Studio timed out; check the output folder before retrying.", true)
            val out = PJson.obj(result.str("stdout"))
                ?: return ToolResult("Creative Studio could not start. Check that Python works in Termux. " + result.str("stderr").orEmpty().takeLast(400), true)
            if (out.bool("ok") != true) return ToolResult(out.str("error") ?: "Creative Studio failed.", true)
            ToolResult(PJson.str(out["result"]))
        } catch (e: Exception) {
            ToolResult("Creative Studio couldn't run: " + (e.message ?: e.javaClass.simpleName), true)
        }
    }
}

/** Prevent small models from reporting an edited/created file without a successful write tool. */
object CreativeStudioIntent {
    private val verbs = "(?:trim|cut|resize|convert|edit|export|render|create|make|write|save)"
    private val nouns = "(?:video|videos|clip|clips|docx|pdf|document|documents)"
    private val action = Regex("(?i)\\b$verbs\\b.{0,80}\\b$nouns\\b|\\b$nouns\\b.{0,80}\\b$verbs\\b")
    private val image = Regex("(?i)\\b(?:resize|crop)\\b.{0,80}\\b(?:photo|image|picture)\\b")
    private val outputTools = setOf("trim_video", "resize_video", "resize_image", "write_document")
    fun wantsFile(text: String): Boolean = action.containsMatchIn(text) || image.containsMatchIn(text)

    fun warning(uses: List<com.absolute.maginx.data.ToolUse>, keys: Set<Pair<String, String>>): String? {
        val mine = uses.filter { (it.plugin to it.tool) in keys }
        val last = mine.lastOrNull()
        if (last != null && !last.ok) return "I couldn't complete the creative task. The tool reported:\n\n" + last.result
        if (mine.none { it.ok && it.tool in outputTools }) return "I haven't created or edited a file. Connect phone Linux, enable Creative Studio, and put a copy of the input in Downloads/MAGIN-X-Creative; then retry."
        return null
    }
}
