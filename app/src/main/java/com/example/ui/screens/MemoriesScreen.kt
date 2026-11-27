package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.components.AnimeCharacterSearchSheet
import com.example.ui.components.DailyTaskProgressCard
import com.example.ui.components.DailyTaskStats
import com.example.ui.components.GlowingBrandLogo
import com.example.ui.components.MemoryCard
import com.example.ui.components.MemorySkeletonList
import com.example.ui.components.ProactiveBriefingCard
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.YtRed
import com.example.ui.theme.fontFamilyForPreset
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
    onOpenMoreOptions: (MemoryItem) -> Unit,
    onToggleCompleted: (MemoryItem) -> Unit,
    onOpenReminderPicker: (MemoryItem) -> Unit,
    onStartTimer: (MemoryItem) -> Unit,
    onGoToAddTab: () -> Unit,
    onOpenYouTube: ((String) -> Unit)? = null,
    onOpenPeople: () -> Unit = {},
    onOpenMusicStudio: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    lastPoppedMemoryId: String? = null,
    dailyTaskStats: DailyTaskStats = DailyTaskStats(),
    onCelebrateDailyGoal: () -> Unit = {},
    onSaveImageMemory: (imageUrl: String, query: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nowMillis = remember(filteredMemories.size) { System.currentTimeMillis() }
    val allMemories = (memoriesState as? UiState.Success)?.data ?: emptyList()
    var showSearchDrawer by remember { mutableStateOf(filters.searchQuery.isNotBlank()) }
    var showAnimeCharacterSearch by remember { mutableStateOf(false) }

    val gridState = rememberLazyStaggeredGridState()
    val feedState = rememberLazyListState()

    val rawCollapseProgress by remember(settings.memoriesLayout) {
        derivedStateOf {
            val (idx, offset) = if (settings.memoriesLayout == MemoriesLayoutMode.GRID) {
                gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            } else {
                feedState.firstVisibleItemIndex to feedState.firstVisibleItemScrollOffset
            }
            if (idx > 0) 1f else (offset / 120f).coerceIn(0f, 1f)
        }
    }
    val headerCollapse by animateFloatAsState(
        targetValue = if (showSearchDrawer) 0f else rawCollapseProgress,
        animationSpec = tween(durationMillis = if (settings.reducedMotion) 0 else 160),
        label = "pinterest_brand_collapse"
    )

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
                .widthIn(max = 840.dp)
                .fillMaxSize()
        ) {
            // Collapsible Enlarged Top Brand & Studio Header ("Absolution" + People/Music/Search + Anime Art & AI)
            val expandedHeightDp = ((1f - headerCollapse) * 102f).dp
            if (expandedHeightDp > 2.dp) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(expandedHeightDp)
                        .clip(RoundedCornerShape(0.dp))
                        .graphicsLayer {
                            alpha = (1f - headerCollapse * 1.25f).coerceIn(0f, 1f)
                            translationY = -headerCollapse * 18f
                        }
                        .padding(start = 14.dp, end = 12.dp, top = 8.dp)
                        .testTag("memories_collapsible_brand_header")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            GlowingBrandLogo(size = 34.dp, cornerRadius = 10.dp)
                            Text(
                                text = "Absolution",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = PlayfairDisplayFontFamily,
                                    fontSize = 24.sp
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onOpenPeople,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("memories_open_people_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = "Signed-in People",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenMusicStudio,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("memories_open_music_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = "Music & Start Sound",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            IconButton(
                                onClick = { showSearchDrawer = !showSearchDrawer },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("memories_toggle_search_btn")
                            ) {
                                Icon(
                                    imageVector = if (showSearchDrawer) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = "Search & Filter Memories",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("memories_open_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Open Settings",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // Enlarged Anime Character Art & AI buttons right side-by-side in Memory tab
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            onClick = { showAnimeCharacterSearch = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.40f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("memories_anime_character_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ImageSearch,
                                    contentDescription = "Anime Character Art",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = "Anime Art",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenAssistant,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("open_local_ai_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Ask Local AI",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = "Magin AI",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Pinned Minimal Underline Top Bar (space at right preserved for Back HUD)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 56.dp, top = 6.dp, bottom = 6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                ) {
                    PinterestUnderlineTab(
                        label = "All",
                        selected = filters.selectedCategory == null && filters.selectedReminderFilter == ReminderFilter.ALL,
                        onClick = {
                            onSelectCategory(null)
                            onSelectReminderFilter(ReminderFilter.ALL)
                        }
                    )
                    MemoryCategory.entries.forEach { cat ->
                        PinterestUnderlineTab(
                            label = cat.displayName,
                            selected = filters.selectedCategory == cat,
                            onClick = { onSelectCategory(cat) }
                        )
                    }
                }

                if (headerCollapse > 0.55f) {
                    IconButton(
                        onClick = { showSearchDrawer = !showSearchDrawer },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (showSearchDrawer) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search & Filter Memories",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showAnimeCharacterSearch = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ImageSearch,
                            contentDescription = "Anime Character Art",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenAssistant,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Ask Local AI",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Expandable Search + Album + View Switch Drawer
            AnimatedVisibility(
                visible = showSearchDrawer,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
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
                                .size(46.dp)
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
                                contentDescription = "Switch Masonry or Feed"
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
                                Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fact Check", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = filters.selectedReminderFilter == ReminderFilter.OVERDUE,
                            onClick = { onSelectReminderFilter(ReminderFilter.OVERDUE) },
                            label = { Text("Needs Recall") }
                        )
                        FilterChip(
                            selected = filters.selectedReminderFilter == ReminderFilter.HAS_REMINDER,
                            onClick = { onSelectReminderFilter(ReminderFilter.HAS_REMINDER) },
                            label = { Text("With Recall") }
                        )
                        if (spaces.isNotEmpty()) {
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
                                    text = if (allMemories.isEmpty()) "Your Memories Board is Empty" else "No matching pins",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (allMemories.isEmpty()) {
                                        "Save images, gallery videos, writings, and YouTube stars from the Plus hub to fill your Pinterest board."
                                    } else {
                                        "Try picking All or clearing the search filter."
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
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text("Add First Memory", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else if (settings.memoriesLayout == MemoriesLayoutMode.GRID) {
                        LazyVerticalStaggeredGrid(
                            state = gridState,
                            columns = StaggeredGridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 36.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalItemSpacing = 10.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("pinterest_masonry_grid")
                        ) {
                            if (allMemories.isNotEmpty() && filters.searchQuery.isBlank()) {
                                item(
                                    key = "daily_task_progress_masonry",
                                    span = StaggeredGridItemSpan.FullLine,
                                    contentType = "progress_card"
                                ) {
                                    DailyTaskProgressCard(
                                        stats = dailyTaskStats,
                                        reducedMotion = settings.reducedMotion,
                                        onCelebrateClick = onCelebrateDailyGoal
                                    )
                                }
                            }

                            if (showBriefing) {
                                item(
                                    key = "proactive_briefing_masonry",
                                    span = StaggeredGridItemSpan.FullLine,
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

                            itemsIndexed(
                                items = filteredMemories,
                                key = { _, item -> item.id },
                                contentType = { _, _ -> "pinterest_pin" }
                            ) { index, item ->
                                PinterestMasonryTile(
                                    item = item,
                                    index = index,
                                    nowMillis = nowMillis,
                                    settings = settings,
                                    isPopping = item.id == lastPoppedMemoryId,
                                    onClick = { onMemoryClick(item) },
                                    onMoreClick = { onOpenMoreOptions(item) },
                                    onOpenYouTube = onOpenYouTube
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = feedState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (allMemories.isNotEmpty() && filters.searchQuery.isBlank()) {
                                item(key = "daily_task_progress_feed", contentType = "progress_card") {
                                    DailyTaskProgressCard(
                                        stats = dailyTaskStats,
                                        reducedMotion = settings.reducedMotion,
                                        onCelebrateClick = onCelebrateDailyGoal
                                    )
                                }
                            }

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
                                    isPopping = item.id == lastPoppedMemoryId,
                                    onCardClick = { onMemoryClick(item) },
                                    onToggleCompleted = { onToggleCompleted(item) },
                                    onOpenReminderPicker = { onOpenReminderPicker(item) },
                                    onStartTimer = { onStartTimer(item) },
                                    onOpenYouTube = onOpenYouTube
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAnimeCharacterSearch) {
        AnimeCharacterSearchSheet(
            initialQuery = filters.searchQuery.ifBlank { "Ichigo Kurosaki" },
            onSaveImage = { imgUrl, charQuery ->
                onSaveImageMemory(imgUrl, charQuery)
            },
            onDismiss = { showAnimeCharacterSearch = false }
        )
    }
}

@Composable
private fun PinterestUnderlineTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (selected) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.58f)
            },
            maxLines = 1
        )
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 28.dp else 0.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground)
        )
    }
}

@Composable
private fun PinterestMasonryTile(
    item: MemoryItem,
    index: Int,
    nowMillis: Long,
    settings: AppSettings,
    isPopping: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onOpenYouTube: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val activeFont = remember(settings.fontStylePreset) { fontFamilyForPreset(settings.fontStylePreset) }
    val popScale = remember(item.id) { Animatable(1f) }
    LaunchedEffect(isPopping) {
        if (isPopping) {
            popScale.snapTo(0.92f)
            popScale.animateTo(
                targetValue = 1.07f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
    }
    val mediaUrl = remember(item.photoUri, item.youtubeUrl) {
        item.photoUri?.takeIf { it.isNotBlank() } ?: YouTubeUtils.getThumbnailUrl(item.youtubeUrl)
    }
    val hasVideo = !item.videoUri.isNullOrBlank()
    val isYtChannel = remember(item.youtubeUrl) { YouTubeUtils.isYouTubeChannelUrl(item.youtubeUrl) }
    val ytTargetUrl = item.youtubeUrl?.takeIf { it.isNotBlank() && item.photoUri.isNullOrBlank() }
    val masonryRatio = remember(item.id, index) {
        when (index % 4) {
            0 -> 0.72f
            1 -> 0.94f
            2 -> 0.66f
            else -> 0.85f
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            }
            .testTag("pinterest_tile_${item.id}")
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    if (isYtChannel && ytTargetUrl != null && onOpenYouTube != null) {
                        onOpenYouTube(ytTargetUrl)
                    } else {
                        // Opens PinterestPinDetailDialog which immediately auto-plays local videos & YouTube clips
                        onClick()
                    }
                }
        ) {
            when {
                !mediaUrl.isNullOrBlank() -> {
                    val req = remember(mediaUrl, context) {
                        ImageRequest.Builder(context).data(mediaUrl).crossfade(false).build()
                    }
                    val isYtVideo = item.photoUri.isNullOrBlank() && !item.youtubeUrl.isNullOrBlank()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(masonryRatio)
                    ) {
                        AsyncImage(
                            model = req,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isYtVideo || hasVideo) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = "Play video",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.68f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = if (hasVideo) "0:18" else "YT",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.58f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                        contentDescription = "Muted preview",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                hasVideo -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(masonryRatio)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF151926), Color(0xFF281629))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "0:18",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.58f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = "Muted preview",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Surface(
                                color = YtRed,
                                shape = CircleShape,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = "Video clip",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = item.title.ifBlank { "Video Clip" },
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = activeFont),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                isYtChannel -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.1f)
                            .background(YtRed.copy(alpha = 0.12f))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Subscriptions,
                                contentDescription = "YouTube Channel",
                                tint = YtRed,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                else -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Text(
                            text = item.categoryEnum.displayName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = item.title.ifBlank { item.content },
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = activeFont),
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.content.isNotBlank() && item.content != item.title) {
                            Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = activeFont),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (index % 2 == 0) 5 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.reminderAtMillis != null) {
                            Text(
                                text = TimeUtils.formatReminderRelative(item.reminderAtMillis, nowMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isOverdue(nowMillis)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Exact Pinterest Footer beneath tile: Title snippet (optional) + `•••` button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = if (!mediaUrl.isNullOrBlank() || hasVideo) item.title else item.tags.firstOrNull()?.let { "#$it" } ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("pinterest_tile_more_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "Pin options and settings",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
