package com.absolute.magincut.timeline

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.MotionLayerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val TrackBg = Color(0xFF16181A)
private val Hairline = Color(0xFF2D3033)
private val BlockBg = Color(0xFF34373A)
private val Accent = Color(0xFF59DCD1)
private val MutedText = Color(0xFFA7ACB1)

private const val RULER_DP = 22
private const val VIDEO_DP = 74
private const val AUDIO_DP = 38
private const val TEXT_DP = 38
private const val VIEWPORT_DP = RULER_DP + VIDEO_DP + AUDIO_DP + TEXT_DP

/**
 * CapCut-style multitrack timeline: time ruler, video/audio/text tracks, a moving playhead,
 * pinch-to-zoom and drag-to-pan (transform gestures), and tap-to-seek. Time is project time in
 * source microseconds; titles render from every clip, not just the selected one.
 */
@Composable
fun TimelineView(
    clips: List<ClipEntity>,
    layers: List<MotionLayerEntity>,
    selectedId: String?,
    playheadUs: Long,
    busy: Boolean,
    muted: Boolean?,
    onSelectClip: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onAddClip: () -> Unit,
    onAddText: () -> Unit,
    onEditTitle: (String) -> Unit,
    onAudioTap: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val totalUs = clips.sumOf { it.outUs - it.inUs }
    val starts = if (clips.isEmpty()) emptyList() else startTimes(clips.map { it.outUs - it.inUs })
    val durations = clips.map { it.outUs - it.inUs }
    val indexByClip = clips.withIndex().associate { (index, clip) -> clip.id to index }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var viewportWPx by remember { mutableFloatStateOf(0f) }
    val onSeekState = rememberUpdatedState(onSeek)

    // Pinch to zoom (around the viewport centre) and drag to pan, with legal bounds.
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val viewportW = viewportWPx
        if (viewportW <= 0f) return@rememberTransformableState
        val fitPx = if (totalUs > 0) viewportW / totalUs else 0f
        val oldPx = fitPx * zoom
        zoom = (zoom * zoomChange).coerceIn(1f, 20f)
        val newPx = fitPx * zoom
        if (oldPx > 0f) {
            panX = viewportW / 2f - (viewportW / 2f - panX) * (newPx / oldPx) + panChange.x
        } else {
            panX += panChange.x
        }
        panX = panX.coerceIn(minOf(0f, viewportW - totalUs * newPx), 0f)
    }

    Column(modifier.fillMaxWidth().background(Color(0xFF1C1E21)).padding(bottom = 8.dp)) {
        // Quick actions, CapCut style: mute toggle, fit-to-screen, live zoom readout.
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = muted == true,
                enabled = muted != null && !busy,
                onClick = onToggleMute,
                label = { Text(if (muted == true) "Unmute clip" else "Mute clip") },
            )
            FilterChip(
                selected = false,
                enabled = !busy,
                onClick = { zoom = 1f; panX = 0f },
                label = { Text("Fit") },
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${(zoom * 100).roundToInt()}%",
                color = MutedText,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            )
        }
        Row(Modifier.fillMaxWidth()) {
            // Fixed track headers (like CapCut's note/T chips).
            Column(Modifier.width(46.dp).height(VIEWPORT_DP.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(RULER_DP.dp))
                Spacer(Modifier.height(VIDEO_DP.dp))
                Box(Modifier.fillMaxWidth().height(AUDIO_DP.dp), contentAlignment = Alignment.Center) {
                    IconButton(onClick = onAudioTap, enabled = muted != null && !busy) {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = "Clip audio",
                            tint = if (muted == true) MutedText else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(TEXT_DP.dp), contentAlignment = Alignment.Center) {
                    IconButton(onClick = onAddText, enabled = !busy) {
                        Icon(
                            Icons.Default.TextFields,
                            contentDescription = "Add text",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            BoxWithConstraints(
                Modifier.weight(1f).height(VIEWPORT_DP.dp).clip(RoundedCornerShape(8.dp)).background(TrackBg)
                    .onSizeChanged { viewportWPx = it.width.toFloat() }
                    .transformable(transformState),
                contentAlignment = Alignment.TopStart,
            ) {
                val viewportW = constraints.maxWidth.toFloat()
                val fitPx = if (totalUs > 0 && viewportW > 0f) viewportW / totalUs else 0f
                val pxPerUs = fitPx * zoom
                val contentW = totalUs * pxPerUs
                // The tap handler lives in a stable pointerInput, so it reads these through state.
                val totalUsState = rememberUpdatedState(totalUs)
                val pxPerUsState = rememberUpdatedState(pxPerUs)

                // Keep the pan legal when the viewport, zoom level or clip list changes.
                LaunchedEffect(viewportW, zoom, totalUs) {
                    panX = panX.coerceIn(minOf(0f, viewportW - totalUs * pxPerUs), 0f)
                }
                // Auto-follow the playhead while it plays or after seeks, without fighting the user's pan.
                LaunchedEffect(playheadUs, pxPerUs, viewportW) {
                    if (totalUs <= 0f || pxPerUs <= 0f) return@LaunchedEffect
                    val x = playheadUs * pxPerUs + panX
                    if (x < viewportW * 0.15f || x > viewportW * 0.85f) {
                        panX = (viewportW * 0.4f - playheadUs * pxPerUs)
                            .coerceIn(minOf(0f, viewportW - totalUs * pxPerUs), 0f)
                    }
                }

                Box(
                    Modifier.fillMaxHeight()
                        .width(with(density) { contentW.toDp() })
                        .offset { IntOffset(panX.roundToInt(), 0) }
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                val total = totalUsState.value
                                val scale = pxPerUsState.value
                                if (total > 0 && scale > 0f) {
                                    onSeekState.value((pos.x / scale).toLong().coerceIn(0L, total - 1))
                                }
                            }
                        },
                ) {
                    Column(Modifier.fillMaxSize()) {
                        // Time ruler with labeled ticks.
                        Box(Modifier.fillMaxWidth().height(RULER_DP.dp)) {
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(Hairline))
                            val stepUs = rulerStepUs(pxPerUs)
                            if (stepUs > 0 && totalUs > 0) {
                                var t = 0L
                                while (t <= totalUs) {
                                    val x = t * pxPerUs
                                    Box(
                                        Modifier.align(Alignment.BottomStart)
                                            .offset { IntOffset(x.roundToInt(), 0) }
                                            .width(1.dp).height(7.dp).background(MutedText),
                                    )
                                    if (t + stepUs / 2 <= totalUs) {
                                        Box(
                                            Modifier.align(Alignment.BottomStart)
                                                .offset { IntOffset((x + stepUs / 2 * pxPerUs).roundToInt(), 0) }
                                                .width(1.dp).height(4.dp).background(Hairline),
                                        )
                                    }
                                    Text(
                                        tickClock(t / 1000),
                                        Modifier.align(Alignment.TopStart)
                                            .offset { IntOffset((x + 3).roundToInt(), 0) },
                                        color = MutedText,
                                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                    t += stepUs
                                }
                            }
                        }
                        // Video track: positioned thumbnail blocks.
                        Box(Modifier.fillMaxWidth().height(VIDEO_DP.dp)) {
                            clips.forEachIndexed { index, clip ->
                                val xPx = starts[index] * pxPerUs
                                val wPx = (durations[index] * pxPerUs).coerceAtLeast(8f)
                                VideoBlock(
                                    clip = clip,
                                    selected = clip.id == selectedId,
                                    xPx = xPx,
                                    wPx = wPx,
                                    onSelect = onSelectClip,
                                )
                            }
                        }
                        // Audio track: per-clip audio strip; tap anywhere to open volume.
                        Box(
                            Modifier.fillMaxWidth().height(AUDIO_DP.dp)
                                .clickable(enabled = muted != null && !busy, onClick = onAudioTap),
                        ) {
                            Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(1.dp).background(Hairline))
                            clips.forEachIndexed { index, clip ->
                                val xPx = starts[index] * pxPerUs
                                val wPx = (durations[index] * pxPerUs).coerceAtLeast(8f)
                                val silent = clip.volume <= 0f
                                Box(
                                    Modifier.align(Alignment.CenterStart)
                                        .offset { IntOffset(xPx.roundToInt(), 0) }
                                        .width(with(density) { (wPx - 3f).coerceAtLeast(6f).toDp() })
                                        .fillMaxHeight().padding(vertical = 5.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (silent) Color(0xFF3A3D40) else Color(0xFF1E3A34)),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (wPx > 52f) {
                                        Text(
                                            if (silent) "Muted" else "${(clip.volume * 100).toInt()}%",
                                            Modifier.padding(horizontal = 6.dp),
                                            color = if (silent) MutedText else Accent,
                                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        // Text track: title blocks across all clips; empty state adds text.
                        Box(
                            Modifier.fillMaxWidth().height(TEXT_DP.dp)
                                .clickable(enabled = !busy, onClick = onAddText),
                        ) {
                            Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(1.dp).background(Hairline))
                            if (layers.isEmpty()) {
                                Text(
                                    "+ Add text",
                                    Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
                                    color = MutedText,
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                )
                            }
                            layers.forEach { layer ->
                                val index = indexByClip[layer.clipId] ?: return@forEach
                                val clip = clips[index]
                                val clipDur = durations[index]
                                val relStart = (layer.startUs - clip.inUs).coerceIn(0L, clipDur)
                                val relEnd = (layer.endUs - clip.inUs).coerceIn(relStart + 1L, clipDur)
                                val xPx = (starts[index] + relStart) * pxPerUs
                                val wPx = ((relEnd - relStart) * pxPerUs).coerceAtLeast(12f)
                                Box(
                                    Modifier.align(Alignment.CenterStart)
                                        .offset { IntOffset(xPx.roundToInt(), 0) }
                                        .width(with(density) { wPx.toDp() })
                                        .fillMaxHeight().padding(vertical = 6.dp, horizontal = 1.5.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Accent.copy(alpha = 0.32f))
                                        .clickable(enabled = !busy) { onEditTitle(layer.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (wPx > 56f) {
                                        Text(
                                            layer.text,
                                            Modifier.padding(horizontal = 6.dp),
                                            color = Color.White,
                                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Playhead: white line with a top handle, drawn in content space.
                    Box(
                        Modifier.align(Alignment.TopStart)
                            .offset { IntOffset((playheadUs * pxPerUs).roundToInt(), 0) }
                            .width(2.dp).fillMaxHeight().background(Color.White),
                    )
                    Box(
                        Modifier.align(Alignment.TopStart)
                            .offset { IntOffset((playheadUs * pxPerUs - 5).roundToInt(), 0) }
                            .width(12.dp).height(4.dp)
                            .clip(RoundedCornerShape(2.dp)).background(Color.White),
                    )
                }
                // Fixed add button at the right edge of the video row.
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .padding(top = (RULER_DP + 17).dp, end = 6.dp)
                        .size(40.dp).clip(CircleShape).background(Hairline)
                        .clickable(enabled = !busy, onClick = onAddClip),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add video", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                if (clips.isEmpty()) {
                    Text(
                        "Tap + to add a video",
                        Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 50.dp),
                        color = MutedText,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoBlock(
    clip: ClipEntity,
    selected: Boolean,
    xPx: Float,
    wPx: Float,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, clip.uri, clip.inUs) {
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(clip.uri))
                val frame = if (Build.VERSION.SDK_INT >= 27) {
                    retriever.getScaledFrameAtTime(clip.inUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 192, 108)
                } else {
                    retriever.getFrameAtTime(clip.inUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                frame?.let {
                    val scaled = if (it.width > 384 || it.height > 216) Bitmap.createScaledBitmap(it, 192, 108, true) else it
                    if (scaled !== it) it.recycle()
                    scaled.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            } finally {
                retriever.release()
            }
        }
    }
    Box(
        Modifier.offset { IntOffset(xPx.roundToInt(), 0) }
            .width(with(density) { wPx.toDp() })
            .padding(horizontal = 1.5.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(BlockBg)
            .border(if (selected) 2.dp else 0.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(6.dp))
            .clickable { onSelect(clip.id) },
    ) {
        thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (wPx > 72f) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.66f))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    clip.name,
                    color = Color.White,
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium,
                )
                val seconds = (clip.outUs - clip.inUs) / 1_000_000
                Text(
                    String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
                    color = Color.White,
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Smallest "nice" tick step whose pixels stay readable on screen. */
private fun rulerStepUs(pxPerUs: Float): Long {
    if (pxPerUs <= 0f) return 0L
    val steps = longArrayOf(
        500_000L, 1_000_000L, 2_000_000L, 5_000_000L, 10_000_000L, 15_000_000L,
        30_000_000L, 60_000_000L, 120_000_000L, 300_000_000L, 600_000_000L, 1_800_000_000L,
    )
    for (step in steps) if (step * pxPerUs >= 68f) return step
    return steps.last()
}

private fun tickClock(totalSeconds: Long): String {
    val seconds = totalSeconds.coerceAtLeast(0L)
    return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}
