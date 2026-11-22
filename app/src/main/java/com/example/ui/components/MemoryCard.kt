package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.YouTubeUtils
import com.example.ui.theme.CyanGlowPrimary
import com.example.ui.theme.IdeasBadgeDark
import com.example.ui.theme.IdeasContainerDark
import com.example.ui.theme.PersonalBadgeDark
import com.example.ui.theme.PersonalContainerDark
import com.example.ui.theme.PhotosWritingsBadgeDark
import com.example.ui.theme.PhotosWritingsContainerDark
import com.example.ui.theme.RemindersBadgeDark
import com.example.ui.theme.RemindersContainerDark
import com.example.ui.theme.UrgentBadgeDark
import com.example.ui.theme.UrgentContainerDark
import com.example.ui.theme.WorkBadgeDark
import com.example.ui.theme.WorkContainerDark
import com.example.ui.theme.YouTubeRed
import com.example.util.TimeUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryCard(
    item: MemoryItem,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onToggleCompleted: () -> Unit,
    onSnoozeClick: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onStartTimer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val isOverdue = item.isOverdue(now)
    val isCompleted = item.statusEnum == MemoryStatus.COMPLETED
    val isSnoozed = item.statusEnum == MemoryStatus.SNOOZED
    val haptic = LocalHapticFeedback.current

    val (catTextColor, catBgColor) = categoryColors(item.categoryEnum)

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "memory_card_scale"
    )

    val borderBrush = when {
        isSelected -> Brush.linearGradient(
            listOf(
                CyanGlowPrimary,
                CyanGlowPrimary.copy(alpha = 0.6f)
            )
        )
        isOverdue -> Brush.linearGradient(
            listOf(
                Color(0xFFF23F43),
                Color(0xFFF23F43).copy(alpha = 0.35f)
            )
        )
        else -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    }

    val containerColor = if (isCompleted) {
        Color(0xFF232428).copy(alpha = 0.65f)
    } else {
        Color(0xFF2B2D31)
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        shadowElevation = if (isCompleted) 2.dp else 6.dp,
        border = BorderStroke(if (isSelected) 1.6.dp else 1.dp, borderBrush),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .alpha(if (isCompleted) 0.72f else 1f)
            .testTag("memory_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Attached Photo Cover (Aspect Ratio Locked)
            if (!item.photoUri.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1E1F22))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.photoUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Memory Photo Attachment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Embedded YouTube Video Card
            val ytVideoId = YouTubeUtils.extractVideoId(item.youtubeUrl)
            if (!item.youtubeUrl.isNullOrBlank() && ytVideoId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1E1F22),
                    border = BorderStroke(1.dp, Color(0xFF3F4147)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.youtubeUrl)))
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 84.dp, height = 54.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(YouTubeUtils.getThumbnailUrl(item.youtubeUrl))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "YouTube Thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play Video",
                                    tint = YouTubeRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YouTube Video",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = YouTubeRed
                            )
                            Text(
                                text = item.youtubeUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tap to open",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanGlowPrimary
                            )
                        }
                    }
                }
            }

            // Top Row: Category + Space + AI badges
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = catBgColor,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.5.dp, catTextColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = item.categoryEnum.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = catTextColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        color = Color(0xFF35373C),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = item.sharedListName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    if (item.isShared) {
                        Surface(
                            color = CyanGlowPrimary.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = "Shared with ${item.memberUids.size} members",
                                    tint = CyanGlowPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${item.memberUids.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanGlowPrimary
                                )
                            }
                        }
                    }
                }

                if (item.aiOrganized) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Organized with AI",
                        tint = CyanGlowPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Title & Status Toggle Row
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleCompleted()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("toggle_complete_${item.id}")
                ) {
                    Icon(
                        imageVector = when {
                            isCompleted -> Icons.Rounded.CheckCircle
                            isSnoozed -> Icons.Rounded.Snooze
                            else -> Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = if (isCompleted) "Mark active" else "Mark completed",
                        tint = when {
                            isCompleted -> CyanGlowPrimary
                            isSnoozed -> Color(0xFFFEE75C)
                            isOverdue -> Color(0xFFF23F43)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (item.content.isNotBlank() && item.content.trim() != item.title.trim()) {
                        Text(
                            text = item.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Quick Action Buttons (Timer and Snooze)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onStartTimer != null && item.actionableTask && !isCompleted) {
                        IconButton(
                            onClick = onStartTimer,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("start_timer_btn_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = "Start Focus Timer",
                                tint = CyanGlowPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (!isCompleted) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSnoozeClick()
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("snooze_btn_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Snooze,
                                contentDescription = "Snooze or reschedule",
                                tint = if (isSnoozed) Color(0xFFFEE75C) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Subtasks preview
            if (item.subtasks.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(start = 36.dp)
                ) {
                    item.subtasks.take(3).forEach { step ->
                        val checked = step in item.completedSubtasks
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSubtask(step)
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSubtask(step)
                                },
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item.subtasks.size > 3) {
                        Text(
                            text = "+${item.subtasks.size - 3} more steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanGlowPrimary,
                            modifier = Modifier.padding(start = 30.dp, top = 2.dp)
                        )
                    }
                }
            }

            // Bottom metadata row: Reminder indicator + Tags
            val hasBottomMeta = item.reminderAtMillis != null || isSnoozed || item.tags.isNotEmpty()
            if (hasBottomMeta) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 36.dp)
                ) {
                    if (isSnoozed) {
                        val snoozeText = item.snoozedUntilMillis?.let {
                            "Snoozed · ${TimeUtils.formatReminderRelative(it, now)}"
                        } ?: "Snoozed"
                        StatusBadgeChip(
                            icon = Icons.Rounded.Snooze,
                            label = snoozeText,
                            containerColor = Color(0xFF3F3510),
                            contentColor = Color(0xFFFEE75C)
                        )
                    } else if (item.reminderAtMillis != null) {
                        val reminderLabel = TimeUtils.formatReminderRelative(item.reminderAtMillis, now)
                        if (isOverdue) {
                            StatusBadgeChip(
                                icon = Icons.Rounded.WarningAmber,
                                label = reminderLabel,
                                containerColor = Color(0xFF4A181A),
                                contentColor = Color(0xFFF23F43)
                            )
                        } else {
                            StatusBadgeChip(
                                icon = Icons.Rounded.NotificationsActive,
                                label = reminderLabel,
                                containerColor = CyanGlowPrimary.copy(alpha = 0.2f),
                                contentColor = CyanGlowPrimary
                            )
                        }
                    }

                    item.tags.take(3).forEach { tag ->
                        Surface(
                            color = Color(0xFF35373C),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadgeChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
fun categoryColors(category: MemoryCategory): Pair<Color, Color> {
    return when (category) {
        MemoryCategory.URGENT -> UrgentBadgeDark to UrgentContainerDark
        MemoryCategory.WORK -> WorkBadgeDark to WorkContainerDark
        MemoryCategory.PERSONAL -> PersonalBadgeDark to PersonalContainerDark
        MemoryCategory.IDEAS -> IdeasBadgeDark to IdeasContainerDark
        MemoryCategory.REMINDERS -> RemindersBadgeDark to RemindersContainerDark
        MemoryCategory.PHOTOS_AND_WRITINGS -> PhotosWritingsBadgeDark to PhotosWritingsContainerDark
    }
}
