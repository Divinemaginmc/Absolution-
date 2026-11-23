package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppSettings
import com.example.model.MemoriesLayoutMode
import com.example.model.MemoryItem
import com.example.model.ReminderFilter
import com.example.model.SharedList
import com.example.model.TrendingSuggestion
import com.example.model.UserProfile
import com.example.ui.RecallViewModel
import com.example.ui.UiState
import com.example.ui.components.AiAssistantSheet
import com.example.ui.components.AlarmRingingDialog
import com.example.ui.components.AtmosphericBackdrop
import com.example.ui.components.FloatingGlassNavBar
import com.example.ui.components.FloatingNavDestination
import com.example.ui.components.FloatingMiniTimerBar
import com.example.ui.components.GlowingBrandLogo
import com.example.ui.components.MemoryDetailSheet
import com.example.ui.components.ReminderPickerDialog
import com.example.ui.components.SettingsSheet
import com.example.ui.components.TaskTimerSheet
import com.example.ui.theme.YtRed

enum class RecallTab(val label: String) {
    ADD("Add"),
    MEMORIES("Memories"),
    YOUTUBE("YouTube"),
    ACCOUNT("Account")
}

@Composable
fun RecallHomeScreen(
    viewModel: RecallViewModel,
    onConnectGoogle: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val filteredMemories by viewModel.filteredMemories.collectAsStateWithLifecycle()
    val spacesState by viewModel.sharedListsState.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val captureText by viewModel.captureText.collectAsStateWithLifecycle()
    val aiEnabled by viewModel.aiAutoOrganizeEnabled.collectAsStateWithLifecycle()
    val isCapturing by viewModel.isCapturing.collectAsStateWithLifecycle()
    val pendingReminderMillis by viewModel.pendingReminderMillis.collectAsStateWithLifecycle()
    val pendingSpace by viewModel.pendingSpace.collectAsStateWithLifecycle()
    val pendingPhotoUri by viewModel.pendingPhotoUri.collectAsStateWithLifecycle()
    val pendingYouTubeUrl by viewModel.pendingYouTubeUrl.collectAsStateWithLifecycle()
    val briefingText by viewModel.briefingText.collectAsStateWithLifecycle()
    val trendingSuggestions by viewModel.trendingSuggestions.collectAsStateWithLifecycle()
    val taskTimerState by viewModel.taskTimerState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val reorganizingId by viewModel.reorganizingMemoryId.collectAsStateWithLifecycle()
    val assistantMessages by viewModel.assistantMessages.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(RecallTab.ADD) }
    var youtubeOpenSavedFlag by rememberSaveable { mutableStateOf(false) }
    var selectedMemoryId by remember { mutableStateOf<String?>(null) }
    var reminderTargetMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var showAssistantSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCommunityDialog by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }

    var showFloatingBars by rememberSaveable(currentTab) { mutableStateOf(currentTab != RecallTab.YOUTUBE) }

    LaunchedEffect(showFloatingBars, currentTab) {
        if (showFloatingBars) {
            delay(4000L)
            showFloatingBars = false
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val allMemories = (memoriesState as? UiState.Success)?.data ?: emptyList()
    val spaces = (spacesState as? UiState.Success)?.data ?: emptyList()

    val selectedMemory = remember(allMemories, selectedMemoryId) {
        selectedMemoryId?.let { id -> allMemories.firstOrNull { it.id == id } }
    }

    val overdueCount = remember(allMemories) {
        val now = System.currentTimeMillis()
        allMemories.count { it.isOverdue(now) }
    }

    val activeName = userProfile?.displayName?.ifBlank { viewModel.currentDisplayName } ?: viewModel.currentDisplayName
    val activeAvatar = userProfile?.avatarUri ?: settings.guestAvatarUri

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    BackHandler(enabled = currentTab != RecallTab.ADD) {
        currentTab = RecallTab.ADD
    }

    val destinations = remember(overdueCount) {
        listOf(
            FloatingNavDestination(
                route = RecallTab.ADD,
                label = RecallTab.ADD.label,
                selectedIcon = Icons.Rounded.AddCircle,
                unselectedIcon = Icons.Outlined.AddCircleOutline,
                testTag = "nav_tab_add"
            ),
            FloatingNavDestination(
                route = RecallTab.MEMORIES,
                label = RecallTab.MEMORIES.label,
                selectedIcon = Icons.Rounded.PhotoLibrary,
                unselectedIcon = Icons.Outlined.PhotoLibrary,
                badgeCount = overdueCount,
                testTag = "nav_tab_memories"
            ),
            FloatingNavDestination(
                route = RecallTab.YOUTUBE,
                label = RecallTab.YOUTUBE.label,
                selectedIcon = Icons.Rounded.PlayCircle,
                unselectedIcon = Icons.Outlined.PlayCircle,
                testTag = "nav_tab_youtube"
            ),
            FloatingNavDestination(
                route = RecallTab.ACCOUNT,
                label = RecallTab.ACCOUNT.label,
                selectedIcon = Icons.Rounded.Person,
                unselectedIcon = Icons.Outlined.PersonOutline,
                testTag = "nav_tab_account"
            )
        )
    }

    AtmosphericBackdrop(settings = settings, modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount < -12f) {
                            showFloatingBars = true
                        }
                    }
                }
        ) {
            val useRail = maxWidth >= 760.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(14.dp))
                        GlowingBrandLogo(size = 38.dp, cornerRadius = 10.dp)
                        Spacer(Modifier.height(20.dp))
                        destinations.forEach { dest ->
                            val selected = currentTab == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    youtubeOpenSavedFlag = false
                                    currentTab = dest.route
                                },
                                icon = {
                                    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
                                    if (dest.badgeCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = YtRed, contentColor = Color.White) {
                                                    Text("${dest.badgeCount}")
                                                }
                                            }
                                        ) {
                                            Icon(icon, contentDescription = dest.label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = dest.label)
                                    }
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    // Main Content Full-Screen
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                indication = null,
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            ) {
                                showFloatingBars = !showFloatingBars
                            }
                    ) {
                        if (settings.reducedMotion) {
                            TabContent(
                                currentTab = currentTab,
                                viewModel = viewModel,
                                activeName = activeName,
                                activeAvatar = activeAvatar,
                                settings = settings,
                                memoriesState = memoriesState,
                                filteredMemories = filteredMemories,
                                allMemories = allMemories,
                                spaces = spaces,
                                filters = filters,
                                captureText = captureText,
                                aiEnabled = aiEnabled,
                                isCapturing = isCapturing,
                                pendingReminderMillis = pendingReminderMillis,
                                pendingSpace = pendingSpace,
                                pendingPhotoUri = pendingPhotoUri,
                                pendingYouTubeUrl = pendingYouTubeUrl,
                                briefingText = briefingText,
                                trendingSuggestions = trendingSuggestions,
                                userProfile = userProfile,
                                youtubeOpenSavedFlag = youtubeOpenSavedFlag,
                                onNavigateToTab = { currentTab = it },
                                onOpenYouTubeSaved = {
                                    youtubeOpenSavedFlag = true
                                    currentTab = RecallTab.YOUTUBE
                                },
                                onOpenRecalls = {
                                    viewModel.selectReminderFilter(ReminderFilter.HAS_REMINDER)
                                    currentTab = RecallTab.MEMORIES
                                },
                                onSelectMemory = { selectedMemoryId = it.id },
                                onOpenReminderPicker = { reminderTargetMemory = it },
                                onStartTimer = { item ->
                                    viewModel.startTaskTimer(
                                        taskId = item.id,
                                        taskTitle = item.title,
                                        context = context
                                    )
                                    showTimerSheet = true
                                },
                                onOpenAssistant = { showAssistantSheet = true },
                                onOpenSettings = { showSettingsSheet = true },
                                onOpenCommunity = { showCommunityDialog = true },
                                onConnectGoogle = onConnectGoogle
                            )
                        } else {
                            Crossfade(
                                targetState = currentTab,
                                animationSpec = tween(durationMillis = 150),
                                label = "tab_switch"
                            ) { tab ->
                                TabContent(
                                    currentTab = tab,
                                    viewModel = viewModel,
                                    activeName = activeName,
                                    activeAvatar = activeAvatar,
                                    settings = settings,
                                    memoriesState = memoriesState,
                                    filteredMemories = filteredMemories,
                                    allMemories = allMemories,
                                    spaces = spaces,
                                    filters = filters,
                                    captureText = captureText,
                                    aiEnabled = aiEnabled,
                                    isCapturing = isCapturing,
                                    pendingReminderMillis = pendingReminderMillis,
                                    pendingSpace = pendingSpace,
                                    pendingPhotoUri = pendingPhotoUri,
                                    pendingYouTubeUrl = pendingYouTubeUrl,
                                    briefingText = briefingText,
                                    trendingSuggestions = trendingSuggestions,
                                    userProfile = userProfile,
                                    youtubeOpenSavedFlag = youtubeOpenSavedFlag,
                                    onNavigateToTab = { currentTab = it },
                                    onOpenYouTubeSaved = {
                                        youtubeOpenSavedFlag = true
                                        currentTab = RecallTab.YOUTUBE
                                    },
                                    onOpenRecalls = {
                                        viewModel.selectReminderFilter(ReminderFilter.HAS_REMINDER)
                                        currentTab = RecallTab.MEMORIES
                                    },
                                    onSelectMemory = { selectedMemoryId = it.id },
                                    onOpenReminderPicker = { reminderTargetMemory = it },
                                    onStartTimer = { item ->
                                        viewModel.startTaskTimer(
                                            taskId = item.id,
                                            taskTitle = item.title,
                                            context = context
                                        )
                                        showTimerSheet = true
                                    },
                                    onOpenAssistant = { showAssistantSheet = true },
                                    onOpenSettings = { showSettingsSheet = true },
                                    onOpenCommunity = { showCommunityDialog = true },
                                    onConnectGoogle = onConnectGoogle
                                )
                            }
                        }
                    }

                    // Floating Top Bar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showFloatingBars && (currentTab == RecallTab.ADD || currentTab == RecallTab.MEMORIES),
                        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { -it },
                        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { -it },
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        MaginTopBar(
                            userProfile = userProfile,
                            displayName = activeName,
                            avatarUri = activeAvatar,
                            onJumpToSearch = { currentTab = RecallTab.MEMORIES },
                            onOpenAssistant = { showAssistantSheet = true },
                            onOpenAccount = { currentTab = RecallTab.ACCOUNT },
                            onOpenSettings = { showSettingsSheet = true }
                        )
                    }

                    // Floating Bottom Nav & Timer Bar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showFloatingBars && !useRail,
                        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it },
                        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            FloatingMiniTimerBar(
                                timerState = taskTimerState,
                                onExpand = { showTimerSheet = true }
                            )
                            FloatingGlassNavBar(
                                destinations = destinations,
                                currentRoute = currentTab,
                                onSelect = {
                                    youtubeOpenSavedFlag = false
                                    currentTab = it
                                }
                            )
                        }
                    }

                    // Invisible bottom edge swipe-up trigger area when bars are hidden
                    if (!showFloatingBars && !useRail) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .align(Alignment.BottomCenter)
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures { _, dragAmount ->
                                        if (dragAmount < -8f) {
                                            showFloatingBars = true
                                        }
                                    }
                                }
                                .clickable { showFloatingBars = true }
                        )
                    }
                }
            }
        }
    }

    // Memory Detail & Edit Modal
    selectedMemory?.let { item ->
        MemoryDetailSheet(
            item = item,
            currentUserId = viewModel.currentUserId,
            spaces = spaces,
            searchEngine = settings.searchEngine,
            isReorganizing = reorganizingId == item.id,
            onDismiss = { selectedMemoryId = null },
            onSave = { title, content, cat, status, actionable, tags, subtasks, space, remMillis ->
                viewModel.updateMemoryFull(
                    memory = item,
                    title = title,
                    content = content,
                    category = cat,
                    status = status,
                    actionableTask = actionable,
                    tags = tags,
                    subtasks = subtasks,
                    space = space,
                    reminderMillis = remMillis
                )
            },
            onReorganizeWithAi = { viewModel.reorganizeWithAi(item) },
            onDelete = { viewModel.deleteMemory(item.id) },
            onAddCollaborator = { uid -> viewModel.addCollaboratorToMemory(item, uid) },
            onRemoveCollaborator = { uid -> viewModel.removeCollaboratorFromMemory(item, uid) }
        )
    }

    // Quick Reminder Picker
    reminderTargetMemory?.let { target ->
        ReminderPickerDialog(
            initialMillis = target.reminderAtMillis,
            onSelectMillis = { millis -> viewModel.updateReminder(target, millis) },
            onDismiss = { reminderTargetMemory = null }
        )
    }

    // Local AI Recall Assistant
    if (showAssistantSheet) {
        AiAssistantSheet(
            messages = assistantMessages,
            assistantState = assistantState,
            searchEngine = settings.searchEngine,
            onAsk = { viewModel.askAssistant(it) },
            onResetChat = { viewModel.resetAssistantChat() },
            onClearError = { viewModel.clearAssistantError() },
            onDismiss = { showAssistantSheet = false }
        )
    }

    // Transformative Studio Settings Panel
    if (showSettingsSheet) {
        SettingsSheet(
            userProfile = userProfile,
            displayName = activeName,
            userId = viewModel.currentUserId,
            isGuestMode = viewModel.isGuestMode,
            settings = settings,
            viewModel = viewModel,
            onOpenCommunity = { showCommunityDialog = true },
            onConnectGoogle = onConnectGoogle,
            onSignOut = onSignOut,
            onDismiss = { showSettingsSheet = false }
        )
    }

    // Community / Collaborators Dialog
    if (showCommunityDialog) {
        Dialog(
            onDismissRequest = { showCommunityDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Connected Friends",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { showCommunityDialog = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                    HorizontalDivider()
                    DiscoverUsersScreen(
                        currentUserId = viewModel.currentUserId,
                        users = allUsers,
                        onConnectUser = { targetUser ->
                            val firstMemory = allMemories.firstOrNull { it.ownerId == viewModel.currentUserId }
                            if (firstMemory != null) {
                                viewModel.addCollaboratorToMemory(firstMemory, targetUser.userId)
                                viewModel.showMessage("Shared '${firstMemory.title}' with ${targetUser.displayName}")
                            } else {
                                viewModel.showMessage("User ID: ${targetUser.userId} (save a memory first to share)")
                            }
                        },
                        onCopiedMessage = { msg -> viewModel.showMessage(msg) }
                    )
                }
            }
        }
    }

    // Self-Reminder Alarm / Timer Sheet
    if (showTimerSheet) {
        TaskTimerSheet(
            viewModel = viewModel,
            timerState = taskTimerState,
            onDismiss = { showTimerSheet = false }
        )
    }

    AlarmRingingDialog(
        timerState = taskTimerState,
        onCompleteTask = {
            val tid = taskTimerState.taskId
            viewModel.dismissAlarm(context)
            if (tid != null) {
                allMemories.firstOrNull { it.id == tid }?.let { mem ->
                    viewModel.toggleCompleted(mem)
                }
            }
        },
        onExtend5Mins = { viewModel.extendTimer5Minutes(context) },
        onDismissAlarm = { viewModel.dismissAlarm(context) }
    )
}

@Composable
private fun MaginTopBar(
    userProfile: UserProfile?,
    displayName: String,
    avatarUri: String?,
    onJumpToSearch: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlowingBrandLogo(size = 32.dp, cornerRadius = 9.dp)
                Column {
                    Text(
                        text = "Absolute Magin",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Memories • YouTube • Local AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenAssistant)
                        .testTag("topbar_ask_ai_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Ask Local AI",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Ask AI",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                IconButton(
                    onClick = onJumpToSearch,
                    modifier = Modifier.testTag("topbar_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search Memories",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("topbar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(onClick = onOpenAccount)
                        .testTag("topbar_avatar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(avatarUri, context) {
                                ImageRequest.Builder(context).data(avatarUri).build()
                            },
                            contentDescription = "Account",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = displayName.take(1).uppercase().ifBlank { "M" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    currentTab: RecallTab,
    viewModel: RecallViewModel,
    activeName: String,
    activeAvatar: String?,
    settings: AppSettings,
    memoriesState: UiState<List<MemoryItem>>,
    filteredMemories: List<MemoryItem>,
    allMemories: List<MemoryItem>,
    spaces: List<SharedList>,
    filters: com.example.ui.WorkspaceFilters,
    captureText: String,
    aiEnabled: Boolean,
    isCapturing: Boolean,
    pendingReminderMillis: Long?,
    pendingSpace: SharedList?,
    pendingPhotoUri: String?,
    pendingYouTubeUrl: String?,
    briefingText: String?,
    trendingSuggestions: List<TrendingSuggestion>,
    userProfile: UserProfile?,
    youtubeOpenSavedFlag: Boolean,
    onNavigateToTab: (RecallTab) -> Unit,
    onOpenYouTubeSaved: () -> Unit,
    onOpenRecalls: () -> Unit,
    onSelectMemory: (MemoryItem) -> Unit,
    onOpenReminderPicker: (MemoryItem) -> Unit,
    onStartTimer: (MemoryItem) -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCommunity: () -> Unit,
    onConnectGoogle: () -> Unit
) {
    when (currentTab) {
        RecallTab.ADD -> AddMemoryScreen(
            displayName = activeName,
            avatarUri = activeAvatar,
            captureText = captureText,
            pendingPhotoUri = pendingPhotoUri,
            pendingYouTubeUrl = pendingYouTubeUrl,
            pendingReminderMillis = pendingReminderMillis,
            spaces = spaces,
            pendingSpace = pendingSpace,
            aiAutoOrganizeEnabled = aiEnabled,
            isCapturing = isCapturing,
            settings = settings,
            trendingSuggestions = trendingSuggestions,
            previewInsightProvider = { txt, hasPhoto, yt ->
                viewModel.previewLocalAiOrganization(txt, hasPhoto, yt)
            },
            onTextChange = viewModel::onCaptureTextChange,
            onPhotoPicked = viewModel::setPendingPhotoUri,
            onYouTubeUrlChange = viewModel::setPendingYouTubeUrl,
            onSelectSpace = viewModel::setPendingSpace,
            onCreateSpace = viewModel::createSharedList,
            onToggleAi = viewModel::toggleAiAutoOrganize,
            onSelectReminderPreset = viewModel::setPendingReminderPreset,
            onSelectReminderMillis = viewModel::setPendingReminderMillis,
            onApplyTrendingSuggestion = viewModel::applyTrendingSuggestion,
            onSaveMemory = {
                viewModel.captureMemory(onSaved = {
                    onNavigateToTab(RecallTab.MEMORIES)
                })
            },
            onUpdateAvatar = viewModel::updateProfileAvatar
        )

        RecallTab.MEMORIES -> MemoriesScreen(
            memoriesState = memoriesState,
            filteredMemories = filteredMemories,
            spaces = spaces,
            filters = filters,
            briefingText = briefingText,
            settings = settings,
            onSearchQueryChange = viewModel::updateSearchQuery,
            onSelectCategory = viewModel::selectCategoryFilter,
            onSelectReminderFilter = viewModel::selectReminderFilter,
            onSelectSpaceFilter = viewModel::selectSpaceFilter,
            onToggleLayout = {
                val next = if (settings.memoriesLayout == MemoriesLayoutMode.GRID) {
                    MemoriesLayoutMode.FEED
                } else {
                    MemoriesLayoutMode.GRID
                }
                viewModel.setMemoriesLayout(next)
            },
            onOpenAssistant = onOpenAssistant,
            onRefreshBriefing = viewModel::refreshBriefing,
            onMemoryClick = onSelectMemory,
            onToggleCompleted = viewModel::toggleCompleted,
            onOpenReminderPicker = onOpenReminderPicker,
            onStartTimer = onStartTimer,
            onGoToAddTab = { onNavigateToTab(RecallTab.ADD) }
        )

        RecallTab.YOUTUBE -> YouTubeScreen(
            userProfile = userProfile,
            settings = settings,
            initialSubTabSaved = youtubeOpenSavedFlag,
            onStarYouTube = viewModel::starYouTubeItem,
            onRemoveVideo = viewModel::removeSavedVideo,
            onMessage = viewModel::showMessage
        )

        RecallTab.ACCOUNT -> AccountScreen(
            displayName = activeName,
            userProfile = userProfile,
            isGuestMode = viewModel.isGuestMode,
            memories = allMemories,
            spaces = spaces,
            settings = settings,
            onPickProfileAvatar = viewModel::updateProfileAvatar,
            onPickMemoryPhotoAndGoAdd = { uri ->
                viewModel.setPendingPhotoUri(uri)
                onNavigateToTab(RecallTab.ADD)
            },
            onCreateSpace = viewModel::createSharedList,
            onOpenSettings = onOpenSettings,
            onOpenStarredYouTube = onOpenYouTubeSaved,
            onOpenRecalls = onOpenRecalls,
            onOpenAssistant = onOpenAssistant,
            onOpenCommunity = onOpenCommunity,
            onConnectGoogle = onConnectGoogle
        )
    }
}
