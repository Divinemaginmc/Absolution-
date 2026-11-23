package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.SearchEngineOption
import com.example.model.YouTubeUtils
import com.example.ui.theme.IdeasBadgeDark
import com.example.ui.theme.IdeasContainerDark
import com.example.ui.theme.PersonalBadgeDark
import com.example.ui.theme.PersonalContainerDark
import com.example.ui.theme.PhotosBadgeDark
import com.example.ui.theme.PhotosContainerDark
import com.example.ui.theme.RemindersBadgeDark
import com.example.ui.theme.RemindersContainerDark
import com.example.ui.theme.WritingsBadgeDark
import com.example.ui.theme.WritingsContainerDark
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedContainer
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtEmerald
import com.example.util.TimeUtils
import com.example.util.WebSearchUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryCard(
    item: MemoryItem,
    nowMillis: Long,
    searchEngine: SearchEngineOption,
    onCardClick: () -> Unit,
    onToggleCompleted: () -> Unit,
    onOpenReminderPicker: () -> Unit,
    onStartTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isCompleted = item.statusEnum == MemoryStatus.COMPLETED
    val isOverdue = item.isOverdue(nowMillis)
    val ytThumb = remember(item.youtubeUrl) { YouTubeUtils.getThumbnailUrl(item.youtubeUrl) }

    val (catColor, catContainer) = remember(item.category) {
        when (item.categoryEnum) {
            MemoryCategory.PHOTOS -> PhotosBadgeDark to PhotosContainerDark
            MemoryCategory.WRITINGS -> WritingsBadgeDark to WritingsContainerDark
            MemoryCategory.REMINDERS -> RemindersBadgeDark to RemindersContainerDark
            MemoryCategory.IDEAS -> IdeasBadgeDark to IdeasContainerDark
            MemoryCategory.YOUTUBE -> YouTubeRed to YouTubeRedContainer
            MemoryCategory.PERSONAL -> PersonalBadgeDark to PersonalContainerDark
        }
    }

    val borderColor = if (isOverdue) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onCardClick)
            .testTag("memory_card_${item.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Hero Media: User Photo OR YouTube Thumbnail (16:9)
            if (!item.photoUri.isNullOrBlank()) {
                val imageRequest = remember(item.photoUri, context) {
                    ImageRequest.Builder(context)
                        .data(item.photoUri)
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (!ytThumb.isNullOrBlank()) {
                val thumbRequest = remember(ytThumb, context) {
                    ImageRequest.Builder(context)
                        .data(ytThumb)
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                        .clickable {
                            item.youtubeUrl?.let { YouTubeUtils.openExternalUrl(context, it) }
                        }
                ) {
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = "YouTube thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = "Watch video",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Metadata Row: Category Pill + Reminder Status + Quick Done Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = catContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = item.categoryEnum.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        if (item.reminderAtMillis != null) {
                            val remLabel = remember(item.reminderAtMillis, nowMillis) {
                                TimeUtils.formatReminderRelative(item.reminderAtMillis, nowMillis)
                            }
                            Surface(
                                color = if (isOverdue) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isOverdue) Icons.Rounded.NotificationsActive else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (isOverdue) MaterialTheme.colorScheme.error else YtBlue,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = remLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleCompleted,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("toggle_done_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = if (isCompleted) "Mark saved" else "Mark recalled",
                            tint = if (isCompleted) YtEmerald else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Title
                Text(
                    text = item.title.ifBlank { "Saved Memory" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Body Writing / Caption
                if (item.content.isNotBlank() && item.content != item.title) {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Local AI Research / Advice Callout
                if (!item.aiNote.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = YtBlue,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Text(
                                text = item.aiNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Tags
                if (item.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item.tags.take(4).forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = YtBlue
                            )
                        }
                    }
                }

                // Quick Action Footer: Self-Reminder, Google Images, Fact Check, Timer
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MemoryActionChip(
                            icon = Icons.Rounded.NotificationsNone,
                            label = if (item.reminderAtMillis == null) "Remind" else "Edit Time",
                            onClick = onOpenReminderPicker
                        )
                        MemoryActionChip(
                            icon = Icons.Rounded.ImageSearch,
                            label = "Images",
                            onClick = {
                                val query = item.title.ifBlank { item.content }.take(60)
                                WebSearchUtils.openGoogleImages(context, query)
                            }
                        )
                        MemoryActionChip(
                            icon = Icons.Rounded.FactCheck,
                            label = "Fact Check",
                            onClick = {
                                val query = item.title.ifBlank { item.content }.take(80)
                                WebSearchUtils.openFactCheck(context, query, searchEngine)
                            }
                        )
                    }

                    IconButton(
                        onClick = onStartTimer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Start recall timer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
