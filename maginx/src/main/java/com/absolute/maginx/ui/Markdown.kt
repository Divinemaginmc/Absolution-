package com.absolute.maginx.ui

import androidx.compose.foundation.background
import coil.compose.SubcomposeAsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Block-level Markdown pieces (pure; unit-tested via [MdParser]). */
sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Para(val text: String) : MdBlock()
    data class Bullet(val text: String, val ordered: String?, val indent: Int) : MdBlock()
    data class Code(val lang: String, val code: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Table(val rows: List<List<String>>) : MdBlock()
    /** ```stats block: "Label: Value" lines, shown as big-number cards. */
    data class Stats(val items: List<Pair<String, String>>) : MdBlock()
    /** ```image block: a concept-art prompt drawn inline. [ready] = the fence is closed (never draw half a prompt). */
    data class Image(val prompt: String, val ready: Boolean) : MdBlock()
    /** A real image link written as ![alt](https://...): memes, QR codes, charts, avatars, cover art from the plugins. */
    data class Picture(val alt: String, val url: String) : MdBlock()
    object Rule : MdBlock()
}

object MdParser {
    private val ordered = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
    private val bullet = Regex("^(\\s*)[-*•]\\s+(.*)$")
    /** An image alone on its line. The link may contain spaces (chart configs), so take everything up to the last ')'. */
    private val imgLine = Regex("""^!\[([^\]]*)]\((https?://.+)\)$""")
    private val imgInline = Regex("""!\[([^\]]*)]\((https?://[^\s)]+)\)""")

    private fun picture(alt: String, url: String): MdBlock.Picture = MdBlock.Picture(alt.trim(), url.trim().replace(" ", "%20"))

    fun parse(src: String): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        val lines = src.replace("\r", "").split('\n')
        var i = 0
        val para = StringBuilder()
        fun flush() {
            if (para.isNotBlank()) out += MdBlock.Para(para.toString().trim())
            para.clear()
        }
        while (i < lines.size) {
            val line = lines[i]
            val t = line.trim()
            when {
                t.startsWith("```") -> {
                    flush()
                    val lang = t.removePrefix("```").trim()
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        if (code.isNotEmpty()) code.append('\n')
                        code.append(lines[i])
                        i++
                    }
                    val closed = i < lines.size
                    out += when (lang.lowercase()) {
                        "stats" -> MdBlock.Stats(
                            code.lines().mapNotNull { l ->
                                val k = l.substringBefore(':', "").trim().trim('-', '*', ' ')
                                val v = l.substringAfter(':', "").trim()
                                if (k.isEmpty() || v.isEmpty()) null else k to v
                            }.take(8)
                        )
                        "image" -> MdBlock.Image(code.toString().trim().replace('\n', ' '), closed && code.isNotBlank())
                        else -> MdBlock.Code(lang, code.toString())
                    }
                }
                t.isEmpty() -> flush()
                t.startsWith("#") && t.trimStart('#').startsWith(" ") -> {
                    flush()
                    val level = t.takeWhile { it == '#' }.length.coerceAtMost(4)
                    out += MdBlock.Heading(level, t.drop(level).trim())
                }
                t == "---" || t == "***" || t == "___" -> { flush(); out += MdBlock.Rule }
                imgLine.matches(t) -> {
                    flush()
                    val m = imgLine.find(t)!!
                    out += picture(m.groupValues[1], m.groupValues[2])
                }
                t.startsWith(">") -> { flush(); out += MdBlock.Quote(t.removePrefix(">").trim()) }
                t.startsWith("|") && t.endsWith("|") -> {
                    flush()
                    val rows = mutableListOf<List<String>>()
                    while (i < lines.size && lines[i].trim().startsWith("|")) {
                        val r = lines[i].trim().trim('|').split('|').map { it.trim() }
                        if (!r.all { cell -> cell.isNotEmpty() && cell.all { it == '-' || it == ':' } }) rows += r
                        i++
                    }
                    i--
                    out += MdBlock.Table(rows)
                }
                ordered.matches(line) -> {
                    flush()
                    val m = ordered.find(line)!!
                    out += MdBlock.Bullet(m.groupValues[3], m.groupValues[2], m.groupValues[1].length / 2)
                }
                bullet.matches(line) -> {
                    flush()
                    val m = bullet.find(line)!!
                    val img = imgLine.find(m.groupValues[2].trim())
                    out += if (img != null) picture(img.groupValues[1], img.groupValues[2]) else MdBlock.Bullet(m.groupValues[2], null, m.groupValues[1].length / 2)
                }
                imgInline.containsMatchIn(line) -> {
                    // Images inside a sentence: text before goes into the paragraph, each image gets its own block.
                    var last = 0
                    for (m in imgInline.findAll(line)) {
                        val before = line.substring(last, m.range.first).trim()
                        if (before.isNotEmpty()) { if (para.isNotEmpty()) para.append('\n'); para.append(before) }
                        flush()
                        out += picture(m.groupValues[1], m.groupValues[2])
                        last = m.range.last + 1
                    }
                    val rest = line.substring(last).trim()
                    if (rest.isNotEmpty()) para.append(rest)
                }
                else -> {
                    if (para.isNotEmpty()) para.append('\n')
                    para.append(line.trimEnd())
                }
            }
            i++
        }
        flush()
        return out
    }
}

private val inlineRx = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\[[^\\]]+]\\([^)]+\\)|\\*[^*\\s][^*]*\\*|\\[\\d+])")

fun mdInline(text: String, onLink: Boolean = true): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in inlineRx.findAll(text)) {
        append(text.substring(last, m.range.first))
        val s = m.value
        when {
            s.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.removeSurrounding("**")) }
            s.startsWith("`") -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0xFF2B2B2B), fontSize = 14.sp)) {
                append(" " + s.removeSurrounding("`") + " ")
            }
            s.startsWith("[") && s.contains("](") -> {
                val label = s.substring(1, s.indexOf("]("))
                withStyle(SpanStyle(color = Mx.Blue, textDecoration = if (onLink) TextDecoration.Underline else null)) { append(label) }
            }
            s.startsWith("[") -> withStyle(SpanStyle(color = Mx.Sub, fontSize = 12.sp)) { append(s) }
            else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(s.removeSurrounding("*")) }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

@Composable
fun Markdown(text: String, modifier: Modifier = Modifier, previous: Map<String, String> = emptyMap()) {
    val blocks = androidx.compose.runtime.remember(text) { MdParser.parse(text) }
    val artifacts = remember(text) { com.absolute.maginx.ai.Artifacts.extract(text) }
    SelectionContainer {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { b -> MdBlockView(b, artifacts, previous) }
        }
    }
}

@Composable
private fun MdBlockView(b: MdBlock, artifacts: List<com.absolute.maginx.ai.Artifacts.Artifact> = emptyList(), previous: Map<String, String> = emptyMap()) {
    when (b) {
        is MdBlock.Heading -> Text(
            mdInline(b.text),
            color = Mx.Text,
            fontWeight = FontWeight.Bold,
            fontSize = when (b.level) { 1 -> 22.sp; 2 -> 19.sp; else -> 17.sp },
            modifier = Modifier.padding(top = 4.dp)
        )
        is MdBlock.Para -> Text(androidx.compose.runtime.remember(b.text) { mdInline(b.text) }, color = Mx.Text, fontSize = 16.sp, lineHeight = 25.sp)
        is MdBlock.Bullet -> Row(Modifier.padding(start = (b.indent * 16).dp)) {
            Text(if (b.ordered != null) "${b.ordered}." else "•", color = Mx.Text, fontSize = 16.sp, modifier = Modifier.width(24.dp))
            Text(mdInline(b.text), color = Mx.Text, fontSize = 16.sp, lineHeight = 25.sp)
        }
        is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(Mx.Line))
            Spacer(Modifier.width(10.dp))
            Text(mdInline(b.text), color = Mx.Sub, fontSize = 16.sp, fontStyle = FontStyle.Italic)
        }
        is MdBlock.Code -> CodeBlock(b.lang, b.code, artifacts, previous)
        is MdBlock.Table -> TableBlock(b.rows)
        is MdBlock.Stats -> StatsBlock(b.items)
        is MdBlock.Image -> ConceptImage(b.prompt, b.ready)
        is MdBlock.Picture -> LinkedImage(b.alt, b.url)
        MdBlock.Rule -> Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Mx.Line).padding(top = 1.dp))
    }
}

@Composable
private fun CodeBlock(lang: String, code: String, artifacts: List<com.absolute.maginx.ai.Artifacts.Artifact> = emptyList(), previous: Map<String, String> = emptyMap()) {
    val clip = LocalClipboardManager.current
    val runnable = isRunnableHtml(lang, code)
    val preview = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val sheet = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (preview.value) HtmlPreviewDialog(code) { preview.value = false }
    val trimmed = code.trimEnd('\n')
    val found = artifacts.indexOfFirst { it.code == trimmed }
    val items = if (found >= 0) artifacts else listOf(com.absolute.maginx.ai.Artifacts.Artifact("snippet.${lang.ifBlank { "txt" }}", lang.lowercase(), trimmed))
    val me = items[maxOf(found, 0)]
    if (sheet.value) ArtifactSheet(items, maxOf(found, 0), previous) { sheet.value = false }
    val changed = previous[me.name]?.let { it != me.code } == true
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pro.Glass).border(1.dp, Pro.GlassLine, RoundedCornerShape(12.dp))) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (me.name.startsWith("snippet")) lang.ifBlank { "code" } else me.name, color = Pro.Dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (changed) {
                Text("● changed", color = Pro.Amber, fontSize = 11.sp)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                "⤢ Open", color = Pro.Green, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { sheet.value = true }.padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Spacer(Modifier.width(6.dp))
            if (runnable) {
                Text(
                    "▶ Preview", color = Mx.Blue, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { preview.value = true }.padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            Row(Modifier.clickable { clip.setText(AnnotatedString(code)) }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ContentCopy, null, tint = Mx.Sub, modifier = Modifier.padding(end = 4.dp).size(14.dp))
                Text("Copy", color = Mx.Sub, fontSize = 12.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Pro.GlassLine))
        Text(
            highlight(code.trimEnd('\n')),
            color = Pro.Ink,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)
        )
    }
}

@Composable
private fun TableBlock(rows: List<List<String>>) {
    if (rows.isEmpty()) return
    val cols = rows.maxOf { it.size }
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Mx.Surface).horizontalScroll(rememberScrollState())
    ) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.background(if (r == 0) Mx.Surface2 else Color.Transparent)) {
                for (c in 0 until cols) {
                    Text(
                        mdInline(row.getOrElse(c) { "" }),
                        color = Mx.Text,
                        fontSize = 14.sp,
                        fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.width(140.dp).padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/** Big-number cards in a two-column grid (like a "Final production target" panel). */
@Composable
private fun StatsBlock(items: List<Pair<String, String>>) {
    if (items.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mx.Surface)
            .border(1.dp, Mx.Line, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items.chunked(2).forEachIndexed { r, pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEachIndexed { c, (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            value, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            color = if (r == 0) Color(0xFF22C55E) else Mx.Text
                        )
                        Text(label, color = Mx.Sub, fontSize = 13.sp)
                    }
                    if (c == 0 && pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Inline concept art from an ```image prompt (free Pollinations endpoint; the same prompt always draws the same art). */
@Composable
private fun ConceptImage(prompt: String, ready: Boolean) {
    val shape = RoundedCornerShape(16.dp)
    val box = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Mx.Surface)
    if (!ready || prompt.isBlank()) {
        Box(box, contentAlignment = Alignment.Center) { Text("Sketching concept art…", color = Mx.Sub, fontSize = 13.sp) }
        return
    }
    val url = remember(prompt) {
        val seed = (prompt.hashCode().toLong() and 0x7fffffffL) % 1_000_000L
        "https://image.pollinations.ai/prompt/" + java.net.URLEncoder.encode(prompt.take(700), "UTF-8").replace("+", "%20") +
            "?width=1024&height=576&nologo=true&model=flux&seed=$seed"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SubcomposeAsyncImage(
            model = url, contentDescription = prompt, contentScale = ContentScale.Crop, modifier = box,
            loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Drawing concept art…", color = Mx.Sub, fontSize = 13.sp) } },
            error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Concept art unavailable right now", color = Mx.Faint, fontSize = 13.sp) } }
        )
        Text(prompt, color = Mx.Faint, fontSize = 12.sp, maxLines = 2)
    }
}

/** An image the answer links to (meme, QR code, chart, avatar, cover art). Tap to open the full image. */
@Composable
private fun LinkedImage(alt: String, url: String) {
    val uri = LocalUriHandler.current
    val shape = RoundedCornerShape(14.dp)
    SubcomposeAsyncImage(
        model = url, contentDescription = alt.ifBlank { "image" }, contentScale = ContentScale.Fit,
        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().heightIn(max = 520.dp).clip(shape)
            .clickable { runCatching { uri.openUri(url) } },
        loading = {
            Box(Modifier.fillMaxWidth().height(180.dp).background(Mx.Surface), contentAlignment = Alignment.Center) {
                Text(if (alt.isBlank()) "Loading image…" else "Loading $alt…", color = Mx.Sub, fontSize = 13.sp)
            }
        },
        error = {
            Box(Modifier.fillMaxWidth().height(64.dp).background(Mx.Surface), contentAlignment = Alignment.Center) {
                Text("Image unavailable — tap to open the link", color = Mx.Faint, fontSize = 13.sp)
            }
        }
    )
}
