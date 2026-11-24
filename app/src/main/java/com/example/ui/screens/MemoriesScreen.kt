package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppSettings
import com.example.model.MemoriesLayoutMode
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.ReminderFilter
import com.example.model.SharedList
import com.example.model.YouTubeUtils
import com.example.ui.UiState
import com.example.ui.WorkspaceFilters
import com.example.ui.components.GlassSurface
import com.example.ui.components.MemoryCard
import com.example.ui.components.MemorySkeletonList
import com.example.ui.components.ProactiveBriefingCard
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed
import com.example.util.TimeUtils
import com.example.util.WebSearchUtils

@Composable
fun MemoriesScreen(
    memoriesState: UiState<List<MemoryItem>>,
    filteredMemories: List<MemoryItem>,
    spaces: List<SharedList>,
    filters: WorkspaceFilters,
    briefingText: String?,
    settings: AppSettings,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit,
    onSelectReminderFilter: (ReminderFilter) -> Unit,
    onSelectSpaceFilter: (String?) -> Unit,
    onToggleLayout: () -> Unit,
    onOpenAssistant: () -> Unit,
    onRefreshBriefing: () -> Unit,
    onMemoryClick: (MemoryItem) -> Unit,
    onToggleCompleted: (MemoryItem) -> Unit,
    onOpenReminderPicker: (MemoryItem) -> Unit,
    onStartTimer: (MemoryItem) -> Unit,
    onGoToAddTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nowMillis = remember(filteredMemories.size) { System.currentTimeMillis() }
    val allMemories = (memoriesState as? UiState.Success)?.data ?: emptyList()

    val showBriefing = settings.aiProactiveReminders &&
        filters.searchQuery.isBlank() &&
        filters.selectedCategory == null &&
        filters.selectedSpaceName == null

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Search + AI Assistant + Layout Toggle Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = filters.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search memories, photos, #tags…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filters.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memories_search_input")
                    )

                    IconButton(
                        onClick = onToggleLayout,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .testTag("toggle_memories_layout_btn")
                    ) {
                        Icon(
                            imageVector = if (settings.memoriesLayout == MemoriesLayoutMode.GRID) {
                                Icons.Rounded.ViewAgenda
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = "Switch Feed or Grid"
                        )
                    }

                    IconButton(
                        onClick = onOpenAssistant,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .testTag("open_local_ai_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Ask Local AI",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (filters.searchQuery.isNotBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { WebSearchUtils.openGoogleImages(context, filters.searchQuery) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Google Images", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { WebSearchUtils.openFactCheck(context, filters.searchQuery, settings.searchEngine) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Fact Check", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Category Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    YtPillChip(
                        label = "All",
                        selected = filters.selectedCategory == null && filters.selectedReminderFilter == ReminderFilter.ALL,
                        onClick = {
                            onSelectCategory(null)
                            onSelectReminderFilter(ReminderFilter.ALL)
                        }
                    )
                    MemoryCategory.entries.forEach { cat ->
                        YtPillChip(
                            label = cat.displayName,
                            selected = filters.selectedCategory == cat,
                            onClick = { onSelectCategory(cat) }
                        )
                    }
                    YtPillChip(
                        label = "Needs Recall",
                        selected = filters.selectedReminderFilter == ReminderFilter.OVERDUE,
                        onClick = { onSelectReminderFilter(ReminderFilter.OVERDUE) }
                    )
                    YtPillChip(
                        label = "With Recall",
                        selected = filters.selectedReminderFilter == ReminderFilter.HAS_REMINDER,
                        onClick = { onSelectReminderFilter(ReminderFilter.HAS_REMINDER) }
                    )
                }

                if (spaces.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filters.selectedSpaceName == null,
                            onClick = { onSelectSpaceFilter(null) },
                            label = { Text("All Albums") }
                        )
                        FilterChip(
                            selected = filters.selectedSpaceName == "Personal",
                            onClick = {
                                onSelectSpaceFilter(if (filters.selectedSpaceName == "Personal") null else "Personal")
                            },
                            label = { Text("Personal") }
                        )
                        spaces.forEach { space ->
                            FilterChip(
                                selected = filters.selectedSpaceName == space.name,
                                onClick = {
                                    onSelectSpaceFilter(if (filters.selectedSpaceName == space.name) null else space.name)
                                },
                                label = { Text(space.name) }
                            )
                        }
                    }
                }
            }

            // Content Body
            when (memoriesState) {
                is UiState.Loading -> {
                    MemorySkeletonList(
                        count = 3,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                is UiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = memoriesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                is UiState.Success -> {
                    if (filteredMemories.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.widthIn(max = 360.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = if (allMemories.isEmpty()) "Your Memories Vault is Empty" else "No matching memories",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (allMemories.isEmpty()) {
                                        "Keep pictures, writings, recipes, image discoveries, and Starred YouTube favorites here—AI reminds you when you need them."
                                    } else {
                                        "Try clearing a filter or searching with another keyword."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (allMemories.isEmpty()) {
                                    Button(
                                        onClick = onGoToAddTab,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Add First Memory", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else if (settings.memoriesLayout == MemoriesLayoutMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 165.dp),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (showBriefing) {
                                item(
                                    key = "proactive_briefing_grid",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "briefing"
                                ) {
                                    ProactiveBriefingCard(
                                        memories = allMemories,
                                        briefingText = briefingText,
                                        nowMillis = nowMillis,
                                        onRefreshBriefing = onRefreshBriefing,
                                        onStartFocusTimer = onStartTimer
                                    )
                                }
                            }

                            items(
                                items = filteredMemories,
                                key = { it.id },
                                contentType = { "memory_grid_tile" }
                            ) { item ->
                                MemoryGridTile(
                                    item = item,
                                    nowMillis = nowMillis,
                                    onClick = { onMemoryClick(item) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (showBriefing) {
                                item(key = "proactive_briefing", contentType = "briefing") {
                                    ProactiveBriefingCard(
                                        memories = allMemories,
                                        briefingText = briefingText,
                                        nowMillis = nowMillis,
                                        onRefreshBriefing = onRefreshBriefing,
                                        onStartFocusTimer = onStartTimer
                                    )
                                }
                            }

                            items(
                                items = filteredMemories,
                                key = { it.id },
                                contentType = { "memory_card" }
                            ) { item ->
                                MemoryCard(
                                    item = item,
                                    nowMillis = nowMillis,
                                    searchEngine = settings.searchEngine,
                                    onCardClick = { onMemoryClick(item) },
                                    onToggleCompleted = { onToggleCompleted(item) },
                                    onOpenReminderPicker = { onOpenReminderPicker(item) },
                                    onStartTimer = { onStartTimer(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryGridTile(
    item: MemoryItem,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val mediaUrl = remember(item.photoUri, item.youtubeUrl) {
        item.photoUri?.takeIf { it.isNotBlank() } ?: YouTubeUtils.getThumbnailUrl(item.youtubeUrl)
    }
    val isYtChannel = remember(item.youtubeUrl) { YouTubeUtils.isYouTubeChannelUrl(item.youtubeUrl) }

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (!mediaUrl.isNullOrBlank()) {
                val req = remember(mediaUrl, context) {
                    ImageRequest.Builder(context).data(mediaUrl).crossfade(false).build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                ) {
                    AsyncImage(
                        model = req,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.photoUri.isNullOrBlank() && !item.youtubeUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            } else if (isYtChannel) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(YtRed.copy(alpha = 0.12f))
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Subscriptions,
                        contentDescription = "YouTube Channel",
                        tint = YtRed,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.categoryEnum.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.categoryEnum == MemoryCategory.YOUTUBE) YtRed else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = item.title.ifBlank { item.content },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.content.isNotBlank() && item.content != item.title) {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.reminderAtMillis != null) {
                    Text(
                        text = TimeUtils.formatReminderRelative(item.reminderAtMillis, nowMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isOverdue(nowMillis)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun YtPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.onBackground
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.background
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}
