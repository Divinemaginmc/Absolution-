package com.absolute.magincut.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.absolute.magincut.R
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.MotionLayerEntity
import com.absolute.magincut.motion.MotionOverlay
import com.absolute.magincut.effects.spatialEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private val EditorBg = Color(0xFF121315)
private val Panel = Color(0xFF1C1E21)
private val Line = Color(0xFF2D3033)
private val Cyan = Color(0xFF59DCD1)
private val Muted = Color(0xFFA7ACB1)

private const val FRAME_MS = 33L

/** Selected-clip editor. The strip is a clip selector, not a multitrack timeline. */
@Composable
fun EditorScreen(
    clips: List<ClipEntity>, selected: ClipEntity?, layers: List<MotionLayerEntity>, busy: Boolean,
    exportRunning: Boolean, canUndo: Boolean, canRedo: Boolean,
    onBack: () -> Unit, onImport: () -> Unit, onSelect: (String) -> Unit,
    onExport: (ClipEntity) -> Unit, onMotion: () -> Unit, onSplit: (String, Long) -> Unit,
    onTrim: (String) -> Unit, onTrimSide: (String, Long, Boolean) -> Unit,
    onSpeed: (String, Float) -> Unit, onVolume: (String, Float) -> Unit,
    onRotate: (String, Int) -> Unit, onFilter: (String, String) -> Unit,
    onDuplicate: (String) -> Unit, onDeleteClip: (String) -> Unit, onMove: (String, Int) -> Unit,
    onUndo: () -> Unit, onRedo: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var help by remember { mutableStateOf(false) }
    var confirmTrim by remember { mutableStateOf(false) }
    var confirmExport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showVolume by remember { mutableStateOf(false) }
    var showRotate by remember { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(false) }
    var volumeDraft by remember { mutableStateOf(1f) }
    val player = remember(
        selected?.id, selected?.inUs, selected?.outUs, selected?.uri, exportRunning,
        selected?.rotate, selected?.filter,
    ) {
        selected?.takeUnless { exportRunning }?.let { clip ->
            ExoPlayer.Builder(context.applicationContext).build().apply {
                val bounds = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.inUs / 1000).setEndPositionMs(clip.outUs / 1000).build()
                setMediaItem(MediaItem.Builder().setUri(Uri.parse(clip.uri)).setClippingConfiguration(bounds).build())
                // Effects must be attached before prepare; speed and volume are player properties.
                val preview = spatialEffects(clip)
                if (preview.isNotEmpty()) setVideoEffects(preview)
                prepare()
            }
        }
    }
    LaunchedEffect(player, selected?.speed) {
        player?.playbackParameters = PlaybackParameters((selected?.speed ?: 1f).coerceIn(0.25f, 4f))
    }
    LaunchedEffect(player, selected?.volume) {
        player?.volume = (selected?.volume ?: 1f).coerceIn(0f, 1f)
    }
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var playing by remember(player) { mutableStateOf(false) }
    var videoSize by remember(player) { mutableStateOf(VideoSize.UNKNOWN) }
    var error by remember(player) { mutableStateOf<String?>(null) }
    var dragging by remember(player) { mutableStateOf(false) }
    var dragFraction by remember(player) { mutableFloatStateOf(0f) }
    LaunchedEffect(player) {
        if (player != null) while (true) {
            if (!dragging) positionMs = player.currentPosition.coerceAtLeast(0L)
            playing = player.isPlaying
            delay(if (player.isPlaying) 33L else 150L)
        }
    }
    DisposableEffect(player, owner) {
        if (player == null) onDispose { }
        else {
            val listener = object : Player.Listener {
                override fun onPlayerError(playbackError: PlaybackException) {
                    error = "This video cannot play on this device. Check file access and codec support."
                }
                override fun onVideoSizeChanged(size: VideoSize) {
                    videoSize = size
                    // Rotation needs the real frame size to fill without letterboxing; re-attach once known.
                    if (size.width > 0 && size.height > 0 && selected != null) {
                        runCatching { player.setVideoEffects(spatialEffects(selected, size.width, size.height)) }
                    }
                }
            }
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
            player.addListener(listener)
            videoSize = player.videoSize
            if (player.videoSize.width > 0 && player.videoSize.height > 0 && selected != null) {
                runCatching { player.setVideoEffects(spatialEffects(selected, player.videoSize.width, player.videoSize.height)) }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer); player.removeListener(listener); player.release() }
        }
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false }, title = { Text("How to edit") },
        text = { Text("1. Tap Add to import a video.\n\n2. Tap a clip below the preview, then press play, drag the slider, or step frame by frame.\n\n3. The toolbar is your workshop: Text adds animated titles, Split cuts at the playhead, Speed, Volume, Rotate and Filter restyle the clip, Del left/right trims around the playhead, and Undo steps back.\n\nEach clip previews separately. Exports burn the selected clip's titles, speed, volume, rotation and filter into the video. Edits save automatically.") },
        confirmButton = { TextButton(onClick = { help = false }) { Text("Got it") } }
    )
    if (confirmExport && selected != null) AlertDialog(
        onDismissRequest = { confirmExport = false }, title = { Text("Export selected clip?") },
        text = { Text("This export saves ONLY the selected clip with its motion titles, speed, volume, rotation and filter burned in. Other clips are NOT included. Your source video is unchanged. Keep the app open while exporting.") },
        confirmButton = { TextButton(onClick = { confirmExport = false; onExport(selected) }) { Text("Choose save location") } },
        dismissButton = { TextButton(onClick = { confirmExport = false }) { Text("Cancel") } }
    )
    if (confirmTrim && selected != null) AlertDialog(
        onDismissRequest = { confirmTrim = false }, title = { Text("Trim one second?") },
        text = { Text("Remove one second from the end of this clip. Undo is available; your original video stays unchanged.") },
        confirmButton = { TextButton(onClick = { onTrim(selected.id); confirmTrim = false }) { Text("Trim") } },
        dismissButton = { TextButton(onClick = { confirmTrim = false }) { Text("Cancel") } }
    )
    if (confirmDelete && selected != null) AlertDialog(
        onDismissRequest = { confirmDelete = false }, title = { Text("Delete clip?") },
        text = { Text("Removes this clip and its titles from the project. Your original video is not deleted. Undo can bring it back.") },
        confirmButton = { TextButton(onClick = { onDeleteClip(selected.id); confirmDelete = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
    if (showSpeed && selected != null) AlertDialog(
        onDismissRequest = { showSpeed = false }, title = { Text("Playback speed") },
        text = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f).forEach { option ->
                    FilterChip(
                        selected = selected.speed == option,
                        onClick = { onSpeed(selected.id, option); showSpeed = false },
                        label = { Text(speedLabel(option)) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("Done") } },
    )
    if (showVolume && selected != null) AlertDialog(
        onDismissRequest = { showVolume = false }, title = { Text("Clip volume") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${(volumeDraft * 100).toInt()}%", style = MaterialTheme.typography.titleLarge)
                Slider(
                    value = volumeDraft,
                    onValueChange = { volumeDraft = it },
                    onValueChangeFinished = { onVolume(selected.id, volumeDraft) },
                    valueRange = 0f..1f,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { volumeDraft = 0f; onVolume(selected.id, 0f) }) { Text("Mute") }
                    TextButton(onClick = { volumeDraft = 1f; onVolume(selected.id, 1f) }) { Text("Reset") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showVolume = false }) { Text("Done") } },
    )
    if (showRotate && selected != null) AlertDialog(
        onDismissRequest = { showRotate = false }, title = { Text("Rotate clip") },
        text = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 90, 180, 270).forEach { degrees ->
                    FilterChip(
                        selected = selected.rotate == degrees,
                        onClick = { onRotate(selected.id, degrees); showRotate = false },
                        label = { Text("$degrees°") },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { showRotate = false }) { Text("Done") } },
    )
    if (showFilter && selected != null) AlertDialog(
        onDismissRequest = { showFilter = false }, title = { Text("Color filter") },
        text = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.absolute.magincut.ClipFilters.forEach { filter ->
                    FilterChip(
                        selected = selected.filter == filter,
                        onClick = { onFilter(selected.id, filter); showFilter = false },
                        label = { Text(com.absolute.magincut.clipFilterLabel(filter)) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { showFilter = false }) { Text("Done") } },
    )
    val durationMs = selected?.let { (it.outUs - it.inUs) / 1000 }?.coerceAtLeast(1L) ?: 1L
    val displayedMs = if (dragging) (dragFraction * durationMs).toLong() else positionMs.coerceIn(0L, durationMs)
    fun seekTo(targetMs: Long) {
        val target = targetMs.coerceIn(0L, durationMs)
        player?.seekTo(target)
        positionMs = target
    }

    Column(Modifier.fillMaxSize().background(EditorBg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Projects", color = Color.White) }
            Text("EDITOR", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = { help = true }) { Icon(Icons.Default.HelpOutline, contentDescription = "How to edit", tint = Color.White) }
            TextButton(onClick = { confirmExport = true }, enabled = selected != null && !busy) { Text("Export") }
        }
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black), contentAlignment = Alignment.Center) {
            if (player == null || selected == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = Muted, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Start with a video", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text("Import a clip, then add motion text.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onImport, enabled = !busy) { Text(if (busy) "Importing…" else "+ Add video") }
                }
            } else {
                VideoViewport(player, videoSize, layers, selected.inUs + displayedMs * 1000L)
                if (error != null) Text(error.orEmpty(), Modifier.background(Color.Black).padding(16.dp), color = Color.White)
            }
        }
        Row(Modifier.fillMaxWidth().height(54.dp).background(EditorBg).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${clock(displayedMs)} / ${clock(durationMs.takeIf { selected != null } ?: 0L)}",
                color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { seekTo(0L) }, enabled = player != null) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Jump to start", tint = Color.White)
            }
            TextButton(onClick = { player?.let { seekTo(it.currentPosition - FRAME_MS) } }, enabled = player != null) {
                Text("−1f", color = Color.White)
            }
            IconButton(onClick = {
                player?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() } }
            }, enabled = player != null) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (playing) "Pause" else "Play", tint = if (player == null) Muted else Color.White, modifier = Modifier.size(32.dp))
            }
            TextButton(onClick = { player?.let { seekTo(it.currentPosition + FRAME_MS) } }, enabled = player != null) {
                Text("+1f", color = Color.White)
            }
            IconButton(onClick = { seekTo(durationMs) }, enabled = player != null) {
                Icon(Icons.Default.SkipNext, contentDescription = "Jump to end", tint = Color.White)
            }
        }
        Column(Modifier.fillMaxWidth().background(Panel).padding(top = 4.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("PLAYHEAD", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text(if (selected == null) "Add a video to begin" else "Drag to seek · step with −1f / +1f", color = Muted, style = MaterialTheme.typography.labelSmall)
            }
            Slider(
                value = if (dragging) dragFraction else (displayedMs.toFloat() / durationMs).coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragFraction = it },
                onValueChangeFinished = {
                    val target = (dragFraction * durationMs).toLong().coerceIn(0L, durationMs)
                    player?.seekTo(target)
                    positionMs = target
                    dragging = false
                },
                enabled = player != null, modifier = Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 16.dp)
            )
            if (selected != null) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StateBadge(speedLabel(selected.speed))
                    StateBadge("${(selected.volume * 100).toInt()}% vol")
                    if (selected.rotate != 0) StateBadge("${selected.rotate}°")
                    if (selected.filter != "NONE") StateBadge(com.absolute.magincut.clipFilterLabel(selected.filter))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("CLIPS", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text("Tap a clip to select", color = Muted, style = MaterialTheme.typography.labelSmall)
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(70.dp)) {
                items(clips, key = { it.id }) { clip -> ClipTile(clip, clip.id == selected?.id, onSelect) }
                item {
                    Box(Modifier.width(64.dp).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(Line).clickable(enabled = !busy, onClick = onImport), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, contentDescription = "Add video", tint = Color.White)
                    }
                }
            }
            if (selected != null) Text(
                if (layers.isEmpty()) "No text on this clip · tap Text below" else "${layers.size} motion title${if (layers.size == 1) "" else "s"} on this clip · tap Text to edit",
                Modifier.padding(start = 16.dp, top = 8.dp), color = Muted, style = MaterialTheme.typography.labelSmall
            )
        }
        Row(Modifier.fillMaxWidth().height(74.dp).background(EditorBg).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tool("Add", Icons.Default.Add, !busy, onImport)
            Tool("Text", Icons.Default.TextFields, selected != null, onMotion)
            val canSeekInside = selected != null && displayedMs > 0 && displayedMs < durationMs && !busy
            Tool("Split", Icons.Default.ContentCut, canSeekInside) {
                if (selected != null) onSplit(selected.id, displayedMs * 1000L)
            }
            Tool("Trim −1s", Icons.Default.Remove, selected != null && durationMs > 1000 && !busy) { confirmTrim = true }
            Tool("Speed", Icons.Default.Speed, selected != null && !busy) { showSpeed = true }
            Tool("Volume", Icons.Default.VolumeUp, selected != null && !busy) {
                volumeDraft = selected?.volume ?: 1f
                showVolume = true
            }
            Tool("Rotate", Icons.Default.RotateRight, selected != null && !busy) { showRotate = true }
            Tool("Filter", Icons.Default.Tune, selected != null && !busy) { showFilter = true }
            Tool("Duplicate", Icons.Default.ContentCopy, selected != null && !busy) { selected?.let { onDuplicate(it.id) } }
            Tool("Move ◀", Icons.Default.ChevronLeft, selected != null && clips.size > 1 && !busy) { selected?.let { onMove(it.id, -1) } }
            Tool("Move ▶", Icons.Default.ChevronRight, selected != null && clips.size > 1 && !busy) { selected?.let { onMove(it.id, 1) } }
            Tool("Del left", Icons.Default.ChevronLeft, canSeekInside) { if (selected != null) onTrimSide(selected.id, displayedMs * 1000L, true) }
            Tool("Del right", Icons.Default.ChevronRight, canSeekInside) { if (selected != null) onTrimSide(selected.id, displayedMs * 1000L, false) }
            Tool("Delete", Icons.Default.Delete, selected != null && !busy) { confirmDelete = true }
            Tool("Undo", Icons.Default.Undo, canUndo && !busy, onUndo)
            Tool("Redo", Icons.Default.Redo, canRedo && !busy, onRedo)
        }
    }
}

@Composable
private fun StateBadge(label: String) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(Line).padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}

private fun speedLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}×" else "${speed}×"

@Composable
private fun Tool(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.widthIn(min = 78.dp).fillMaxHeight().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val color = if (enabled) Color.White else Color.DarkGray
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(5.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun VideoViewport(player: ExoPlayer, videoSize: VideoSize, layers: List<MotionLayerEntity>, sourceTimeUs: Long) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(factory = {
            (LayoutInflater.from(it).inflate(R.layout.cut_player, null) as PlayerView).apply {
                this.player = player
                useController = false
            }
        }, modifier = Modifier.fillMaxSize(), update = { it.player = player })
        if (videoSize.width > 0 && videoSize.height > 0 && maxWidth.value > 0 && maxHeight.value > 0) {
            val aspect = videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio / videoSize.height.toFloat()
            if (aspect.isFinite() && aspect > 0f) {
                val width = minOf(maxWidth.value, maxHeight.value * aspect).dp
                val height = (width.value / aspect).dp
                MotionOverlay(layers, sourceTimeUs, Modifier.width(width).height(height))
            }
        }
    }
}

@Composable
private fun ClipTile(clip: ClipEntity, selected: Boolean, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, clip.uri, clip.inUs) {
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(clip.uri))
                val frame = if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(clip.inUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 192, 108)
                    else retriever.getFrameAtTime(clip.inUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                frame?.let {
                    val scaled = if (it.width > 384 || it.height > 216) Bitmap.createScaledBitmap(it, 192, 108, true) else it
                    if (scaled !== it) it.recycle()
                    scaled.asImageBitmap()
                }
            } catch (_: Exception) { null } finally { retriever.release() }
        }
    }
    Box(Modifier.width(128.dp).fillMaxHeight().clip(RoundedCornerShape(7.dp))
        .background(Color(0xFF34373A)).border(if (selected) 2.dp else 0.dp, if (selected) Cyan else Color.Transparent, RoundedCornerShape(7.dp))
        .clickable { onSelect(clip.id) }) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(Color.Black.copy(alpha = 0.68f)).padding(horizontal = 6.dp, vertical = 3.dp)) {
            Text(clip.name, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val duration = clock((clip.outUs - clip.inUs) / 1000)
            Text(
                if (clip.speed != 1f) "${speedLabel(clip.speed)} · $duration" else duration,
                color = Color.White, style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun clock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}
