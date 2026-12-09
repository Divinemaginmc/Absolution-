package com.absolute.maginx.ui

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.plugins.CreativeActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val canvas = Color(0xFF0C0F1B)
private val panel = Color(0xFF171D30)
private val muted = Color(0xFFA6B0C9)
private val accent = Color(0xFF9B87FF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoStudioScreen(vm: MxViewModel, onBack: () -> Unit, onLinux: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("video_studio", 0) }
    var folder by remember { mutableStateOf(prefs.getString("folder", null)?.let { runCatching { Uri.parse(it) }.getOrNull() }) }
    var files by remember { mutableStateOf<List<VideoFiles.Clip>>(emptyList()) }
    var selected by remember { mutableStateOf<VideoFiles.Clip?>(null) }
    var duration by remember { mutableFloatStateOf(0f) }
    var playerView by remember { mutableStateOf<VideoView?>(null) }
    var previewing by remember { mutableStateOf(false) }
    var trim by remember { mutableStateOf(0f..0f) }
    var importing by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var output by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var handledEvents by remember { mutableStateOf(CreativeActivity.events.value.filterNot { it.running }.map { it.id }.toSet()) }
    val events by CreativeActivity.events.collectAsState()
    val running = events.any { it.running && it.tool in setOf("trim_video", "resize_video") }

    fun refresh(selectName: String? = null) {
        val tree = folder ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { VideoFiles.clips(ctx.contentResolver, tree) } }
                .onSuccess { list ->
                    files = list
                    selectName?.let { name -> list.firstOrNull { it.name == name }?.let { selected = it } }
                }.onFailure { message = "Folder unavailable: ${it.message}. Select it again." }
        }
    }
    val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            if (!VideoFiles.isCreativeFolder(uri)) message = "Choose the MAGIN-X-Creative folder inside Downloads on internal storage."
            else {
                val persisted = runCatching {
                    ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }.isSuccess
                if (!persisted) message = "Couldn't keep access to that folder. Please select it again."
                else { folder = uri; prefs.edit().putString("folder", uri.toString()).apply(); message = null }
            }
        }
    }
    val chooseVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val tree = folder
        if (uri != null && tree != null) {
            importing = true
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { VideoFiles.import(ctx.contentResolver, tree, uri) } }
                    .onSuccess { clip -> selected = clip; message = "Copied ${clip.name} to Creative Studio."; refresh(clip.name) }
                    .onFailure { message = "Import failed: ${it.message}" }
                importing = false
            }
        }
    }
    LaunchedEffect(folder) { if (folder != null) refresh() }
    LaunchedEffect(selected?.uri) {
        previewing = false; duration = 0f; trim = 0f..0f
        selected?.let { output = it.name.substringBeforeLast('.') + "_edit_" + System.currentTimeMillis().toString().takeLast(7) + ".mp4" }
    }
    // This is a playback-only preview of the selected time range, not a rendering preview.
    LaunchedEffect(previewing, selected?.uri, trim) {
        while (previewing) {
            delay(100)
            val view = playerView
            if (view == null || view.currentPosition >= (trim.endInclusive * 1000).toInt()) {
                view?.pause(); previewing = false
            }
        }
    }
    // Select only outputs backed by a successful real tool result and found in the granted folder.
    LaunchedEffect(events) {
        val newEvents = events.filter { it.id !in handledEvents && !it.running }
        newEvents.filter { it.ok == true && it.tool in setOf("trim_video", "resize_video") }.lastOrNull()?.let { event ->
            val actual = runCatching { org.json.JSONObject(event.result).optString("file") }.getOrDefault("")
            if (actual.isNotBlank() && actual == event.output) refresh(actual)
        }
        handledEvents = handledEvents + newEvents.map { it.id }

    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false }, title = { Text("Export a new clip?") },
        text = { Text("Create $output from ${selected?.name}, ${time(trim.start)}–${time(trim.endInclusive)}. The original stays unchanged. Processing runs in Termux and can take up to 55 seconds.") },
        confirmButton = { TextButton(onClick = {
            confirming = false
            val clip = selected ?: return@TextButton
            val args = mapOf("input" to clip.name, "output" to output.trim(), "start" to trim.start.toDouble(), "duration" to (trim.endInclusive - trim.start).toDouble())
            exporting = true
            scope.launch {
                val r = vm.runVideoTool("trim_video", args)
                if (r.isError) message = r.text else { message = "Export created: ${args["output"]}"; refresh(args["output"] as String) }
                exporting = false
            }
        }) { Text("Export") } }, dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
    )
    Column(Modifier.fillMaxSize().background(canvas).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text("VIDEO STUDIO", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text("YOUR CREATIVE WORKSPACE", color = muted, fontSize = 10.sp, letterSpacing = 1.2.sp)
            }
            Text(if (running) "● WORKING" else "● IDLE", color = if (running) Color(0xFFFFCB83) else Color(0xFF85E7C5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF302A55), Color(0xFF151C31), Color(0xFF172E42)))), contentAlignment = Alignment.Center) {
                val clip = selected
                if (clip == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Movie, null, tint = Color(0xFFB6A9FF), modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Your story starts here", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text("Import a clip to preview and edit", color = muted, fontSize = 13.sp)
                } else key(clip.uri) {
                    AndroidView(factory = { context ->
                        VideoView(context).apply {
                            val controls = MediaController(context)
                            controls.setAnchorView(this)
                            setMediaController(controls)
                            playerView = this
                            setOnPreparedListener { player ->
                                val d = player.duration / 1000f
                                duration = d.coerceAtLeast(0f); trim = 0f..duration
                                seekTo(1)
                            }
                            setOnErrorListener { _, _, _ -> message = "This video can't be played by the phone's preview player. It may still be supported by FFmpeg."; true }
                            setVideoURI(clip.uri)
                        }
                    }, modifier = Modifier.fillMaxSize(), onRelease = { it.stopPlayback(); if (playerView === it) playerView = null; previewing = false })
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioButton(if (folder == null) "1  Connect folder" else "Change folder", Icons.Outlined.FolderOpen, Modifier.weight(1f)) { chooseFolder.launch(null) }
                StudioButton(if (importing) "Importing…" else "Import video", Icons.Outlined.Add, Modifier.weight(1f), folder != null && !importing) { chooseVideo.launch(arrayOf("video/*", "application/octet-stream")) }
            }
            if (folder == null) Text("First create Downloads/MAGIN-X-Creative (or run Creative Studio status in Termux), then select that exact folder. Imports are copies.", color = muted, fontSize = 12.sp, lineHeight = 18.sp)
            message?.let { Text(it, color = Color(0xFFFFD28D), fontSize = 13.sp) }
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("YOUR CLIPS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold); Text("Downloads / MAGIN-X-Creative", color = muted, fontSize = 11.sp) }
                    Text("Refresh", color = accent, fontSize = 13.sp, modifier = Modifier.clickable { refresh() }.padding(8.dp))
                }
                Spacer(Modifier.height(10.dp))
                if (files.isEmpty()) Text("No clips yet. Import a video or refresh the folder.", color = muted, fontSize = 13.sp)
                else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    files.forEach { clip ->
                        Column(Modifier.width(145.dp).clip(RoundedCornerShape(12.dp)).background(if (selected?.uri == clip.uri) Color(0xFF453C75) else Color(0xFF242C43)).clickable { selected = clip }.padding(10.dp)) {
                            Icon(Icons.Outlined.PlayCircle, null, tint = accent, modifier = Modifier.size(27.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(clip.name, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            StudioCard {
                Text("TRIM YOUR CLIP", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text(if (selected == null) "Choose a clip to set your in and out points." else selected!!.name, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("IN  ${time(trim.start)}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("OUT  ${time(trim.endInclusive)}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (duration > 0f) RangeSlider(value = trim, onValueChange = {
                    val changed = if (it.start != trim.start) it.start else it.endInclusive
                    previewing = false; trim = it
                    playerView?.seekTo((changed * 1000).toInt())
                }, valueRange = 0f..duration)
                else Spacer(Modifier.height(30.dp))
                Text("Selected ${time((trim.endInclusive - trim.start).coerceAtLeast(0f))}  •  Original ${time(duration)}", color = muted, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                StudioButton("Preview selection", Icons.Outlined.PlayArrow, Modifier.fillMaxWidth(), selected != null && duration > 0f && trim.endInclusive - trim.start >= 0.1f) {
                    playerView?.let { it.seekTo((trim.start * 1000).toInt()); it.start(); previewing = true }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(output, { output = it }, label = { Text("New MP4 filename") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                StudioButton("Export selection", Icons.Outlined.ContentCut, Modifier.fillMaxWidth(), selected != null && duration > 0f && trim.endInclusive - trim.start >= 0.1f && output.isNotBlank() && !running && !exporting) { confirming = true }
                Text("Preview plays the selected range of the original; the new clip appears after export completes. No live render frames or percentage are available yet.", color = muted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
            }
            StudioCard {
                Text("ASK MAGIN X", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Describe an edit. Live tool activity appears below.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                OutlinedTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), placeholder = { Text("e.g. Trim this clip to the first 10 seconds") }, minLines = 2)
                Spacer(Modifier.height(8.dp))
                StudioButton(if (vm.streaming) "MAGIN X is working…" else "Send to MAGIN X", Icons.Outlined.AutoAwesome, Modifier.fillMaxWidth(), prompt.isNotBlank() && !vm.streaming) {
                    val clip = selected
                    val context = if (clip != null) "Selected Creative Studio input filename: ${clip.name}. " else ""
                    vm.send(context + prompt.trim()); prompt = ""
                }
                if (vm.streaming) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(vm.status.ifBlank { "Thinking…" }, color = accent, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(top = 8.dp))
                        TextButton(onClick = { vm.stop() }) { Text("Stop reply", color = Color(0xFFFFB3B3)) }
                    }
                    Text("Stopping a reply may not stop a tool already running in Termux.", color = muted, fontSize = 11.sp)
                }
                vm.current?.messages?.lastOrNull { it.role == "assistant" }?.let { reply ->
                    if (reply.text.isNotBlank()) Text("Current chat · latest reply\n" + reply.text.take(1500), color = Color.White, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LIVE ACTIVITY", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("REAL TOOL EVENTS", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                if (events.isEmpty()) Text("No Creative Studio actions in this session yet.", color = muted, fontSize = 12.sp)
                events.takeLast(8).asReversed().forEach { event ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        Text(if (event.running) "◉" else if (event.ok == true) "✓" else "!", color = if (event.ok == false) Color(0xFFFF9E9E) else accent, fontSize = 16.sp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(event.tool.replace('_', ' ') + if (event.running) " · running" else if (event.ok == true) " · complete" else " · failed", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            val detail = listOfNotNull(event.input, event.output?.let { "→ $it" }).joinToString(" ")
                            if (detail.isNotBlank()) Text(detail, color = muted, fontSize = 12.sp)
                            if (!event.running && event.ok == false) Text(event.result, color = Color(0xFFFFB3B3), fontSize = 12.sp)
                        }
                    }
                }
            }
            Text("Video tools require Creative Studio, phone Linux and FFmpeg. Processing stays on your phone; prompts and tool results may be sent to your model provider.", color = muted, fontSize = 11.sp, lineHeight = 16.sp)
            Text("Open Linux settings →", color = accent, fontSize = 13.sp, modifier = Modifier.clickable { onLinux() }.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun StudioCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).border(1.dp, Color(0xFF29334B), RoundedCornerShape(18.dp)).padding(16.dp), content = content)
}

@Composable
internal fun StudioButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, click: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(if (enabled) Color(0xFF393262) else Color(0xFF24283B)).clickable(enabled = enabled, onClick = click).padding(horizontal = 12.dp, vertical = 13.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (enabled) Color.White else muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (enabled) Color.White else muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun time(seconds: Float): String {
    val value = seconds.coerceAtLeast(0f).toInt()
    return String.format(Locale.US, "%02d:%02d", value / 60, value % 60)
}
