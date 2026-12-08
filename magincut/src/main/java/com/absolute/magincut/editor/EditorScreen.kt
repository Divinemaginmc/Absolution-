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
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.absolute.magincut.R
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.MotionLayerEntity
import com.absolute.magincut.motion.MotionOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private val EditorBg = Color(0xFF121315)
private val Panel = Color(0xFF1C1E21)
private val Line = Color(0xFF2D3033)
private val Cyan = Color(0xFF59DCD1)
private val Muted = Color(0xFFA7ACB1)

/** Selected-clip editor. The strip is a clip selector, not a multitrack timeline. */
@Composable
fun EditorScreen(
    clips: List<ClipEntity>, selected: ClipEntity?, layers: List<MotionLayerEntity>, busy: Boolean,
    exportRunning: Boolean, onBack: () -> Unit, onImport: () -> Unit, onSelect: (String) -> Unit,
    onExport: (ClipEntity) -> Unit, onMotion: () -> Unit, onSplit: (String, Long) -> Unit, onTrim: (String) -> Unit
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var help by remember { mutableStateOf(false) }
    var confirmTrim by remember { mutableStateOf(false) }
    var confirmExport by remember { mutableStateOf(false) }
    val player = remember(selected?.id, selected?.inUs, selected?.outUs, selected?.uri, exportRunning) {
        selected?.takeUnless { exportRunning }?.let { clip ->
            ExoPlayer.Builder(context.applicationContext).build().apply {
                val bounds = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.inUs / 1000).setEndPositionMs(clip.outUs / 1000).build()
                setMediaItem(MediaItem.Builder().setUri(Uri.parse(clip.uri)).setClippingConfiguration(bounds).build())
                prepare()
            }
        }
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
                override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
            }
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
            player.addListener(listener)
            videoSize = player.videoSize
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer); player.removeListener(listener); player.release() }
        }
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false }, title = { Text("How to edit") },
        text = { Text("1. Tap Add to import a video.\n\n2. Tap a clip below the preview, then press play or drag the slider.\n\n3. Tap Text to add an animated title, or move the playhead and tap Split.\n\nEach clip previews separately. Export saves only the selected clip and does not include titles yet. Edits save automatically; undo is not available yet.") },
        confirmButton = { TextButton(onClick = { help = false }) { Text("Got it") } }
    )
    if (confirmExport && selected != null) AlertDialog(
        onDismissRequest = { confirmExport = false }, title = { Text("Export selected clip?") },
        text = { Text("This early export saves ONLY the selected clip. Motion titles and other clips will NOT be included yet. Your source video is unchanged. Keep the app open while exporting.") },
        confirmButton = { TextButton(onClick = { confirmExport = false; onExport(selected) }) { Text("Choose save location") } },
        dismissButton = { TextButton(onClick = { confirmExport = false }) { Text("Cancel") } }
    )
    if (confirmTrim && selected != null) AlertDialog(
        onDismissRequest = { confirmTrim = false }, title = { Text("Trim one second?") },
        text = { Text("Remove one second from the end of this clip. Undo is not available yet; your original video stays unchanged.") },
        confirmButton = { TextButton(onClick = { onTrim(selected.id); confirmTrim = false }) { Text("Trim") } },
        dismissButton = { TextButton(onClick = { confirmTrim = false }) { Text("Cancel") } }
    )
    val durationMs = selected?.let { (it.outUs - it.inUs) / 1000 }?.coerceAtLeast(1L) ?: 1L
    val displayedMs = if (dragging) (dragFraction * durationMs).toLong() else positionMs.coerceIn(0L, durationMs)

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
        Row(Modifier.fillMaxWidth().height(54.dp).background(EditorBg).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${clock(displayedMs)} / ${clock(durationMs.takeIf { selected != null } ?: 0L)}", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                player?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() } }
            }, enabled = player != null) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (playing) "Pause" else "Play", tint = if (player == null) Muted else Color.White, modifier = Modifier.size(32.dp))
            }
            Text("CLIP PREVIEW", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Column(Modifier.fillMaxWidth().background(Panel).padding(top = 4.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("PLAYHEAD", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text(if (selected == null) "Add a video to begin" else "Drag to seek in selected clip", color = Muted, style = MaterialTheme.typography.labelSmall)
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
            val canSplit = selected != null && displayedMs > 0 && displayedMs < durationMs && !busy
            Tool("Split", Icons.Default.ContentCut, canSplit) {
                if (selected != null) onSplit(selected.id, displayedMs * 1000L)
            }
            Tool("Trim −1s", Icons.Default.Remove, selected != null && durationMs > 1000 && !busy) { confirmTrim = true }
        }
    }
}

@Composable
private fun Tool(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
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
            Text(clock((clip.outUs - clip.inUs) / 1000), color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun clock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}
