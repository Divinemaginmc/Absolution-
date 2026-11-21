package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.ReminderFilter
import com.example.model.SharedList
import com.example.ui.RecallViewModel
import com.example.ui.UiState
import com.example.ui.components.AiAssistantPanel
import com.example.ui.components.AiAssistantSheet
import com.example.ui.components.MemoryCard
import com.example.ui.components.MemoryDetailContent
import com.example.ui.components.MemoryDetailSheet
import com.example.ui.components.QuickCaptureBar
import com.example.ui.components.ReminderPickerDialog
import java.util.Calendar

private enum class RecallTab(val label: String) {
    WORKSPACE("Workspace"),
    REMINDERS("Reminders"),
    SPACES("Spaces")
}

@Composable
fun RecallHomeScreen(
    viewModel: RecallViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val sharedListsState by viewModel.sharedListsState.collectAsStateWithLifecycle()
    val filteredMemories by viewModel.filteredMemories.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val captureText by viewModel.captureText.collectAsStateWithLifecycle()
    val isCapturing by viewModel.isCapturing.collectAsStateWithLifecycle()
    val aiEnabled by viewModel.aiAutoOrganizeEnabled.collectAsStateWithLifecycle()
    val pendingReminderMillis by viewModel.pendingReminderMillis.collectAsStateWithLifecycle()
    val pendingSpace by viewModel.pendingSpace.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val reorganizingId by viewModel.reorganizingMemoryId.collectAsStateWithLifecycle()
    val assistantMessages by viewModel.assistantMessages.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(RecallTab.WORKSPACE) }
    var selectedMemoryId by remember { mutableStateOf<String?>(null) }
    var showAssistantSheet by remember { mutableStateOf(false) }
    var showCaptureReminderDialog by remember { mutableStateOf(false) }
    var rescheduleTargetMemory by remember { mutableStateOf<MemoryItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (currentTab != RecallTab.WORKSPACE) {
        BackHandler { currentTab = RecallTab.WORKSPACE }
    }

    val allMemories = (memoriesState as? UiState.Success)?.data ?: emptyList()
    val spaces = (sharedListsState as? UiState.Success)?.data ?: emptyList()
    val selectedMemory = allMemories.firstOrNull { it.id == selectedMemoryId }
    val now = System.currentTimeMillis()
    val overdueCount = allMemories.count { it.isOverdue(now) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        RecallTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        overdueCount = overdueCount
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (!isWideScreen || !showAssistantSheet) {
                    ExtendedFloatingActionButton(
                        onClick = { showAssistantSheet = true },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Open AI Assistant"
                            )
                        },
                        text = { Text("Ask Recall") },
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier
                            .then(if (isWideScreen) Modifier.navigationBarsPadding() else Modifier)
                            .testTag("open_ai_assistant_fab")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Spacer(Modifier.height(12.dp))
                        RecallTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        overdueCount = overdueCount
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                    VerticalDivider()
                }

                // Primary content pane
                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        RecallTab.WORKSPACE -> WorkspacePane(
                            displayName = viewModel.currentDisplayName,
                            memoriesState = memoriesState,
                            filteredMemories = filteredMemories,
                            allMemories = allMemories,
                            spaces = spaces,
                            filters = filters,
                            captureText = captureText,
                            isCapturing = isCapturing,
                            aiEnabled = aiEnabled,
                            pendingReminderMillis = pendingReminderMillis,
                            pendingSpace = pendingSpace,
                            selectedMemoryId = if (isWideScreen) selectedMemoryId else null,
                            onCaptureTextChange = viewModel::onCaptureTextChange,
                            onCaptureSubmit = viewModel::captureMemory,
                            onToggleAi = viewModel::toggleAiAutoOrganize,
                            onSelectPresetReminder = viewModel::setPendingReminderPreset,
                            onOpenCustomReminderPicker = { showCaptureReminderDialog = true },
                            onSelectCaptureSpace = viewModel::setPendingSpace,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSelectCategory = viewModel::selectCategoryFilter,
                            onSelectStatus = viewModel::selectStatusFilter,
                            onSelectReminderFilter = viewModel::selectReminderFilter,
                            onSelectSpaceFilter = viewModel::selectSpaceFilter,
                            onClearFilters = viewModel::clearAllFilters,
                            onSelectMemory = { selectedMemoryId = it.id },
                            onToggleCompleted = viewModel::toggleCompleted,
                            onSnoozeClick = { rescheduleTargetMemory = it },
                            onToggleSubtask = viewModel::toggleSubtask
                        )

                        RecallTab.REMINDERS -> RemindersTimelineScreen(
                            memories = allMemories,
                            selectedMemoryId = if (isWideScreen) selectedMemoryId else null,
                            onSelectMemory = { selectedMemoryId = it.id },
                            onToggleCompleted = viewModel::toggleCompleted,
                            onSnoozeOrSchedule = { rescheduleTargetMemory = it },
                            onToggleSubtask = viewModel::toggleSubtask
                        )

                        RecallTab.SPACES -> SpacesScreen(
                            currentUserId = viewModel.currentUserId,
                            currentDisplayName = viewModel.currentDisplayName,
                            spaces = spaces,
                            memories = allMemories,
                            onCreateSpace = viewModel::createSharedList,
                            onAddCollaboratorToSpace = viewModel::addCollaboratorToSpace,
                            onOpenSpaceInWorkspace = { spaceName ->
                                viewModel.selectSpaceFilter(spaceName)
                                currentTab = RecallTab.WORKSPACE
                            },
                            onCopiedMessage = viewModel::showMessage,
                            onSignOut = onSignOut
                        )
                    }
                }

                // Expanded screen supporting pane (Detail or Assistant side-by-side)
                if (isWideScreen && (selectedMemory != null || showAssistantSheet)) {
                    VerticalDivider()
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .width(380.dp)
                            .fillMaxHeight()
                    ) {
                        if (showAssistantSheet) {
                            AiAssistantPanel(
                                messages = assistantMessages,
                                assistantState = assistantState,
                                memoryCount = allMemories.size,
                                onAsk = viewModel::askAssistant,
                                onResetChat = viewModel::resetAssistantChat,
                                onDismissError = viewModel::clearAssistantError,
                                onClose = { showAssistantSheet = false },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 12.dp)
                            )
                        } else if (selectedMemory != null) {
                            MemoryDetailContent(
                                item = selectedMemory,
                                currentUserId = viewModel.currentUserId,
                                spaces = spaces,
                                isReorganizing = reorganizingId == selectedMemory.id,
                                onDismiss = { selectedMemoryId = null },
                                onSave = { title, content, cat, st, task, tags, subs, sp, rem ->
                                    viewModel.updateMemoryFull(
                                        selectedMemory, title, content, cat, st, task, tags, subs, sp, rem
                                    )
                                },
                                onToggleSubtask = { step -> viewModel.toggleSubtask(selectedMemory, step) },
                                onReorganizeWithAi = { viewModel.reorganizeWithAi(selectedMemory) },
                                onDelete = {
                                    viewModel.deleteMemory(selectedMemory.id)
                                    selectedMemoryId = null
                                },
                                onAddCollaborator = { uid -> viewModel.addCollaboratorToMemory(selectedMemory, uid) },
                                onRemoveCollaborator = { uid -> viewModel.removeCollaboratorFromMemory(selectedMemory, uid) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact screen Modal Sheets
        if (!isWideScreen && selectedMemory != null) {
            MemoryDetailSheet(
                item = selectedMemory,
                currentUserId = viewModel.currentUserId,
                spaces = spaces,
                isReorganizing = reorganizingId == selectedMemory.id,
                onDismiss = { selectedMemoryId = null },
                onSave = { title, content, cat, st, task, tags, subs, sp, rem ->
                    viewModel.updateMemoryFull(
                        selectedMemory, title, content, cat, st, task, tags, subs, sp, rem
                    )
                },
                onToggleSubtask = { step -> viewModel.toggleSubtask(selectedMemory, step) },
                onReorganizeWithAi = { viewModel.reorganizeWithAi(selectedMemory) },
                onDelete = {
                    viewModel.deleteMemory(selectedMemory.id)
                    selectedMemoryId = null
                },
                onAddCollaborator = { uid -> viewModel.addCollaboratorToMemory(selectedMemory, uid) },
                onRemoveCollaborator = { uid -> viewModel.removeCollaboratorFromMemory(selectedMemory, uid) }
            )
        }

        if (!isWideScreen && showAssistantSheet) {
            AiAssistantSheet(
                messages = assistantMessages,
                assistantState = assistantState,
                memoryCount = allMemories.size,
                onAsk = viewModel::askAssistant,
                onResetChat = viewModel::resetAssistantChat,
                onDismissError = viewModel::clearAssistantError,
                onDismiss = { showAssistantSheet = false }
            )
        }
    }

    if (showCaptureReminderDialog) {
        ReminderPickerDialog(
            initialMillis = pendingReminderMillis,
            onSelectMillis = { viewModel.setPendingReminderMillis(it) },
            onDismiss = { showCaptureReminderDialog = false }
        )
    }

    rescheduleTargetMemory?.let { target ->
        ReminderPickerDialog(
            initialMillis = target.reminderAtMillis,
            onSelectMillis = { newMillis ->
                viewModel.updateReminder(target, newMillis)
                rescheduleTargetMemory = null
            },
            onDismiss = { rescheduleTargetMemory = null }
        )
    }
}

@Composable
private fun TabIcon(
    tab: RecallTab,
    selected: Boolean,
    overdueCount: Int
) {
    when (tab) {
        RecallTab.WORKSPACE -> Icon(
            imageVector = if (selected) Icons.Rounded.Home else Icons.Outlined.Home,
            contentDescription = tab.label
        )
        RecallTab.REMINDERS -> {
            val icon = if (selected) Icons.Rounded.NotificationsActive else Icons.Outlined.NotificationsNone
            if (overdueCount > 0) {
                BadgedBox(badge = { Badge { Text("$overdueCount") } }) {
                    Icon(imageVector = icon, contentDescription = tab.label)
                }
            } else {
                Icon(imageVector = icon, contentDescription = tab.label)
            }
        }
        RecallTab.SPACES -> Icon(
            imageVector = if (selected) Icons.Rounded.FolderShared else Icons.Outlined.FolderShared,
            contentDescription = tab.label
        )
    }
}

@Composable
private fun WorkspacePane(
    displayName: String,
    memoriesState: UiState<List<MemoryItem>>,
    filteredMemories: List<MemoryItem>,
    allMemories: List<MemoryItem>,
    spaces: List<SharedList>,
    filters: com.example.ui.WorkspaceFilters,
    captureText: String,
    isCapturing: Boolean,
    aiEnabled: Boolean,
    pendingReminderMillis: Long?,
    pendingSpace: SharedList?,
    selectedMemoryId: String?,
    onCaptureTextChange: (String) -> Unit,
    onCaptureSubmit: () -> Unit,
    onToggleAi: () -> Unit,
    onSelectPresetReminder: (com.example.util.ReminderPreset?) -> Unit,
    onOpenCustomReminderPicker: () -> Unit,
    onSelectCaptureSpace: (SharedList?) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit,
    onSelectStatus: (MemoryStatus?) -> Unit,
    onSelectReminderFilter: (ReminderFilter) -> Unit,
    onSelectSpaceFilter: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onSelectMemory: (MemoryItem) -> Unit,
    onToggleCompleted: (MemoryItem) -> Unit,
    onSnoozeClick: (MemoryItem) -> Unit,
    onToggleSubtask: (MemoryItem, String) -> Unit
) {
    val now = System.currentTimeMillis()
    val activeCount = allMemories.count { it.statusEnum == MemoryStatus.ACTIVE }
    val overdueCount = allMemories.count { it.isOverdue(now) }
    val upcomingCount = allMemories.count { it.isUpcoming(now) }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val firstName = displayName.substringBefore(" ").ifBlank { "there" }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 760.dp)
        ) {
            // Editorial Greeting & Status Summary
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$greeting, $firstName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        SummaryPill(
                            label = "$activeCount Active",
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = { onSelectStatus(MemoryStatus.ACTIVE) }
                        )
                        if (overdueCount > 0) {
                            SummaryPill(
                                label = "$overdueCount Overdue",
                                container = MaterialTheme.colorScheme.errorContainer,
                                content = MaterialTheme.colorScheme.onErrorContainer,
                                onClick = { onSelectReminderFilter(ReminderFilter.OVERDUE) }
                            )
                        }
                        if (upcomingCount > 0) {
                            SummaryPill(
                                label = "$upcomingCount Upcoming",
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                content = MaterialTheme.colorScheme.onSecondaryContainer,
                                onClick = { onSelectReminderFilter(ReminderFilter.UPCOMING) }
                            )
                        }
                    }
                }
            }

            // Quick Memory Capture Bar
            item {
                QuickCaptureBar(
                    text = captureText,
                    onTextChange = onCaptureTextChange,
                    onSubmit = onCaptureSubmit,
                    isCapturing = isCapturing,
                    aiEnabled = aiEnabled,
                    onToggleAi = onToggleAi,
                    pendingReminderMillis = pendingReminderMillis,
                    onSelectPresetReminder = onSelectPresetReminder,
                    onOpenCustomReminderPicker = onOpenCustomReminderPicker,
                    spaces = spaces,
                    selectedSpace = pendingSpace,
                    onSelectSpace = onSelectCaptureSpace
                )
            }

            // Search & Filter Bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filters.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search memories, tags, or tasks…") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (filters.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_memories_input")
                    )

                    // Category filter row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = filters.selectedCategory == null &&
                                filters.selectedStatus == null &&
                                filters.selectedReminderFilter == ReminderFilter.ALL &&
                                filters.selectedSpaceName == null,
                            onClick = onClearFilters,
                            label = { Text("All") }
                        )
                        MemoryCategory.entries.forEach { category ->
                            FilterChip(
                                selected = filters.selectedCategory == category,
                                onClick = { onSelectCategory(category) },
                                label = { Text(category.displayName) }
                            )
                        }
                    }

                    // Status & Reminder status filter row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        if (filters.selectedSpaceName != null) {
                            FilterChip(
                                selected = true,
                                onClick = { onSelectSpaceFilter(null) },
                                label = { Text("Space: ${filters.selectedSpaceName}") },
                                trailingIcon = {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear space filter",
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            )
                        }
                        FilterChip(
                            selected = filters.selectedReminderFilter == ReminderFilter.OVERDUE,
                            onClick = { onSelectReminderFilter(ReminderFilter.OVERDUE) },
                            label = { Text("Overdue") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        )
                        FilterChip(
                            selected = filters.selectedReminderFilter == ReminderFilter.UPCOMING,
                            onClick = { onSelectReminderFilter(ReminderFilter.UPCOMING) },
                            label = { Text("Upcoming") }
                        )
                        MemoryStatus.entries.forEach { st ->
                            FilterChip(
                                selected = filters.selectedStatus == st,
                                onClick = { onSelectStatus(st) },
                                label = { Text(st.displayName) }
                            )
                        }
                    }
                }
            }

            // State handling: Loading / Error / Empty / List
            when (memoriesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp)
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = memoriesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredMemories.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(20.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_calm_hero),
                                        contentDescription = "Empty memories illustration",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Text(
                                        text = if (allMemories.isEmpty()) "Your mind is clear" else "No matching items",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (allMemories.isEmpty()) {
                                            "Type anything above and press Enter. Recall will auto-tag, organize, and extract reminders."
                                        } else {
                                            "Try clearing a filter or adjusting your search query."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (allMemories.isNotEmpty()) {
                                        TextButton(onClick = onClearFilters) {
                                            Text("Reset filters")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredMemories, key = { it.id }) { item ->
                            MemoryCard(
                                item = item,
                                isSelected = item.id == selectedMemoryId,
                                onClick = { onSelectMemory(item) },
                                onToggleCompleted = { onToggleCompleted(item) },
                                onSnoozeClick = { onSnoozeClick(item) },
                                onToggleSubtask = { step -> onToggleSubtask(item, step) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(78.dp)) }
        }
    }
}

@Composable
private fun SummaryPill(
    label: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = container,
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
