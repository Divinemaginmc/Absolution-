package com.absolute.magincut

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.MotionLayerEntity
import com.absolute.magincut.motion.MotionEditor
import com.absolute.magincut.motion.MotionOverlay
import kotlinx.coroutines.delay
import java.util.Locale

private val Background = Color(0xFF101114)
private val Surface = Color(0xFF1D1F25)
private val Accent = Color(0xFF9BF4D5)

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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importVideos(uris) }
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
            // stateIn may briefly retain the previous project's clips during a switch.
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
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = vm::home) { Text("‹ Projects") }
                    Text("EDITOR", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { picker.launch(arrayOf("video/*")) }, enabled = !busy) { Text(if (busy) "Importing…" else "+ Import") }
                }
                if (selected == null) {
                    Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Text("Import videos to start editing", color = Color.LightGray)
                    }
                } else {
                    ClipPreview(selected, layers, Modifier.fillMaxWidth().weight(1f).background(Color.Black, RoundedCornerShape(16.dp)))
                }
                Spacer(Modifier.height(12.dp))
                Text("CLIPS  ·  SELECTED CLIP PREVIEW", color = Accent, style = MaterialTheme.typography.labelSmall)
                Text("Sequential track · tap a clip to preview", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(currentClips, key = { it.id }) { clip ->
                        Row(Modifier.fillMaxWidth().background(if (clip.id == selected?.id) Color(0xFF304D46) else Surface, RoundedCornerShape(10.dp)).clickable { vm.select(clip.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(clip.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(8.dp))
                            Text(formatDuration(clip.outUs - clip.inUs), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showMotion = true }, enabled = selected != null) { Text("✦ Motion titles") }
                    OutlinedButton(onClick = { selected?.let { vm.splitMidpoint(it.id) } }, enabled = selected != null && !busy) { Text("Split middle") }
                    OutlinedButton(onClick = { selected?.let { vm.trimOneSecond(it.id) } }, enabled = selected != null && !busy) { Text("Trim end 1s") }
                }
            }
        }
    }
}

private fun formatDuration(us: Long): String {
    val seconds = us / 1_000_000
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

@Composable
private fun ClipPreview(clip: ClipEntity, layers: List<MotionLayerEntity>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var error by remember(clip.id, clip.inUs, clip.outUs) { mutableStateOf<String?>(null) }
    var videoSize by remember(clip.id, clip.uri) { mutableStateOf(VideoSize.UNKNOWN) }
    val player = remember(clip.id, clip.inUs, clip.outUs, clip.uri) {
        ExoPlayer.Builder(context).build().apply {
            val config = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.inUs / 1000).setEndPositionMs(clip.outUs / 1000).build()
            setMediaItem(MediaItem.Builder().setUri(Uri.parse(clip.uri)).setClippingConfiguration(config).build())
            prepare()
        }
    }
    var sourceTimeUs by remember(player) { mutableLongStateOf(clip.inUs) }
    LaunchedEffect(player) {
        // Media3's clipped position is relative to the clip; layers use absolute source time.
        while (true) {
            sourceTimeUs = clip.inUs + player.currentPosition.coerceAtLeast(0L) * 1000L
            delay(if (player.isPlaying) 33L else 150L)
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlayerError(playbackError: PlaybackException) { error = "Unable to play this clip on this device. Check file access and codec support." }
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        player.addListener(listener)
        videoSize = player.videoSize
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); player.removeListener(listener); player.release() }
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        AndroidView(factory = {
            (LayoutInflater.from(it).inflate(R.layout.cut_player, null) as PlayerView).apply {
                this.player = player
                useController = true
            }
        }, modifier = Modifier.fillMaxSize(), update = { it.player = player })
        // Match PlayerView's FIT viewport so titles stay on the picture, not the letterbox.
        if (videoSize.width > 0 && videoSize.height > 0 && maxWidth.value > 0 && maxHeight.value > 0) {
            val aspect = videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio / videoSize.height.toFloat()
            if (aspect.isFinite() && aspect > 0f) {
                val width = minOf(maxWidth.value, maxHeight.value * aspect).dp
                val height = (width.value / aspect).dp
                MotionOverlay(layers, sourceTimeUs, Modifier.width(width).height(height))
            }
        }
        if (error != null) Text(error.orEmpty(), modifier = Modifier.background(Color.Black).padding(16.dp), color = Color.White)
    }
}
