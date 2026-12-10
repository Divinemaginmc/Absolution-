package com.absolute.maginx.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.ai.Commands
import com.absolute.maginx.ai.Studio
import com.absolute.maginx.ai.WebsiteFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Typing "/" in the message box: every cheat code with a one-line description (like Discord). */
@Composable
fun CheatMenu(cmds: List<Commands.Cmd>, onPick: (Commands.Cmd) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(18.dp)).background(Mx.Surface)
            .border(1.dp, Mx.Line, RoundedCornerShape(18.dp)).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)
    ) {
        Text("CHEAT CODES", color = Mx.Faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        cmds.forEach { c ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(c) }.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(c.emoji, fontSize = 18.sp, modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("/" + c.id, color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.size(8.dp))
                        Text(c.title, color = Mx.Sub, fontSize = 13.sp)
                    }
                    Text(c.hint, color = Mx.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Vibe Studio card under a reply that built or changed the app: version, changed files, Preview (errors → Fix it),
 * restore an older version, publish a live link or push to GitHub.
 */
@Composable
fun StudioCard(vm: MxViewModel, threadId: String, title: String, project: Studio.Project, v: Studio.Version) {
    var preview by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    val isHead = project.head?.msgId == v.msgId
    val busy = vm.studioBusy[threadId]
    val link = vm.studioLink(threadId)
    val repo = vm.studioRepo(threadId)
    val html = remember(v.msgId, v.files) { Studio.bundle(v.files) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var savedFile by remember(v.msgId, v.files) { mutableStateOf<File?>(null) }
    var fileStatus by remember(v.msgId, v.files) { mutableStateOf("Preparing HTML file…") }
    LaunchedEffect(v.msgId, v.files) {
        val outcome = withContext(Dispatchers.IO) {
            runCatching { WebsiteFiles.save(File(ctx.filesDir, "websites"), threadId, v.msgId, v.files) }
        }
        savedFile = outcome.getOrNull()
        fileStatus = if (savedFile != null) "HTML file saved privately · export a copy to your phone" else
            outcome.exceptionOrNull()?.message ?: "Couldn't save the HTML file."
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        val file = savedFile
        if (uri != null && file != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val output = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open destination")
                    output.use { out -> file.inputStream().use { it.copyTo(out) } }
                }
            }
            fileStatus = if (result.isSuccess) "HTML exported successfully" else "Export failed. Please choose a destination and try again."
        }
    }
    if (preview) {
        HtmlPreviewDialog(html, title = "$title · v${v.n}", onFix = if (isHead) { errs -> vm.studioFix(errs) } else null) { preview = false }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pro.Glass).border(1.dp, Pro.GlassLine, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🛠️", fontSize = 20.sp)
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val what = when {
                    v.restoredFrom > 0 -> "restored from v${v.restoredFrom}"
                    v.n == 1 -> "first version · ${v.files.size} files"
                    else -> "changed " + v.changed.take(3).joinToString(", ") + if (v.changed.size > 3) " +${v.changed.size - 3}" else ""
                }
                Text("Version ${v.n}" + (if (isHead) " · latest" else "") + " · " + what, color = Mx.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (savedFile != null) StudioButton("Save HTML", primary = true) { export.launch(Studio.slug(title) + ".html") }
            StudioButton("▶ Preview") { preview = true }
            StudioButton("📄 Files") { files = !files }
            if (isHead) {
                if (project.versions.size > 1) StudioButton("🕘 Versions") { history = !history }
                StudioButton(if (busy == "publish") "Publishing…" else if (link != null) "🌐 Update link" else "🌐 Publish") { if (busy == null) vm.studioPublish(threadId) }
                StudioButton(if (busy == "github") "Pushing…" else "🐙 GitHub") { if (busy == null) vm.studioGithub(threadId) }
            } else if (!vm.streaming) {
                StudioButton("↩️ Restore v${v.n}") { vm.studioRestore(threadId, v.msgId) }
            }
        }
        Text(fileStatus, color = if (savedFile != null) Mx.Sub else Mx.Danger, fontSize = 12.sp)
        if (isHead && link != null) {
            Text("🌐 " + link.removePrefix("https://"), color = Color(0xFF58A6FF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.openLink(link) }.padding(vertical = 2.dp))
        }
        if (isHead && repo != null) {
            Text("🐙 " + repo.removePrefix("https://"), color = Color(0xFF58A6FF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.openLink(repo) }.padding(vertical = 2.dp))
        }
        if (files) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                v.files.forEach { (path, code) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (path in v.changed) "●" else "○", color = if (path in v.changed) Pro.Green else Mx.Faint, fontSize = 11.sp, modifier = Modifier.width(16.dp))
                        Text(path, color = Mx.Text, fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        Text("${code.lines().size} lines", color = Mx.Faint, fontSize = 12.sp)
                    }
                }
            }
        }
        if (history) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                project.versions.asReversed().forEach { old ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("v${old.n}", color = Mx.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(36.dp))
                        Text(
                            if (old.restoredFrom > 0) "restored v${old.restoredFrom}" else old.changed.take(3).joinToString(", "),
                            color = Mx.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        if (old.msgId != v.msgId && !vm.streaming) {
                            Text("Restore", color = Mx.Blue, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { history = false; vm.studioRestore(threadId, old.msgId) }.padding(horizontal = 10.dp, vertical = 4.dp))
                        } else Text("current", color = Mx.Faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    Text(
        label, color = if (primary) Color.Black else Mx.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (primary) Color.White else Mx.Surface2)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp)
    )
}

/** Never hide an incomplete/unrecognized website reply or imply a file was saved. */
@Composable
internal fun StudioMissingFile(response: String) {
    var showRaw by remember(response) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Mx.Surface2).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("No project file is available from this reply. If you expected a website, tap Retry or ask for a complete index.html.",
            color = Mx.Sub, fontSize = 13.sp)
        if (response.contains("```") || response.contains("~~~")) {
            StudioButton(if (showRaw) "Hide original response" else "Show original response") { showRaw = !showRaw }
            if (showRaw) {
                Text("This is the original response, not a verified or saved website.", color = Mx.Sub, fontSize = 12.sp)
                SelectionContainer {
                    Text(response, color = Mx.Text, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()))
                }
            }
        }
    }
}

/** "Writing app.js…" while the AI types a file (the code itself stays in the card, not the chat). */
@Composable
fun StudioWriting(file: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulseDot()
        Spacer(Modifier.size(8.dp))
        Text("Writing $file…", color = Mx.Sub, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}
