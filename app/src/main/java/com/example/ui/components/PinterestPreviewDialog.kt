package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppSettings
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.YouTubeUtils
import com.example.ui.theme.YtRed
import com.example.ui.theme.fontFamilyForPreset
import com.example.util.TimeUtils
import kotlinx.coroutines.launch

/**
 * Full-screen Pinterest-inspired Pin Detail Preview matching the user's reference:
 * `<` back arrow, tall rounded hero visual (image / playable VideoView / YouTube / stylized note),
 * metadata + author row with Share, `...` (complex settings), bold Save/Archive pill,
 * and "More to explore" 2-column staggered related pins below.
 */
@Composable
fun PinterestPinDetailDialog(
    item: MemoryItem,
    allMemories: List<MemoryItem>,
    creatorName: String,
    creatorAvatarUri: String?,
    settings: AppSettings,
    onSelectRelated: (MemoryItem) -> Unit,
    onOpenComplexSettings: (MemoryItem) -> Unit,
    onToggleArchive: (MemoryItem) -> Unit,
    onOpenReminderPicker: (MemoryItem) -> Unit,
    onOpenYouTube: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activeFont = remember(settings.fontStylePreset) { fontFamilyForPreset(settings.fontStylePreset) }
    val scaleAnim = remember(item.id) { Animatable(if (settings.reducedMotion) 1f else 0.94f) }
    val alphaAnim = remember(item.id) { Animatable(if (settings.reducedMotion) 1f else 0f) }

    LaunchedEffect(item.id, settings.reducedMotion) {
        if (!settings.reducedMotion) {
            launch {
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                alphaAnim.animateTo(1f, tween(200))
            }
        }
    }

    BackHandler(onBack = onDismiss)

    val ytThumb = remember(item.youtubeUrl) { YouTubeUtils.getThumbnailUrl(item.youtubeUrl) }
    val relatedPins = remember(item.id, allMemories) {
        allMemories.filter { it.id != item.id }.take(8)
    }
    val leftRelated = remember(relatedPins) { relatedPins.filterIndexed { i, _ -> i % 2 == 0 } }
    val rightRelated = remember(relatedPins) { relatedPins.filterIndexed { i, _ -> i % 2 == 1 } }
    val isArchived = item.statusEnum == MemoryStatus.COMPLETED

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    alpha = alphaAnim.value
                }
                .testTag("pinterest_pin_detail_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp)
            ) {
                // Top `<` Back Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("pinterest_detail_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Memories",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    if (item.reminderAtMillis != null) {
                        Surface(
                            onClick = { onOpenReminderPicker(item) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = TimeUtils.formatReminderRelative(item.reminderAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Tall Rounded Hero Visual
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    when {
                        !item.videoUri.isNullOrBlank() -> {
                            var isPlayingVideo by remember(item.videoUri) { mutableStateOf(true) }
                            var hasVideoError by remember(item.videoUri) { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(9f / 14f)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasVideoError) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayCircle,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.8f),
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = "Video preview unavailable on this device",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                } else {
                                    AndroidView(
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                                val controller = MediaController(ctx)
                                                controller.setAnchorView(this)
                                                setMediaController(controller)
                                                setOnErrorListener { _, _, _ ->
                                                    hasVideoError = true
                                                    true
                                                }
                                                setOnPreparedListener { mp ->
                                                    mp.isLooping = true
                                                    if (isPlayingVideo) start()
                                                }
                                                setVideoURI(Uri.parse(item.videoUri))
                                            }
                                        },
                                        update = { vv ->
                                            if (!hasVideoError) {
                                                if (isPlayingVideo && !vv.isPlaying) {
                                                    vv.start()
                                                } else if (!isPlayingVideo && vv.isPlaying) {
                                                    vv.pause()
                                                }
                                            }
                                        },
                                        onRelease = { vv ->
                                            runCatching { vv.stopPlayback() }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        !item.photoUri.isNullOrBlank() -> {
                            val req = remember(item.photoUri, context) {
                                ImageRequest.Builder(context).data(item.photoUri).build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(3f / 4f)
                            )
                        }

                        !ytThumb.isNullOrBlank() -> {
                            val req = remember(ytThumb, context) {
                                ImageRequest.Builder(context).data(ytThumb).build()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 11f)
                                    .background(Color.Black)
                                    .clickable {
                                        item.youtubeUrl?.let { yt ->
                                            if (onOpenYouTube != null) {
                                                onDismiss()
                                                onOpenYouTube(yt)
                                            } else {
                                                YouTubeUtils.openExternalUrl(context, yt)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = req,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = YtRed,
                                        shape = CircleShape,
                                        modifier = Modifier.size(58.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Open on YouTube",
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                            )
                                        )
                                        .padding(24.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            text = item.categoryEnum.displayName.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = item.title.ifBlank { "Saved Note" },
                                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = activeFont),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (item.content.isNotBlank() && item.content != item.title) {
                                            Text(
                                                text = item.content,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = activeFont),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Pinterest Bottom Action Row: Metadata Left + Share + `•••` + Accent Save Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = buildString {
                                append(item.categoryEnum.displayName)
                                if (item.tags.isNotEmpty()) {
                                    append(" · ")
                                    append(item.tags.take(2).joinToString(" ") { "#$it" })
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.title.ifBlank { item.sharedListName },
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = activeFont),
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            if (!creatorAvatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = remember(creatorAvatarUri, context) {
                                        ImageRequest.Builder(context).data(creatorAvatarUri).build()
                                    },
                                    contentDescription = creatorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Text(
                                        text = creatorName.take(1).uppercase().ifBlank { "M" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Text(
                                text = creatorName.ifBlank { item.sharedListName },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val shareText = buildString {
                                    append(item.title)
                                    if (item.content.isNotBlank() && item.content != item.title) {
                                        append("\n\n")
                                        append(item.content)
                                    }
                                    item.youtubeUrl?.let { append("\n$it") }
                                    item.photoUri?.let { append("\n$it") }
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Memory"))
                            },
                            modifier = Modifier.testTag("pinterest_detail_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share Memory",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        IconButton(
                            onClick = { onOpenComplexSettings(item) },
                            modifier = Modifier.testTag("pinterest_detail_more_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "More image settings & edit",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Button(
                            onClick = { onToggleArchive(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isArchived) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFE60023),
                                contentColor = if (isArchived) MaterialTheme.colorScheme.onSurface else Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("pinterest_detail_save_pill")
                        ) {
                            Icon(
                                imageVector = if (isArchived) Icons.Rounded.BookmarkAdded else Icons.Rounded.Bookmark,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isArchived) "Saved" else "Save",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (item.content.isNotBlank() && (!item.photoUri.isNullOrBlank() || !item.videoUri.isNullOrBlank() || !ytThumb.isNullOrBlank())) {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = activeFont),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                if (relatedPins.isNotEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    Text(
                        text = "More to explore",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            leftRelated.forEach { rel ->
                                RelatedExplorePin(item = rel, onClick = { onSelectRelated(rel) })
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            rightRelated.forEach { rel ->
                                RelatedExplorePin(item = rel, onClick = { onSelectRelated(rel) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedExplorePin(
    item: MemoryItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val mediaUrl = remember(item.photoUri, item.youtubeUrl) {
        item.photoUri?.takeIf { it.isNotBlank() } ?: YouTubeUtils.getThumbnailUrl(item.youtubeUrl)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        if (!mediaUrl.isNullOrBlank()) {
            val req = remember(mediaUrl, context) {
                ImageRequest.Builder(context).data(mediaUrl).build()
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (item.id.hashCode() % 2 == 0) 0.78f else 0.96f)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AsyncImage(
                    model = req,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (!item.youtubeUrl.isNullOrBlank() && item.photoUri.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(30.dp)
                    )
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.title.ifBlank { item.content },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
