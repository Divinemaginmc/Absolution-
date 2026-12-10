package com.absolute.magincut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.editor.EditorScreen
import com.absolute.magincut.home.HomeScreen
import com.absolute.magincut.motion.MotionEditor

private val Background = Color(0xFF101114)
private val SurfaceColor = Color(0xFF1D1F25)
private val Accent = Color(0xFF5AE0D1)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Background, surface = SurfaceColor)) {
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
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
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
    BackHandler(enabled = projectId != null) { vm.home() }
    if (message != null) AlertDialog(onDismissRequest = vm::dismissMessage, title = { Text("MAGIN CUT") },
        text = { Text(message.orEmpty()) }, confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } })

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        if (projectId == null) {
            HomeScreen(
                projects = projects,
                busy = busy,
                onCreateProject = vm::createProject,
                onOpenProject = vm::open,
                onDeleteProject = vm::deleteProject,
                onRenameProject = vm::renameProject,
                onImport = { picker.launch(arrayOf("video/*")) },
                onInfo = vm::info,
            )
        } else {
            val currentClips = clips.filter { it.projectId == projectId }
            val selected = currentClips.firstOrNull { it.id == selectedId } ?: currentClips.firstOrNull()
            val layerFlow = remember(selected?.id) { selected?.let { vm.layers(it.id) } }
            val observedLayers = layerFlow?.collectAsState(initial = emptyList())?.value ?: emptyList()
            val layers = observedLayers.filter { it.clipId == selected?.id }
            val allLayers by vm.allLayers.collectAsState()
            var showMotion by remember(selected?.id) { mutableStateOf(false) }
            var motionEditId by remember { mutableStateOf<String?>(null) }
            if (showMotion && selected != null) {
                MotionEditor(layers = layers, clip = selected, initialEditId = motionEditId, onDismiss = { showMotion = false },
                    onSave = { layerId, text, preset, placement, startOffsetUs, durationUs ->
                        vm.saveTitle(selected.id, layerId, text, preset, placement, startOffsetUs, durationUs)
                    },
                    onDelete = { vm.deleteTitle(selected.id, it) })
            }
            EditorScreen(
                clips = currentClips, selected = selected, layers = layers, allLayers = allLayers,
                busy = busy || export.running,
                exportRunning = export.running, canUndo = canUndo, canRedo = canRedo,
                onBack = vm::home, onImport = { picker.launch(arrayOf("video/*")) }, onSelect = vm::select,
                onExport = { clip -> pendingExport = clip; destinationPicker.launch("MAGIN-CUT-clip.mp4") },
                onMotion = { motionEditId = null; showMotion = true },
                onEditTitle = { motionEditId = it; showMotion = true },
                onSplit = vm::splitAt, onTrim = vm::trimOneSecond,
                onTrimSide = vm::deleteSide, onSpeed = vm::setSpeed, onVolume = vm::setVolume,
                onRotate = vm::setRotate, onFilter = vm::setFilter,
                onDuplicate = vm::duplicateClip, onDeleteClip = vm::deleteClip, onMove = vm::moveClip,
                onUndo = vm::undo, onRedo = vm::redo,
            )
        }
    }
}
