package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.ReminderFilter
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.SpaceCategory
import com.example.model.TaskTimerState
import com.example.model.UserProfile
import com.example.ui.RecallViewModel
import com.example.ui.UiState
import com.example.ui.components.AccountProfileSheet
import com.example.ui.components.AiAssistantPanel
import com.example.ui.components.AiAssistantSheet
import com.example.ui.components.AlarmRingingDialog
import com.example.ui.components.AtmosphericBackdrop
import com.example.ui.components.FloatingGlassNavBar
import com.example.ui.components.FloatingMiniTimerBar
import com.example.ui.components.FloatingNavDestination
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlowingBrandLogo
import com.example.ui.components.InteractiveImageCard
import com.example.ui.components.MemoryCard
import com.example.ui.components.MemoryDetailContent
import com.example.ui.components.MemoryDetailSheet
import com.example.ui.components.MemorySkeletonList
import com.example.ui.components.NextUpCard
import com.example.ui.components.ProactiveBriefingCard
import com.example.ui.components.QuickCaptureBar
import com.example.ui.components.ReminderPickerDialog
import com.example.ui.components.TaskTimerSheet
import com.example.util.NotificationHelper
import java.util.Calendar

private enum class RecallTab(val label: String) {
    WORKSPACE("Workspace"),
    REMINDERS("Reminders"),
    SPACES("Spaces"),
    INSIGHTS("Insights"),
    SETTINGS("Settings"),
    SEARCH("Search")
}

@Composable
fun RecallHomeScreen(
    viewModel: RecallViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val taskTimerState by viewModel.taskTimerState.collectAsStateWithLifecycle()
    val briefingText by viewModel.briefingText.collectAsStateWithLifecycle()
    val pendingPhotoUri by viewModel.pendingPhotoUri.collectAsStateWithLifecycle()
    val semanticState by viewModel.semanticState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(RecallTab.WORKSPACE) }
    var selectedMemoryId by remember { mutableStateOf<String?>(null) }
    var showAssistantSheet by remember { mutableStateOf(false) }
    var showCaptureReminderDialog by remember { mutableStateOf(false) }
    var rescheduleTargetMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        viewModel.setPendingPhotoUri(uri?.toString())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* handled */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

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

    val navDestinations = remember(overdueCount) {
        listOf(
            FloatingNavDestination(
                route = RecallTab.WORKSPACE,
                label = RecallTab.WORKSPACE.label,
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_tab_workspace"
            ),
            FloatingNavDestination(
                route = RecallTab.REMINDERS,
                label = RecallTab.REMINDERS.label,
                selectedIcon = Icons.Rounded.NotificationsActive,
                unselectedIcon = Icons.Outlined.NotificationsNone,
                badgeCount = overdueCount,
                testTag = "nav_tab_reminders"
            ),
            FloatingNavDestination(
                route = RecallTab.SPACES,
                label = RecallTab.SPACES.label,
                selectedIcon = Icons.Rounded.FolderShared,
                unselectedIcon = Icons.Outlined.FolderShared,
                testTag = "nav_tab_spaces"
            ),
            FloatingNavDestination(
                route = RecallTab.INSIGHTS,
                label = RecallTab.INSIGHTS.label,
                selectedIcon = Icons.Rounded.AutoGraph,
                unselectedIcon = Icons.Outlined.AutoGraph,
                testTag = "nav_tab_insights"
            ),
            FloatingNavDestination(
                route = RecallTab.SETTINGS,
                label = RecallTab.SETTINGS.label,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings"
            )
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        AtmosphericBackdrop(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = if (isWideScreen) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (isWideScreen) 16.dp else 96.dp)
                    )
                },
                floatingActionButton = {
                    if (!isWideScreen || !showAssistantSheet) {
                        val fabInteraction = remember { MutableInteractionSource() }
                        val fabPressed by fabInteraction.collectIsPressedAsState()
                        val fabScale by animateFloatAsState(
                            targetValue = if (fabPressed) 0.94f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "fab_scale"
                        )
                        ExtendedFloatingActionButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showAssistantSheet = true
                            },
                            interactionSource = fabInteraction,
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Open AI Assistant"
                                )
                            },
                            text = { Text("Ask Magin") },
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier
                                .then(
                                    if (isWideScreen) {
                                        Modifier.navigationBarsPadding()
                                    } else {
                                        Modifier
                                            .navigationBarsPadding()
                                            .padding(bottom = 86.dp)
                                    }
                                )
                                .graphicsLayer {
                                    scaleX = fabScale
                                    scaleY = fabScale
                                }
                                .testTag("open_ai_assistant_fab")
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(if (!isWideScreen) Modifier.statusBarsPadding() else Modifier)
                ) {
                    if (isWideScreen) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f)
                        ) {
                            Spacer(Modifier.height(14.dp))
                            GlowingBrandLogo(size = 42.dp, cornerRadius = 13.dp)
                            Spacer(Modifier.height(18.dp))
                            RecallTab.entries.filter { it != RecallTab.SEARCH }.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentTab = tab
                                    },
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
                            Spacer(Modifier.weight(1f))
                            // Discord style Account Avatar in Rail
                            Surface(
                                onClick = { showAccountSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .padding(bottom = 16.dp)
                                    .size(38.dp)
                                    .testTag("rail_account_avatar_button")
                            ) {
                                if (!userProfile?.avatarUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(userProfile?.avatarUri)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "My Account Profile",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = viewModel.currentDisplayName.take(1).uppercase(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        VerticalDivider(color = Color.White.copy(alpha = 0.08f))
                    }

                    // Primary content pane with smooth ease-in-out transitions
                    Box(modifier = Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                val forward = targetState.ordinal >= initialState.ordinal
                                val slideOffset = if (forward) 36 else -36
                                (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { slideOffset })
                                    .togetherWith(
                                        fadeOut(tween(190, easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(190, easing = FastOutSlowInEasing)) { -slideOffset / 2 }
                                    )
                            },
                            label = "recall_tab_transition"
                        ) { activeTab ->
                            when (activeTab) {
                                RecallTab.WORKSPACE -> WorkspacePane(
                                    displayName = viewModel.currentDisplayName,
                                    userProfile = userProfile,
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
                                    briefingText = briefingText,
                                    pendingPhotoUri = pendingPhotoUri,
                                    onCaptureTextChange = viewModel::onCaptureTextChange,
                                    onCaptureSubmit = viewModel::captureMemory,
                                    onToggleAi = viewModel::toggleAiAutoOrganize,
                                    onSelectPresetReminder = viewModel::setPendingReminderPreset,
                                    onOpenCustomReminderPicker = { showCaptureReminderDialog = true },
                                    onSelectCaptureSpace = viewModel::setPendingSpace,
                                    onPickPhoto = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearPhoto = { viewModel.setPendingPhotoUri(null) },
                                    onRefreshBriefing = { viewModel.refreshBriefing() },
                                    onStartFocusTimer = { task ->
                                        viewModel.startTaskTimer(task.id, task.title, context = context)
                                        showTimerSheet = true
                                    },
                                    onOpenAccount = { showAccountSheet = true },
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onSelectCategory = viewModel::selectCategoryFilter,
                                    onSelectStatus = viewModel::selectStatusFilter,
                                    onSelectReminderFilter = viewModel::selectReminderFilter,
                                    onSelectSpaceFilter = viewModel::selectSpaceFilter,
                                    onClearFilters = viewModel::clearAllFilters,
                                    onSelectMemory = { selectedMemoryId = it.id },
                                    onToggleCompleted = viewModel::toggleCompleted,
                                    onSnoozeClick = { rescheduleTargetMemory = it },
                                    onToggleSubtask = viewModel::toggleSubtask,
                                    onOpenAssistant = { showAssistantSheet = true },
                                    onOpenSearch = { currentTab = RecallTab.SEARCH }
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
                                    onCreateSpace = { name, desc, accent, cat, collab ->
                                        viewModel.createSharedList(name, desc, accent, cat, collab)
                                    },
                                    onAddCollaboratorToSpace = viewModel::addCollaboratorToSpace,
                                    onOpenSpaceInWorkspace = { spaceName ->
                                        viewModel.selectSpaceFilter(spaceName)
                                        currentTab = RecallTab.WORKSPACE
                                    },
                                    onCopiedMessage = viewModel::showMessage,
                                    onSignOut = onSignOut
                                )

                                RecallTab.INSIGHTS -> InsightsScreen(memories = allMemories)

                                RecallTab.SEARCH -> SearchScreen(
                                    allMemories = allMemories,
                                    semanticState = semanticState,
                                    onRunSemanticSearch = viewModel::runSemanticSearch,
                                    onClearSemanticSearch = viewModel::clearSemanticSearch,
                                    onSelectMemory = { selectedMemoryId = it.id }
                                )

                                RecallTab.SETTINGS -> SettingsScreen(
                                    viewModel = viewModel,
                                    aiEnabled = aiEnabled,
                                    selectedAlarmSound = taskTimerState.soundPreference,
                                    memoryCount = allMemories.size,
                                    spaceCount = spaces.size,
                                    onOpenAccount = { showAccountSheet = true },
                                    onSignOut = onSignOut
                                )
                            }
                        }

                        // Floating Mini Timer docked above bottom nav
                        FloatingMiniTimerBar(
                            timerState = taskTimerState,
                            onExpand = { showTimerSheet = true },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = if (!isWideScreen) 86.dp else 16.dp)
                        )

                        if (!isWideScreen) {
                            FloatingGlassNavBar(
                                destinations = navDestinations,
                                currentRoute = currentTab,
                                onSelect = { currentTab = it },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }

                    // Expanded screen supporting pane (Detail or Assistant side-by-side)
                    if (isWideScreen && (selectedMemory != null || showAssistantSheet)) {
                        VerticalDivider(color = Color.White.copy(alpha = 0.08f))
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            modifier = Modifier
                                .width(390.dp)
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
                                        .padding(18.dp)
                                )
                            }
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

        if (showTimerSheet) {
            TaskTimerSheet(
                viewModel = viewModel,
                timerState = taskTimerState,
                onDismiss = { showTimerSheet = false }
            )
        }

        if (showAccountSheet) {
            AccountProfileSheet(
                userProfile = userProfile,
                displayName = viewModel.currentDisplayName,
                userId = viewModel.currentUserId,
                viewModel = viewModel,
                onSignOut = onSignOut,
                onDismiss = { showAccountSheet = false }
            )
        }

        if (taskTimerState.isRinging) {
            AlarmRingingDialog(
                timerState = taskTimerState,
                onCompleteTask = {
                    val task = allMemories.firstOrNull { it.id == taskTimerState.taskId }
                    if (task != null) {
                        viewModel.toggleCompleted(task)
                    }
                    viewModel.dismissAlarm(context)
                },
                onExtend5Mins = {
                    viewModel.extendTimer5Minutes(context)
                },
                onDismissAlarm = {
                    viewModel.dismissAlarm(context)
                }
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
        RecallTab.INSIGHTS -> Icon(
            imageVector = if (selected) Icons.Rounded.AutoGraph else Icons.Outlined.AutoGraph,
            contentDescription = tab.label
        )
        RecallTab.SETTINGS -> Icon(
            imageVector = if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings,
            contentDescription = tab.label
        )
        RecallTab.SEARCH -> Icon(imageVector = Icons.Rounded.Search, contentDescription = tab.label)
    }
}

@Composable
private fun WorkspacePane(
    displayName: String,
    userProfile: UserProfile?,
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
    briefingText: String?,
    pendingPhotoUri: String?,
    onCaptureTextChange: (String) -> Unit,
    onCaptureSubmit: () -> Unit,
    onToggleAi: () -> Unit,
    onSelectPresetReminder: (com.example.util.ReminderPreset?) -> Unit,
    onOpenCustomReminderPicker: () -> Unit,
    onSelectCaptureSpace: (SharedList?) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onRefreshBriefing: () -> Unit,
    onStartFocusTimer: (MemoryItem) -> Unit,
    onOpenAccount: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit,
    onSelectStatus: (MemoryStatus?) -> Unit,
    onSelectReminderFilter: (ReminderFilter) -> Unit,
    onSelectSpaceFilter: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onSelectMemory: (MemoryItem) -> Unit,
    onToggleCompleted: (MemoryItem) -> Unit,
    onSnoozeClick: (MemoryItem) -> Unit,
    onToggleSubtask: (MemoryItem, String) -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenSearch: () -> Unit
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
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 760.dp)
        ) {
            // Prominent Custom Logo Top Header & Greeting with Discord-styled Profile Squircle
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlowingBrandLogo(
                            size = 50.dp,
                            cornerRadius = 16.dp,
                            glowIntensity = 0.36f
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "ABSOLUTE MAGIN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "$greeting, $firstName",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("open_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search memories",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        // Discord Squircle Avatar Profile Button
                        Surface(
                            onClick = onOpenAccount,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .size(46.dp)
                                .testTag("account_avatar_button")
                        ) {
                            if (!userProfile?.avatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(userProfile?.avatarUri)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "My Account Profile",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayName.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        SummaryPill(
                            label = "$activeCount Active",
                            container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = { onSelectStatus(MemoryStatus.ACTIVE) }
                        )
                        if (overdueCount > 0) {
                            SummaryPill(
                                label = "$overdueCount Overdue",
                                container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                content = MaterialTheme.colorScheme.onErrorContainer,
                                onClick = { onSelectReminderFilter(ReminderFilter.OVERDUE) }
                            )
                        }
                        if (upcomingCount > 0) {
                            SummaryPill(
                                label = "$upcomingCount Upcoming",
                                container = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                content = MaterialTheme.colorScheme.onSecondaryContainer,
                                onClick = { onSelectReminderFilter(ReminderFilter.UPCOMING) }
                            )
                        }
                    }
                }
            }

            // Soonest scheduled memory
            item {
                NextUpCard(
                    memories = allMemories,
                    nowMillis = now,
                    onOpen = onSelectMemory,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Proactive AI Daily Briefing & Flagship Focus Card
            item {
                ProactiveBriefingCard(
                    memories = allMemories,
                    briefingText = briefingText,
                    onRefreshBriefing = onRefreshBriefing,
                    onStartFocusTimer = onStartFocusTimer,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Interactive Aspect-Ratio-Locked Hero Image Card
            item {
                InteractiveImageCard(
                    drawableRes = R.drawable.img_calm_hero,
                    contentDescription = "Calm focus sanctuary hero card",
                    aspectRatio = 16f / 7.5f,
                    cornerRadius = 22.dp,
                    onClick = onOpenAssistant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF07090E).copy(alpha = 0.25f),
                                        Color(0xFF07090E).copy(alpha = 0.82f)
                                    )
                                )
                            )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Focus Sanctuary",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = "Tap to reflect or prioritize with Magin AI",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(18.dp)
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
                    pendingPhotoUri = pendingPhotoUri,
                    onPickPhoto = onPickPhoto,
                    onClearPhoto = onClearPhoto,
                    spaces = spaces,
                    selectedSpace = pendingSpace,
                    onSelectSpace = onSelectCaptureSpace
                )
            }

            // Search & Filter Bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.10f)
                        ),
                        shape = RoundedCornerShape(18.dp),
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
                            label = { Text("All") },
                            shape = RoundedCornerShape(14.dp)
                        )
                        MemoryCategory.entries.forEach { category ->
                            FilterChip(
                                selected = filters.selectedCategory == category,
                                onClick = { onSelectCategory(category) },
                                label = { Text(category.displayName) },
                                shape = RoundedCornerShape(14.dp)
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
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        FilterChip(
                            selected = filters.selectedReminderFilter == ReminderFilter.OVERDUE,
                            onClick = { onSelectReminderFilter(ReminderFilter.OVERDUE) },
                            label = { Text("Overdue") },
                            shape = RoundedCornerShape(14.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        )
                        FilterChip(
                            selected = filters.selectedReminderFilter == ReminderFilter.UPCOMING,
                            onClick = { onSelectReminderFilter(ReminderFilter.UPCOMING) },
                            label = { Text("Upcoming") },
                            shape = RoundedCornerShape(14.dp)
                        )
                        MemoryStatus.entries.forEach { st ->
                            FilterChip(
                                selected = filters.selectedStatus == st,
                                onClick = { onSelectStatus(st) },
                                label = { Text(st.displayName) },
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }
                }
            }

            // State handling: Skeleton Loading / Error / Empty / List
            when (memoriesState) {
                is UiState.Loading -> {
                    item {
                        MemorySkeletonList(count = 4)
                    }
                }
                is UiState.Error -> {
                    item {
                        GlassSurface(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = memoriesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredMemories.isEmpty()) {
                        item {
                            GlassSurface(
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    InteractiveImageCard(
                                        drawableRes = R.drawable.ic_absolute_magin_icon,
                                        contentDescription = "Absolute Magin artwork",
                                        aspectRatio = 1f,
                                        cornerRadius = 24.dp,
                                        onClick = onOpenAssistant,
                                        modifier = Modifier.size(132.dp)
                                    )
                                    Text(
                                        text = if (allMemories.isEmpty()) "Your mind is clear" else "No matching items",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (allMemories.isEmpty()) {
                                            "Type anything above and press Enter. Absolute Magin will auto-tag, organize, and extract reminders."
                                        } else {
                                            "Try clearing a filter or adjusting your search query."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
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
                                onToggleSubtask = { step -> onToggleSubtask(item, step) },
                                onStartTimer = { onStartFocusTimer(item) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(128.dp)) }
        }
    }
}

@Composable
private fun SummaryPill(
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        color = container,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, content.copy(alpha = 0.22f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}
