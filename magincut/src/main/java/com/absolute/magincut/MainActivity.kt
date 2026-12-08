package com.absolute.magincut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.editor.EditorScreen
import com.absolute.magincut.motion.MotionEditor

private val Background = Color(0xFF101114)
private val Surface = Color(0xFF1D1F25)
private val Accent = Color(0xFF5AE0D1)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Background, surface = Surface)) {
                CutApp()
            }
        }
    }
}

@Composable
private fun CutApp(vm: EditorViewModel = viewModel()) {
    val projects by vm.projects.collectAsState()
    val projectId by vm.projectId.collectAsState()
    val clips by vm.clips.collectAsState()
    val selectedId by vm.selectedId.collectAsState()
    val message by vm.message.collectAsState()
    val busy by vm.busy.collectAsState()
    val export by vm.export.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importVideos(uris) }
    var pendingExport by remember { mutableStateOf<ClipEntity?>(null) }
    val destinationPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val clip = pendingExport
        pendingExport = null
        if (uri != null && clip != null) vm.exportClip(clip, uri)
    }
    if (export.running) AlertDialog(onDismissRequest = {}, title = { Text("Exporting clip") },
        text = { Column {
            Text("Keep MAGIN CUT open until saving finishes.")
            Spacer(Modifier.height(12.dp))
            if (export.progress == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { (export.progress ?: 0) / 100f }, modifier = Modifier.fillMaxWidth())
            Text(export.progress?.let { "$it%" } ?: "Preparing or saving…", style = MaterialTheme.typography.bodySmall)
        } }, confirmButton = { TextButton(onClick = vm::cancelExport) { Text("Cancel") } })
    if (!export.running && export.message != null) AlertDialog(onDismissRequest = vm::dismissExport,
        title = { Text("Export") }, text = { Text(export.message.orEmpty()) },
        confirmButton = { TextButton(onClick = vm::dismissExport) { Text("OK") } })
    var deleteId by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = projectId != null) { vm.home() }
    if (message != null) AlertDialog(onDismissRequest = vm::dismissMessage, title = { Text("MAGIN CUT") },
        text = { Text(message.orEmpty()) }, confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } })
    if (deleteId != null) AlertDialog(onDismissRequest = { deleteId = null }, title = { Text("Delete project?") },
        text = { Text("The project and its edits will be deleted. Original media is not deleted.") },
        confirmButton = { TextButton(onClick = { deleteId?.let(vm::deleteProject); deleteId = null }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } })

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        if (projectId == null) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
                Text("MAGIN CUT", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                Text("YOUR STORIES, YOUR CUT.", color = Accent, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(24.dp))
                Button(onClick = vm::createProject, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("+  New project") }
                Spacer(Modifier.height(28.dp))
                Text("Recent projects", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                if (projects.isEmpty()) Text("Your projects will appear here.", color = Color.LightGray)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(projects, key = { it.id }) { project ->
                        Row(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(14.dp)).clickable { vm.open(project.id) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(project.name, fontWeight = FontWeight.SemiBold)
                                Text("Tap to open", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                            }
                            TextButton(onClick = { deleteId = project.id }) { Text("Delete") }
                        }
                    }
                }
            }
        } else {
            val currentClips = clips.filter { it.projectId == projectId }
            val selected = currentClips.firstOrNull { it.id == selectedId } ?: currentClips.firstOrNull()
            val layerFlow = remember(selected?.id) { selected?.let { vm.layers(it.id) } }
            val observedLayers = layerFlow?.collectAsState(initial = emptyList())?.value ?: emptyList()
            val layers = observedLayers.filter { it.clipId == selected?.id }
            var showMotion by remember(selected?.id) { mutableStateOf(false) }
            if (showMotion && selected != null) {
                MotionEditor(layers = layers, onDismiss = { showMotion = false },
                    onSave = { layerId, text, preset, placement -> vm.saveTitle(selected.id, layerId, text, preset, placement) },
                    onDelete = { vm.deleteTitle(selected.id, it) })
            }
            EditorScreen(
                clips = currentClips, selected = selected, layers = layers, busy = busy || export.running,
                exportRunning = export.running,
                onBack = vm::home, onImport = { picker.launch(arrayOf("video/*")) }, onSelect = vm::select,
                onExport = { clip -> pendingExport = clip; destinationPicker.launch("MAGIN-CUT-clip.mp4") },
                onMotion = { showMotion = true }, onSplit = vm::splitAt, onTrim = vm::trimOneSecond
            )
        }
    }
}
