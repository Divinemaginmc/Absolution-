package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.RecallAiService
import com.example.data.LocalVaultStore
import com.example.data.RecallRepository
import com.example.data.SettingsRepository
import com.example.model.AccentPalette
import com.example.model.AlarmSoundPreference
import com.example.model.ActionPulseEvent
import com.example.model.AppSettings
import com.example.model.AppStartJingle
import com.example.model.AppThemeMode
import com.example.model.AssistantMessage
import com.example.model.BackdropMode
import com.example.model.FontScalePreset
import com.example.model.FontStylePreset
import com.example.model.HudTone
import com.example.model.MemoriesLayoutMode
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.MusicTrack
import com.example.model.ReminderFilter
import com.example.model.SearchEngineOption
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.SpaceCategory
import com.example.model.TaskTimerState
import com.example.model.TrendingSuggestion
import com.example.model.UserProfile
import com.example.model.YouTubePlaybackMode
import com.example.model.YouTubeStarBehavior
import com.example.model.YouTubeUtils
import com.example.util.AlarmSoundPlayer
import com.example.util.MaginMusicEngine
import com.example.util.NotificationHelper
import com.example.util.ReminderPreset
import com.example.util.TimeUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AssistantUiState {
    data object Idle : AssistantUiState
    data object Loading : AssistantUiState
    data class Streaming(val text: String) : AssistantUiState
    data class Error(val message: String) : AssistantUiState
}

data class WorkspaceFilters(
    val searchQuery: String = "",
    val selectedCategory: MemoryCategory? = null,
    val selectedStatus: MemoryStatus? = null,
    val selectedReminderFilter: ReminderFilter = ReminderFilter.ALL,
    val selectedSpaceName: String? = null
)

class RecallViewModel(
    private val repository: RecallRepository?,
    private val localVault: LocalVaultStore,
    private val aiService: RecallAiService,
    private val settingsRepository: SettingsRepository,
    val currentUserId: String,
    val currentDisplayName: String,
    val isGuestMode: Boolean
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AppSettings()
        )

    private val _filters = MutableStateFlow(WorkspaceFilters())
    val filters: StateFlow<WorkspaceFilters> = _filters.asStateFlow()

    private val _captureText = MutableStateFlow("")
    val captureText: StateFlow<String> = _captureText.asStateFlow()

    private val _aiAutoOrganizeEnabled = MutableStateFlow(true)
    val aiAutoOrganizeEnabled: StateFlow<Boolean> = _aiAutoOrganizeEnabled.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _pendingReminderMillis = MutableStateFlow<Long?>(null)
    val pendingReminderMillis: StateFlow<Long?> = _pendingReminderMillis.asStateFlow()

    private val _pendingSpace = MutableStateFlow<SharedList?>(null)
    val pendingSpace: StateFlow<SharedList?> = _pendingSpace.asStateFlow()

    private val _pendingPhotoUri = MutableStateFlow<String?>(null)
    val pendingPhotoUri: StateFlow<String?> = _pendingPhotoUri.asStateFlow()

    private val _pendingVideoUri = MutableStateFlow<String?>(null)
    val pendingVideoUri: StateFlow<String?> = _pendingVideoUri.asStateFlow()

    private val _pendingYouTubeUrl = MutableStateFlow<String?>(null)
    val pendingYouTubeUrl: StateFlow<String?> = _pendingYouTubeUrl.asStateFlow()

    private val _activeYouTubeUrl = MutableStateFlow<String?>(null)
    val activeYouTubeUrl: StateFlow<String?> = _activeYouTubeUrl.asStateFlow()

    private val _actionPulse = MutableStateFlow<ActionPulseEvent?>(null)
    val actionPulse: StateFlow<ActionPulseEvent?> = _actionPulse.asStateFlow()

    private val _isYouTubeLoadPending = MutableStateFlow(false)
    val isYouTubeLoadPending: StateFlow<Boolean> = _isYouTubeLoadPending.asStateFlow()

    val currentMusicTrack: StateFlow<MusicTrack> = MaginMusicEngine.currentTrackFlow
    val isMusicPlaying: StateFlow<Boolean> = MaginMusicEngine.isPlayingFlow

    private val _taskTimerState = MutableStateFlow(TaskTimerState())
    val taskTimerState: StateFlow<TaskTimerState> = _taskTimerState.asStateFlow()
    private var timerJob: Job? = null

    private val _briefingText = MutableStateFlow<String?>(null)
    val briefingText: StateFlow<String?> = _briefingText.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = if (isGuestMode || repository == null) {
        combine(
            settingsRepository.settingsFlow,
            localVault.savedVideosFlow
        ) { appSettings, saved ->
            UserProfile(
                id = currentUserId,
                userId = currentUserId,
                displayName = appSettings.guestDisplayName.ifBlank { currentDisplayName },
                avatarUri = appSettings.guestAvatarUri,
                savedVideos = saved,
                samplesSeeded = true,
                aiAutoOrganize = appSettings.aiAutoOrganize,
                alarmSound = appSettings.alarmSound.name
            )
        }
    } else {
        repository.observeUserProfile(currentUserId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = if (isGuestMode) {
            UserProfile(id = currentUserId, userId = currentUserId, displayName = currentDisplayName)
        } else null
    )

    val allUsers: StateFlow<List<UserProfile>> = if (isGuestMode || repository == null) {
        userProfile.map { listOfNotNull(it) }
    } else {
        repository.observeAllUsers()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _reorganizingMemoryId = MutableStateFlow<String?>(null)
    val reorganizingMemoryId: StateFlow<String?> = _reorganizingMemoryId.asStateFlow()

    private val _assistantMessages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    val assistantMessages: StateFlow<List<AssistantMessage>> = _assistantMessages.asStateFlow()

    private val _assistantState = MutableStateFlow<AssistantUiState>(AssistantUiState.Idle)
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    val activeAiModelLabel: StateFlow<String> = aiService.activeModelLabel

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> = (if (isGuestMode || repository == null) {
        localVault.memoriesFlow.map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
    } else {
        repository.observeMemories(currentUserId)
            .map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing memories", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load memories."))
            }
    }).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val sharedListsState: StateFlow<UiState<List<SharedList>>> = (if (isGuestMode || repository == null) {
        localVault.spacesFlow.map<List<SharedList>, UiState<List<SharedList>>> { UiState.Success(it) }
    } else {
        repository.observeSharedLists(currentUserId)
            .map<List<SharedList>, UiState<List<SharedList>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing shared lists", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load albums."))
            }
    }).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val trendingSuggestions: StateFlow<List<TrendingSuggestion>> = memoriesState
        .map { state ->
            val list = (state as? UiState.Success)?.data ?: emptyList()
            RecallAiService.generateTrendingSuggestions(list)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RecallAiService.generateTrendingSuggestions(emptyList())
        )

    val filteredMemories: StateFlow<List<MemoryItem>> = combine(
        memoriesState,
        _filters
    ) { state, activeFilters ->
        val all = (state as? UiState.Success)?.data ?: emptyList()
        val now = System.currentTimeMillis()
        val query = activeFilters.searchQuery.trim()
        all.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.content.contains(query, ignoreCase = true) ||
                item.tags.any { it.contains(query, ignoreCase = true) }

            val matchesCategory = activeFilters.selectedCategory == null ||
                item.categoryEnum == activeFilters.selectedCategory

            val matchesStatus = activeFilters.selectedStatus == null ||
                item.statusEnum == activeFilters.selectedStatus

            val matchesSpace = activeFilters.selectedSpaceName == null ||
                item.sharedListName == activeFilters.selectedSpaceName

            val matchesReminder = when (activeFilters.selectedReminderFilter) {
                ReminderFilter.ALL -> true
                ReminderFilter.OVERDUE -> item.isOverdue(now)
                ReminderFilter.UPCOMING -> item.isUpcoming(now)
                ReminderFilter.HAS_REMINDER -> item.reminderAtMillis != null
            }

            matchesQuery && matchesCategory && matchesStatus && matchesSpace && matchesReminder
        }.sortedWith(
            compareBy<MemoryItem>(
                { it.statusEnum == MemoryStatus.COMPLETED },
                { it.statusEnum == MemoryStatus.SNOOZED },
                { !it.isOverdue(now) },
                { it.reminderAtMillis ?: Long.MAX_VALUE }
            ).thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    init {
        if (!isGuestMode && repository != null) {
            viewModelScope.launch {
                repository.ensureUserProfileAndSeedSamples(
                    userId = currentUserId,
                    displayName = currentDisplayName
                ).onSuccess {
                    syncLocalVaultToCloudIfAny(repository)
                }.onFailure { err ->
                    _snackbarMessage.value = "Could not initialize profile: ${err.localizedMessage ?: "Unknown error"}"
                }
            }
        }
        viewModelScope.launch {
            settings.collect { appSettings ->
                _aiAutoOrganizeEnabled.value = appSettings.aiAutoOrganize
                _taskTimerState.value = _taskTimerState.value.copy(soundPreference = appSettings.alarmSound)
            }
        }
        viewModelScope.launch {
            memoriesState.collect { state ->
                if (state is UiState.Success) {
                    val result = aiService.generateBriefingText(state.data)
                    result.onSuccess { _briefingText.value = it }
                }
            }
        }
    }

    private suspend fun syncLocalVaultToCloudIfAny(repo: RecallRepository) {
        val (localMemories, localSpaces, localVideos) = localVault.snapshotAllForSync()
        if (localMemories.isEmpty() && localSpaces.isEmpty() && localVideos.isEmpty()) return

        var syncedCount = 0
        localSpaces.forEach { space ->
            repo.createSharedList(
                name = space.name,
                description = space.description,
                accent = space.accentEnum,
                category = space.categoryEnum
            )
        }
        localMemories.forEach { mem ->
            repo.createMemory(
                title = mem.title,
                content = mem.content,
                category = mem.categoryEnum,
                status = mem.statusEnum,
                actionableTask = mem.actionableTask,
                tags = mem.tags,
                subtasks = mem.subtasks,
                sharedListName = mem.sharedListName,
                reminderAtMillis = mem.reminderAtMillis,
                photoUri = mem.photoUri,
                videoUri = mem.videoUri,
                youtubeUrl = mem.youtubeUrl,
                aiOrganized = mem.aiOrganized,
                aiNote = mem.aiNote
            ).onSuccess { syncedCount++ }
        }
        if (localVideos.isNotEmpty()) {
            val currentCloud = userProfile.value?.savedVideos ?: emptyList()
            repo.updateUserProfile(
                userId = currentUserId,
                savedVideos = (localVideos + currentCloud).distinct().take(60)
            )
        }
        val guestName = settings.value.guestDisplayName
        val guestAvatar = settings.value.guestAvatarUri
        if (!guestAvatar.isNullOrBlank() || guestName != "Creator") {
            repo.updateUserProfile(
                userId = currentUserId,
                displayName = if (guestName != "Creator") guestName else null,
                avatarUri = guestAvatar
            )
        }
        localVault.clearAfterCloudSync()
        if (syncedCount > 0 || localVideos.isNotEmpty()) {
            _snackbarMessage.value = "Synced local vault ($syncedCount memories) to your Google Account"
        }
    }

    fun triggerActionPulse(titleAbove: String, messageBelow: String) {
        triggerMinorHud(titleAbove, messageBelow)
    }

    fun triggerMajorHud(
        titleAbove: String,
        messageBelow: String,
        tone: HudTone = HudTone.DEFAULT,
        holdUntilReady: Boolean = false
    ) {
        val singleEntry = com.example.ui.components.AbsoluteMaginCodex.selectSingleCodexForAction(titleAbove)
        _actionPulse.value = ActionPulseEvent(
            id = System.nanoTime(),
            titleAbove = titleAbove,
            messageBelow = messageBelow,
            isMajorTransition = true,
            codexEntries = listOf(singleEntry),
            tone = tone,
            holdUntilReady = holdUntilReady
        )
    }

    fun triggerMinorHud(
        titleAbove: String,
        messageBelow: String,
        tone: HudTone = HudTone.DEFAULT
    ) {
        val singleEntry = com.example.ui.components.AbsoluteMaginCodex.selectSingleCodexForAction(titleAbove)
        _actionPulse.value = ActionPulseEvent(
            id = System.nanoTime(),
            titleAbove = titleAbove,
            messageBelow = messageBelow,
            isMajorTransition = false,
            codexEntries = listOf(singleEntry),
            tone = tone,
            holdUntilReady = false
        )
    }

    fun startYouTubeTabTransition(messageBelow: String = "Loading YouTube studio") {
        _isYouTubeLoadPending.value = true
        triggerMajorHud(
            titleAbove = "Opening YouTube",
            messageBelow = messageBelow,
            tone = HudTone.YOUTUBE_RED,
            holdUntilReady = true
        )
    }

    fun markYouTubeLoadFinished() {
        _isYouTubeLoadPending.value = false
    }

    fun setHudDurationSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepository.setHudDurationSeconds(seconds) }
    }

    fun setMinorHudDurationSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepository.setMinorHudDurationSeconds(seconds) }
    }

    fun setMinorHudDismissable(dismissable: Boolean) {
        viewModelScope.launch { settingsRepository.setMinorHudDismissable(dismissable) }
    }

    fun clearActionPulse(id: Long) {
        if (_actionPulse.value?.id == id) {
            _actionPulse.value = null
        }
    }

    fun openYouTubeVideoInApp(url: String) {
        _activeYouTubeUrl.value = url
        startYouTubeTabTransition("Streaming memory in player")
    }

    fun clearActiveYouTubeUrl() {
        _activeYouTubeUrl.value = null
    }

    // --- Generated Music Studio & Boot Jingles ---
    fun selectAndPlayMusicTrack(track: MusicTrack) {
        viewModelScope.launch { settingsRepository.setSelectedMusicTrack(track) }
        if (track == MusicTrack.OFF) {
            MaginMusicEngine.stopTrack()
            triggerMinorHud("Music Paused", "Studio audio muted")
        } else {
            MaginMusicEngine.playTrack(track, viewModelScope, settings.value.musicVolume)
            triggerMinorHud("Music Track", track.displayName)
        }
    }

    fun toggleMusicPlayPause() {
        if (MaginMusicEngine.isPlayingFlow.value) {
            MaginMusicEngine.pauseOnBackground()
            _snackbarMessage.value = "Music paused"
        } else {
            val selected = settings.value.selectedMusicTrack
            val trackToPlay = if (selected == MusicTrack.OFF) MusicTrack.NEON_RAIN_LOFI else selected
            if (selected == MusicTrack.OFF) {
                viewModelScope.launch { settingsRepository.setSelectedMusicTrack(trackToPlay) }
            }
            MaginMusicEngine.playTrack(trackToPlay, viewModelScope, settings.value.musicVolume)
            _snackbarMessage.value = "Playing ${trackToPlay.displayName}"
        }
    }

    fun setAppStartJingle(jingle: AppStartJingle) {
        viewModelScope.launch { settingsRepository.setAppStartJingle(jingle) }
        MaginMusicEngine.playAppStartJingle(jingle, viewModelScope, settings.value.musicVolume)
        triggerMinorHud("Startup Sound", jingle.displayName)
    }

    fun previewAppStartJingle(jingle: AppStartJingle) {
        MaginMusicEngine.playAppStartJingle(jingle, viewModelScope, settings.value.musicVolume)
    }

    fun setAutoPlayMusicOnStart(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoPlayMusicOnStart(enabled) }
        triggerMinorHud("Auto-Play Music", if (enabled) "Plays on app start" else "Manual start")
    }

    fun setMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        MaginMusicEngine.setVolume(clamped)
        viewModelScope.launch { settingsRepository.setMusicVolume(clamped) }
    }

    // --- Transformative Settings Actions ---
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
        triggerActionPulse("Theme Shifted", mode.displayName)
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { settingsRepository.setAccentPalette(palette) }
        triggerActionPulse("Accent Charged", palette.displayName)
    }

    fun setBackdropMode(mode: BackdropMode) {
        viewModelScope.launch { settingsRepository.setBackdropMode(mode) }
        triggerActionPulse("Backdrop Applied", mode.displayName)
    }

    fun setCustomBackdropUri(uri: String?) {
        viewModelScope.launch { settingsRepository.setCustomBackdropUri(uri) }
        triggerActionPulse("Canvas Updated", "Custom backdrop selected")
    }

    fun setBackdropBlurDp(blurDp: Float) {
        viewModelScope.launch { settingsRepository.setBackdropBlurDp(blurDp) }
    }

    fun setBackdropDimAlpha(dimAlpha: Float) {
        viewModelScope.launch { settingsRepository.setBackdropDimAlpha(dimAlpha) }
    }

    fun setCardOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepository.setCardOpacity(opacity) }
    }

    fun setWatermarkEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWatermarkEnabled(enabled) }
        triggerActionPulse("Watermark", if (enabled) "Overlay Enabled" else "Overlay Hidden")
    }

    fun setWatermarkText(text: String) {
        viewModelScope.launch { settingsRepository.setWatermarkText(text) }
        triggerActionPulse("Watermark Set", text.trim().ifBlank { "ABSOLUTION" }.uppercase())
    }

    fun setWatermarkOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepository.setWatermarkOpacity(opacity) }
    }

    fun setFontScalePreset(preset: FontScalePreset) {
        viewModelScope.launch { settingsRepository.setFontScalePreset(preset) }
        triggerActionPulse("Text Scale", preset.displayName)
    }

    fun setFontStylePreset(preset: FontStylePreset) {
        viewModelScope.launch { settingsRepository.setFontStylePreset(preset) }
        triggerActionPulse("Font Shifted", preset.displayName)
    }

    fun cycleFontStylePreset() {
        val next = settings.value.fontStylePreset.next()
        setFontStylePreset(next)
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setReducedMotion(enabled) }
        triggerActionPulse("Motion Profile", if (enabled) "Reduced Motion" else "Smooth Motion")
    }

    fun setShowWelcomeOnLaunch(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowWelcomeOnLaunch(show) }
        triggerActionPulse("Launch Greeting", if (show) "Enabled" else "Disabled")
    }

    fun setShowWelcomeBanner(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowWelcomeBanner(show) }
    }

    fun replayManifesto() {
        viewModelScope.launch { settingsRepository.resetManifestoFor(currentUserId) }
    }

    fun markWalkthroughCompleted() {
        viewModelScope.launch { settingsRepository.markWalkthroughSeenFor(currentUserId) }
    }

    fun replayWalkthrough() {
        viewModelScope.launch { settingsRepository.resetWalkthroughFor(currentUserId) }
    }

    fun setMemoriesLayout(layout: MemoriesLayoutMode) {
        viewModelScope.launch { settingsRepository.setMemoriesLayout(layout) }
        triggerActionPulse("Memories View", layout.displayName)
    }

    fun setAiAutoOrganizeSetting(enabled: Boolean) {
        _aiAutoOrganizeEnabled.value = enabled
        viewModelScope.launch { settingsRepository.setAiAutoOrganize(enabled) }
        triggerActionPulse("Magin AI", if (enabled) "Auto-Organize Active" else "Manual Mode")
    }

    fun setAiTrendingSuggestions(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAiTrendingSuggestions(enabled) }
        triggerActionPulse("Ink Suggestions", if (enabled) "Suggestions On" else "Suggestions Off")
    }

    fun setAiProactiveReminders(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAiProactiveReminders(enabled) }
        triggerActionPulse("Proactive Recalls", if (enabled) "Active" else "Paused")
    }

    fun setSearchEngine(engine: SearchEngineOption) {
        viewModelScope.launch { settingsRepository.setSearchEngine(engine) }
        triggerActionPulse("Search Engine", engine.displayName)
    }

    fun setYouTubePlaybackMode(mode: YouTubePlaybackMode) {
        viewModelScope.launch { settingsRepository.setYouTubePlaybackMode(mode) }
        triggerActionPulse("YouTube Mode", mode.displayName)
    }

    fun setYouTubeStarBehavior(behavior: YouTubeStarBehavior) {
        viewModelScope.launch { settingsRepository.setYouTubeStarBehavior(behavior) }
        triggerActionPulse("Star ★ Behavior", behavior.displayName)
    }

    fun setAlarmSoundPreference(preference: AlarmSoundPreference) {
        _taskTimerState.value = _taskTimerState.value.copy(soundPreference = preference)
        viewModelScope.launch { settingsRepository.setAlarmSound(preference) }
        triggerActionPulse("Alarm Chime", preference.displayName)
    }

    fun updateDisplayName(newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            settingsRepository.updateGuestProfile(displayName = clean)
            if (isGuestMode || repository == null) {
                _snackbarMessage.value = "Display name updated"
            } else {
                repository.updateUserProfile(
                    userId = currentUserId,
                    displayName = clean
                ).onSuccess {
                    _snackbarMessage.value = "Display name updated"
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to update name: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun updateProfileAvatar(uri: String) {
        viewModelScope.launch {
            settingsRepository.updateGuestProfile(avatarUri = uri)
            if (isGuestMode || repository == null) {
                _snackbarMessage.value = "Profile picture updated"
            } else {
                repository.updateUserProfile(
                    userId = currentUserId,
                    avatarUri = uri
                ).onSuccess {
                    _snackbarMessage.value = "Profile picture updated"
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to update photo: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            if (isGuestMode || repository == null) {
                val count = localVault.clearAllMemories()
                _snackbarMessage.value = if (count > 0) "Cleared $count memories" else "Vault is already empty"
            } else {
                repository.clearAllUserMemories(currentUserId)
                    .onSuccess { count ->
                        _snackbarMessage.value = if (count > 0) "Cleared $count memories" else "Vault is already empty"
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = "Could not clear vault: ${err.localizedMessage ?: "Error"}"
                    }
            }
        }
    }

    // --- Capture & Add Tab Actions ---
    fun onCaptureTextChange(text: String) {
        _captureText.value = text
    }

    fun applyTrendingSuggestion(suggestion: TrendingSuggestion) {
        _captureText.value = "${suggestion.title}\n${suggestion.body}"
        _snackbarMessage.value = "Loaded AI suggestion — customize or save"
    }

    fun toggleAiAutoOrganize() {
        setAiAutoOrganizeSetting(!_aiAutoOrganizeEnabled.value)
    }

    fun setPendingPhotoUri(uri: String?) {
        _pendingPhotoUri.value = uri
        if (!uri.isNullOrBlank()) {
            _snackbarMessage.value = "Photo attached to Plus composer"
        }
    }

    fun setPendingVideoUri(uri: String?) {
        _pendingVideoUri.value = uri
        if (!uri.isNullOrBlank()) {
            _snackbarMessage.value = "Video attached to Plus composer"
        }
    }

    fun setPendingYouTubeUrl(url: String?) {
        _pendingYouTubeUrl.value = YouTubeUtils.normalizeStarTarget(url) ?: url?.trim()?.takeIf { it.isNotBlank() }
    }

    fun setPendingReminderPreset(preset: ReminderPreset?) {
        _pendingReminderMillis.value = preset?.let { TimeUtils.computePresetMillis(it) }
    }

    fun setPendingReminderMillis(millis: Long?) {
        _pendingReminderMillis.value = millis
    }

    fun setPendingSpace(space: SharedList?) {
        _pendingSpace.value = space
    }

    fun updateSearchQuery(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun selectCategoryFilter(category: MemoryCategory?) {
        _filters.value = _filters.value.copy(
            selectedCategory = if (_filters.value.selectedCategory == category) null else category
        )
    }

    fun selectStatusFilter(status: MemoryStatus?) {
        _filters.value = _filters.value.copy(
            selectedStatus = if (_filters.value.selectedStatus == status) null else status
        )
    }

    fun selectReminderFilter(filter: ReminderFilter) {
        _filters.value = _filters.value.copy(
            selectedReminderFilter = if (_filters.value.selectedReminderFilter == filter && filter != ReminderFilter.ALL) {
                ReminderFilter.ALL
            } else {
                filter
            }
        )
    }

    fun selectSpaceFilter(spaceName: String?) {
        _filters.value = _filters.value.copy(selectedSpaceName = spaceName)
    }

    fun clearAllFilters() {
        _filters.value = WorkspaceFilters()
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun previewLocalAiOrganization(rawText: String, hasPhoto: Boolean, youtubeUrl: String?) =
        RecallAiService.inferLocally(
            rawText = rawText,
            hasPhoto = hasPhoto,
            youtubeUrl = youtubeUrl
        )

    fun captureMemory(onSaved: (() -> Unit)? = null) {
        val raw = _captureText.value.trim()
        val attachedPhoto = _pendingPhotoUri.value
        val attachedVideo = _pendingVideoUri.value
        val attachedYoutube = _pendingYouTubeUrl.value ?: YouTubeUtils.findFirstYouTubeUrl(raw)
        if (raw.isBlank() && attachedPhoto == null && attachedVideo == null && attachedYoutube == null) return
        if (_isCapturing.value) return

        val manualReminder = _pendingReminderMillis.value
        val targetSpace = _pendingSpace.value
        val useAi = _aiAutoOrganizeEnabled.value

        viewModelScope.launch {
            _isCapturing.value = true
            try {
                var title = raw.lineSequence().firstOrNull()?.take(72)
                    ?: when {
                        attachedVideo != null -> "Saved Video Clip"
                        attachedPhoto != null -> "Saved Photo"
                        attachedYoutube != null -> "Saved YouTube Highlight"
                        else -> raw.take(72)
                    }
                var category = when {
                    attachedYoutube != null -> MemoryCategory.YOUTUBE
                    attachedPhoto != null || attachedVideo != null -> MemoryCategory.PHOTOS
                    manualReminder != null -> MemoryCategory.REMINDERS
                    else -> MemoryCategory.PERSONAL
                }
                var actionable = manualReminder != null
                var tags = if (attachedVideo != null) listOf("video") else emptyList()
                var reminderMillis = manualReminder
                var aiOrganized = false
                var aiNote: String? = null

                if (useAi) {
                    val aiResult = aiService.organizeMemory(
                        rawText = raw,
                        hasPhoto = attachedPhoto != null || attachedVideo != null,
                        youtubeUrl = attachedYoutube
                    )
                    aiResult.onSuccess { organized ->
                        title = if (raw.isBlank() && attachedVideo != null) "Saved Video Clip" else organized.title
                        category = when {
                            (attachedPhoto != null || attachedVideo != null) && organized.category == MemoryCategory.PERSONAL -> MemoryCategory.PHOTOS
                            attachedYoutube != null -> MemoryCategory.YOUTUBE
                            else -> organized.category
                        }
                        actionable = organized.actionableTask || manualReminder != null
                        tags = if (attachedVideo != null) (listOf("video") + organized.tags).distinct().take(4) else organized.tags
                        if (reminderMillis == null && organized.suggestedReminderMillis != null) {
                            reminderMillis = organized.suggestedReminderMillis
                        }
                        aiOrganized = true
                        aiNote = if (attachedVideo != null && raw.isBlank()) {
                            "Saved video clip to your Pinterest Memories vault."
                        } else {
                            organized.aiNote
                        }
                    }
                }

                val finalContent = raw.ifBlank {
                    when {
                        attachedVideo != null -> "Saved video memory"
                        attachedPhoto != null -> "Saved picture memory"
                        attachedYoutube != null -> "Saved YouTube memory: $attachedYoutube"
                        else -> title
                    }
                }

                val result = if (isGuestMode || repository == null) {
                    localVault.createMemory(
                        ownerId = currentUserId,
                        title = title,
                        content = finalContent,
                        category = category,
                        status = MemoryStatus.ACTIVE,
                        actionableTask = actionable,
                        tags = tags,
                        subtasks = emptyList(),
                        sharedListId = targetSpace?.id,
                        sharedListName = targetSpace?.name ?: "Personal",
                        reminderAtMillis = reminderMillis,
                        photoUri = attachedPhoto,
                        videoUri = attachedVideo,
                        youtubeUrl = attachedYoutube,
                        aiOrganized = aiOrganized,
                        aiNote = aiNote
                    )
                    Result.success("local")
                } else {
                    repository.createMemory(
                        title = title,
                        content = finalContent,
                        category = category,
                        status = MemoryStatus.ACTIVE,
                        actionableTask = actionable,
                        tags = tags,
                        subtasks = emptyList(),
                        sharedListId = targetSpace?.id,
                        sharedListName = targetSpace?.name ?: "Personal",
                        memberUids = targetSpace?.memberUids,
                        reminderAtMillis = reminderMillis,
                        photoUri = attachedPhoto,
                        videoUri = attachedVideo,
                        youtubeUrl = attachedYoutube,
                        aiOrganized = aiOrganized,
                        aiNote = aiNote
                    )
                }

                result.onSuccess {
                    _captureText.value = ""
                    _pendingPhotoUri.value = null
                    _pendingVideoUri.value = null
                    _pendingYouTubeUrl.value = null
                    _pendingReminderMillis.value = null
                    _snackbarMessage.value = if (aiOrganized) "Saved under ${category.displayName}" else "Saved to Memories"
                    onSaved?.invoke()
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to save: ${err.localizedMessage ?: "Error"}"
                }
            } finally {
                _isCapturing.value = false
            }
        }
    }

    /**
     * Stars the currently viewed YouTube video OR channel URL, saving to Memories and/or Favorites
     * based on settings.youtubeStarBehavior (all 3 options supported & switchable).
     */
    fun starYouTubeItem(
        url: String,
        pageTitle: String? = null,
        note: String = "",
        saveToMemories: Boolean = true,
        saveToFavorites: Boolean = settings.value.youtubeStarBehavior == YouTubeStarBehavior.SAVE_MEMORY_AND_FAVORITES
    ) {
        val normalized = YouTubeUtils.normalizeStarTarget(url) ?: return
        val isChannel = YouTubeUtils.isYouTubeChannelUrl(normalized)
        val cleanPageTitle = pageTitle
            ?.replace(" - YouTube", "", ignoreCase = true)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("YouTube", ignoreCase = true) }
        val fallbackTitle = when {
            cleanPageTitle != null -> cleanPageTitle
            isChannel -> "YouTube Channel · ${YouTubeUtils.extractChannelDisplayLabel(normalized) ?: "Creator"}"
            else -> YouTubeUtils.extractVideoId(normalized)?.let { "YouTube Video · $it" } ?: "YouTube Memory"
        }

        viewModelScope.launch {
            if (saveToMemories) {
                val contentText = note.trim().ifBlank {
                    if (isChannel) {
                        "Starred YouTube channel ($normalized) from YouTube tab"
                    } else {
                        "Starred YouTube video ($normalized) from YouTube tab"
                    }
                }
                val tags = buildList {
                    add("youtube")
                    if (isChannel) add("channel") else add("video")
                }
                val memResult = if (isGuestMode || repository == null) {
                    localVault.createMemory(
                        ownerId = currentUserId,
                        title = fallbackTitle.take(140),
                        content = contentText,
                        category = MemoryCategory.YOUTUBE,
                        status = MemoryStatus.ACTIVE,
                        actionableTask = false,
                        tags = tags,
                        subtasks = emptyList(),
                        sharedListId = null,
                        sharedListName = "Personal",
                        reminderAtMillis = null,
                        photoUri = null,
                        youtubeUrl = normalized,
                        aiOrganized = true,
                        aiNote = if (isChannel) {
                            "Channel starred in YouTube browser — tap to revisit creator anytime."
                        } else {
                            "Video starred in YouTube browser — add a recall reminder anytime."
                        }
                    )
                    Result.success("local")
                } else {
                    repository.createMemory(
                        title = fallbackTitle.take(140),
                        content = contentText,
                        category = MemoryCategory.YOUTUBE,
                        status = MemoryStatus.ACTIVE,
                        actionableTask = false,
                        tags = tags,
                        youtubeUrl = normalized,
                        aiOrganized = true,
                        aiNote = if (isChannel) {
                            "Channel starred in YouTube browser — tap to revisit creator anytime."
                        } else {
                            "Video starred in YouTube browser — add a recall reminder anytime."
                        }
                    )
                }
                memResult.onFailure { err ->
                    _snackbarMessage.value = "Could not star to Memories: ${err.localizedMessage ?: "Error"}"
                }
            }

            if (saveToFavorites) {
                val current = userProfile.value?.savedVideos ?: emptyList()
                val videoId = YouTubeUtils.extractVideoId(normalized)
                val alreadySaved = current.any { existing ->
                    existing.equals(normalized, ignoreCase = true) ||
                        (videoId != null && YouTubeUtils.extractVideoId(existing) == videoId)
                }
                if (!alreadySaved) {
                    val updated = (listOf(normalized) + current).distinct().take(60)
                    if (isGuestMode || repository == null) {
                        localVault.setSavedVideos(updated)
                    } else {
                        repository.updateUserProfile(
                            userId = currentUserId,
                            savedVideos = updated
                        )
                    }
                }
            }

            _snackbarMessage.value = when {
                isChannel && saveToFavorites -> "Channel starred & archived"
                isChannel -> "Channel starred to Memories"
                saveToFavorites -> "Video & Favorites saved"
                else -> "Saved to Memories"
            }
        }
    }

    fun removeSavedVideo(url: String) {
        val current = userProfile.value?.savedVideos ?: emptyList()
        viewModelScope.launch {
            val updated = current - url
            if (isGuestMode || repository == null) {
                localVault.setSavedVideos(updated)
                _snackbarMessage.value = "Removed from Starred YouTube"
            } else {
                repository.updateUserProfile(
                    userId = currentUserId,
                    savedVideos = updated
                ).onSuccess {
                    _snackbarMessage.value = "Removed from Starred YouTube"
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to remove item: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun reorganizeWithAi(memory: MemoryItem) {
        if (_reorganizingMemoryId.value != null) return
        viewModelScope.launch {
            _reorganizingMemoryId.value = memory.id
            try {
                val aiResult = aiService.organizeMemory(
                    rawText = memory.content,
                    hasPhoto = !memory.photoUri.isNullOrBlank(),
                    youtubeUrl = memory.youtubeUrl
                )
                aiResult.onSuccess { organized ->
                    val nextReminder = memory.reminderAtMillis ?: organized.suggestedReminderMillis
                    val updated = memory.copy(
                        title = organized.title,
                        category = organized.category.name,
                        actionableTask = organized.actionableTask,
                        tags = if (organized.tags.isNotEmpty()) organized.tags else memory.tags,
                        reminderAtMillis = nextReminder,
                        aiOrganized = true,
                        aiNote = organized.aiNote
                    )
                    if (isGuestMode || repository == null) {
                        localVault.updateMemory(updated)
                        _snackbarMessage.value = "Local AI updated under ${organized.category.displayName}"
                    } else {
                        repository.updateMemory(
                            memory = memory,
                            title = organized.title,
                            category = organized.category,
                            actionableTask = organized.actionableTask,
                            tags = if (organized.tags.isNotEmpty()) organized.tags else memory.tags,
                            reminderAtMillis = nextReminder,
                            aiOrganized = true,
                            aiNote = organized.aiNote
                        ).onSuccess {
                            _snackbarMessage.value = "Gemini AI updated under ${organized.category.displayName}"
                        }.onFailure { err ->
                            _snackbarMessage.value = "Update failed: ${err.localizedMessage ?: "Error"}"
                        }
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = "Gemini AI failed: ${err.localizedMessage ?: "Check connection"}"
                }
            } finally {
                _reorganizingMemoryId.value = null
            }
        }
    }

    fun setStatus(memory: MemoryItem, status: MemoryStatus, snoozeUntilMillis: Long? = null) {
        viewModelScope.launch {
            val resolvedSnooze = when (status) {
                MemoryStatus.SNOOZED -> snoozeUntilMillis ?: TimeUtils.computePresetMillis(ReminderPreset.TOMORROW_MORNING)
                else -> null
            }
            val resolvedReminder = if (status == MemoryStatus.SNOOZED && resolvedSnooze != null) {
                resolvedSnooze
            } else {
                memory.reminderAtMillis
            }
            if (isGuestMode || repository == null) {
                localVault.updateMemory(
                    memory.copy(
                        status = status.name,
                        reminderAtMillis = resolvedReminder,
                        snoozedUntilMillis = resolvedSnooze
                    )
                )
            } else {
                repository.updateMemory(
                    memory = memory,
                    status = status,
                    reminderAtMillis = resolvedReminder,
                    snoozedUntilMillis = resolvedSnooze
                ).onFailure { err ->
                    _snackbarMessage.value = "Failed to update status: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun toggleCompleted(memory: MemoryItem) {
        val next = if (memory.statusEnum == MemoryStatus.COMPLETED) {
            MemoryStatus.ACTIVE
        } else {
            MemoryStatus.COMPLETED
        }
        setStatus(memory, next)
    }

    fun updateReminder(memory: MemoryItem, reminderMillis: Long?) {
        viewModelScope.launch {
            val nextStatus = if (reminderMillis != null && memory.statusEnum == MemoryStatus.SNOOZED) {
                MemoryStatus.ACTIVE
            } else {
                memory.statusEnum
            }
            val nextSnooze = if (nextStatus == MemoryStatus.ACTIVE) null else memory.snoozedUntilMillis
            if (isGuestMode || repository == null) {
                localVault.updateMemory(
                    memory.copy(
                        status = nextStatus.name,
                        reminderAtMillis = reminderMillis,
                        snoozedUntilMillis = nextSnooze
                    )
                )
                _snackbarMessage.value = if (reminderMillis != null) {
                    "Self-reminder set for ${TimeUtils.formatReminderRelative(reminderMillis)}"
                } else {
                    "Reminder cleared"
                }
            } else {
                repository.updateMemory(
                    memory = memory,
                    status = nextStatus,
                    reminderAtMillis = reminderMillis,
                    snoozedUntilMillis = nextSnooze
                ).onSuccess {
                    _snackbarMessage.value = if (reminderMillis != null) {
                        "Self-reminder set for ${TimeUtils.formatReminderRelative(reminderMillis)}"
                    } else {
                        "Reminder cleared"
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to update reminder: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun updateMemoryFull(
        memory: MemoryItem,
        title: String,
        content: String,
        category: MemoryCategory,
        status: MemoryStatus,
        actionableTask: Boolean,
        tags: List<String>,
        subtasks: List<String>,
        space: SharedList?,
        reminderMillis: Long?
    ) {
        viewModelScope.launch {
            val resolvedSnooze = if (status == MemoryStatus.SNOOZED) {
                memory.snoozedUntilMillis ?: TimeUtils.computePresetMillis(ReminderPreset.TOMORROW_MORNING)
            } else null

            if (isGuestMode || repository == null) {
                localVault.updateMemory(
                    memory.copy(
                        title = title,
                        content = content,
                        category = category.name,
                        status = status.name,
                        actionableTask = actionableTask,
                        tags = tags,
                        subtasks = subtasks,
                        sharedListId = space?.id ?: memory.sharedListId,
                        sharedListName = space?.name ?: memory.sharedListName,
                        reminderAtMillis = reminderMillis,
                        snoozedUntilMillis = resolvedSnooze
                    )
                )
                _snackbarMessage.value = "Memory updated"
            } else {
                repository.updateMemory(
                    memory = memory,
                    title = title,
                    content = content,
                    category = category,
                    status = status,
                    actionableTask = actionableTask,
                    tags = tags,
                    subtasks = subtasks,
                    sharedListId = space?.id ?: memory.sharedListId,
                    sharedListName = space?.name ?: memory.sharedListName,
                    reminderAtMillis = reminderMillis,
                    snoozedUntilMillis = resolvedSnooze
                ).onSuccess {
                    _snackbarMessage.value = "Memory updated"
                }.onFailure { err ->
                    _snackbarMessage.value = "Could not save changes: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            if (isGuestMode || repository == null) {
                localVault.deleteMemory(memoryId)
                _snackbarMessage.value = "Memory deleted"
            } else {
                repository.deleteMemory(memoryId).onSuccess {
                    _snackbarMessage.value = "Memory deleted"
                }.onFailure { err ->
                    _snackbarMessage.value = "Delete failed: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun addCollaboratorToMemory(memory: MemoryItem, collaboratorUid: String) {
        if (isGuestMode || repository == null) {
            _snackbarMessage.value = "Sign in with Google in Account to share memories"
            return
        }
        val clean = collaboratorUid.trim()
        if (clean.isBlank()) {
            _snackbarMessage.value = "Enter a valid User ID"
            return
        }
        viewModelScope.launch {
            val updatedMembers = (memory.memberUids + clean).distinct().take(10)
            repository.updateMemory(memory = memory, memberUids = updatedMembers)
                .onSuccess {
                    _snackbarMessage.value = "Collaborator added"
                }.onFailure { err ->
                    _snackbarMessage.value = "Could not add collaborator: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun removeCollaboratorFromMemory(memory: MemoryItem, collaboratorUid: String) {
        if (isGuestMode || repository == null) return
        if (collaboratorUid == memory.ownerId) return
        viewModelScope.launch {
            val updatedMembers = memory.memberUids.filterNot { it == collaboratorUid }
            repository.updateMemory(memory = memory, memberUids = updatedMembers)
                .onSuccess {
                    _snackbarMessage.value = "Collaborator removed"
                }.onFailure { err ->
                    _snackbarMessage.value = "Could not remove collaborator: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun createSharedList(
        name: String,
        description: String,
        accent: SpaceAccent,
        category: SpaceCategory = SpaceCategory.PERSONAL,
        collaboratorUid: String?
    ) {
        viewModelScope.launch {
            if (isGuestMode || repository == null) {
                localVault.createSpace(currentUserId, name, description, accent, category)
                _snackbarMessage.value = "Created album \"$name\""
            } else {
                repository.createSharedList(name, description, accent, category, collaboratorUid)
                    .onSuccess {
                        _snackbarMessage.value = "Created album \"$name\""
                    }.onFailure { err ->
                        _snackbarMessage.value = "Failed to create album: ${err.localizedMessage ?: "Error"}"
                    }
            }
        }
    }

    // --- Reminder Alarm / Focus Timer Actions ---
    fun startTaskTimer(
        taskId: String?,
        taskTitle: String,
        durationSeconds: Int = 25 * 60,
        context: Context
    ) {
        timerJob?.cancel()
        AlarmSoundPlayer.stopAlarm(context)
        _taskTimerState.value = TaskTimerState(
            taskId = taskId,
            taskTitle = taskTitle.ifBlank { "Memory Recall" },
            totalDurationSeconds = durationSeconds,
            remainingSeconds = durationSeconds,
            isRunning = true,
            isRinging = false,
            soundPreference = settings.value.alarmSound
        )
        runTimerTicker(context)
    }

    fun pauseTaskTimer() {
        timerJob?.cancel()
        _taskTimerState.value = _taskTimerState.value.copy(isRunning = false)
    }

    fun resumeTaskTimer(context: Context) {
        if (_taskTimerState.value.remainingSeconds > 0) {
            _taskTimerState.value = _taskTimerState.value.copy(isRunning = true)
            runTimerTicker(context)
        }
    }

    fun resetTaskTimer(context: Context, newDurationSeconds: Int? = null) {
        timerJob?.cancel()
        AlarmSoundPlayer.stopAlarm(context)
        val duration = newDurationSeconds ?: _taskTimerState.value.totalDurationSeconds
        _taskTimerState.value = _taskTimerState.value.copy(
            totalDurationSeconds = duration,
            remainingSeconds = duration,
            isRunning = false,
            isRinging = false
        )
    }

    fun previewAlarmSound(context: Context, preference: AlarmSoundPreference) {
        AlarmSoundPlayer.previewSound(context, preference, viewModelScope)
    }

    fun dismissAlarm(context: Context) {
        AlarmSoundPlayer.stopAlarm(context)
        _taskTimerState.value = _taskTimerState.value.copy(isRinging = false, isRunning = false)
    }

    fun extendTimer5Minutes(context: Context) {
        AlarmSoundPlayer.stopAlarm(context)
        _taskTimerState.value = _taskTimerState.value.copy(
            totalDurationSeconds = 5 * 60,
            remainingSeconds = 5 * 60,
            isRunning = true,
            isRinging = false
        )
        runTimerTicker(context)
    }

    private fun runTimerTicker(context: Context) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_taskTimerState.value.remainingSeconds > 0 && _taskTimerState.value.isRunning) {
                delay(1000L)
                val next = _taskTimerState.value.remainingSeconds - 1
                if (next <= 0) {
                    _taskTimerState.value = _taskTimerState.value.copy(
                        remainingSeconds = 0,
                        isRunning = false,
                        isRinging = true
                    )
                    AlarmSoundPlayer.playAlarm(
                        context = context.applicationContext,
                        preference = _taskTimerState.value.soundPreference,
                        loop = true,
                        scope = viewModelScope
                    )
                    NotificationHelper.showTimerCompleteNotification(
                        context = context.applicationContext,
                        taskTitle = _taskTimerState.value.taskTitle
                    )
                    break
                } else {
                    _taskTimerState.value = _taskTimerState.value.copy(remainingSeconds = next)
                }
            }
        }
    }

    fun refreshBriefing() {
        val currentMemories = (memoriesState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            val result = aiService.generateBriefingText(currentMemories)
            result.onSuccess { _briefingText.value = it }
        }
    }

    fun saveImageDiscoveryMemory(
        imageUrl: String,
        query: String,
        onSaved: (() -> Unit)? = null
    ) {
        val cleanUrl = imageUrl.trim()
        if (cleanUrl.isBlank()) return
        val cleanQuery = query.trim().ifBlank { "Google Image Discovery" }
        val title = cleanQuery.replaceFirstChar { it.uppercase() }.take(76)
        val content = "Saved image from Google Search: $cleanQuery"
        val queryTags = cleanQuery.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .take(2)
        val tags = (listOf("google", "image") + queryTags).distinct()

        viewModelScope.launch {
            val result = if (isGuestMode || repository == null) {
                localVault.createMemory(
                    ownerId = currentUserId,
                    title = title,
                    content = content,
                    category = MemoryCategory.PHOTOS,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = false,
                    tags = tags,
                    subtasks = emptyList(),
                    sharedListId = null,
                    sharedListName = "Personal",
                    reminderAtMillis = null,
                    photoUri = cleanUrl,
                    youtubeUrl = null,
                    aiOrganized = true,
                    aiNote = "Saved from full-screen Google Image Search."
                )
                Result.success("local")
            } else {
                repository.createMemory(
                    title = title,
                    content = content,
                    category = MemoryCategory.PHOTOS,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = false,
                    tags = tags,
                    subtasks = emptyList(),
                    sharedListId = null,
                    sharedListName = "Personal",
                    reminderAtMillis = null,
                    photoUri = cleanUrl,
                    youtubeUrl = null,
                    aiOrganized = true,
                    aiNote = "Saved from full-screen Google Image Search."
                )
            }

            result.onSuccess {
                _snackbarMessage.value = "Image saved to Memories"
                onSaved?.invoke()
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save image: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun askAssistant(
        question: String,
        attachedImageUri: String? = null,
        context: Context? = null
    ) {
        val trimmed = question.trim()
        if (trimmed.isBlank() && attachedImageUri.isNullOrBlank()) return
        val effectiveQuestion = trimmed.ifBlank { "Analyze this attached image and describe what is important." }
        if (_assistantState.value is AssistantUiState.Loading || _assistantState.value is AssistantUiState.Streaming) {
            return
        }

        val currentMemories = (memoriesState.value as? UiState.Success)?.data ?: emptyList()
        val historySnapshot = _assistantMessages.value
        val userDisplay = if (!attachedImageUri.isNullOrBlank()) {
            "[Photo attached] $effectiveQuestion"
        } else {
            effectiveQuestion
        }
        val userMsg = AssistantMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = userDisplay
        )
        _assistantMessages.value = historySnapshot + userMsg

        val conversationalAuto = if (attachedImageUri.isNullOrBlank()) {
            RecallAiService.parseConversationalTimeReply(effectiveQuestion, historySnapshot)
        } else null

        viewModelScope.launch {
            _assistantState.value = AssistantUiState.Loading
            try {
                if (conversationalAuto != null) {
                    val saveResult = if (isGuestMode || repository == null) {
                        val id = localVault.createMemory(
                            ownerId = currentUserId,
                            title = conversationalAuto.title,
                            content = conversationalAuto.content,
                            category = conversationalAuto.category,
                            status = MemoryStatus.ACTIVE,
                            actionableTask = true,
                            tags = conversationalAuto.tags,
                            subtasks = emptyList(),
                            sharedListId = null,
                            sharedListName = "Personal",
                            reminderAtMillis = conversationalAuto.reminderAtMillis,
                            photoUri = null,
                            videoUri = null,
                            youtubeUrl = null,
                            aiOrganized = true,
                            aiNote = "Automatically remembered & scheduled by Magin AI."
                        )
                        Result.success(id)
                    } else {
                        repository.createMemory(
                            title = conversationalAuto.title,
                            content = conversationalAuto.content,
                            category = conversationalAuto.category,
                            status = MemoryStatus.ACTIVE,
                            actionableTask = true,
                            tags = conversationalAuto.tags,
                            subtasks = emptyList(),
                            sharedListId = null,
                            sharedListName = "Personal",
                            reminderAtMillis = conversationalAuto.reminderAtMillis,
                            aiOrganized = true,
                            aiNote = "Automatically remembered & scheduled by Magin AI."
                        )
                    }

                    val createdId = saveResult.getOrNull()
                    if (createdId != null) {
                        _assistantMessages.value = _assistantMessages.value + AssistantMessage(
                            id = UUID.randomUUID().toString(),
                            isUser = false,
                            text = "Done! I've automatically saved \"${conversationalAuto.title}\" to your Memories (${conversationalAuto.reminderLabel}) and labeled it AI · Automatic.",
                            suggestedQuery = null,
                            autoSavedMemoryId = createdId,
                            autoSavedTitle = conversationalAuto.title,
                            autoSavedReminderLabel = conversationalAuto.reminderLabel
                        )
                        _assistantState.value = AssistantUiState.Idle
                        return@launch
                    }
                }

                var finalAnswer = ""
                var finalImages: List<String> = emptyList()
                aiService.streamAssistantSmart(
                    question = effectiveQuestion,
                    memories = currentMemories,
                    recentHistory = historySnapshot,
                    attachedImageUri = attachedImageUri,
                    context = context?.applicationContext
                ).collect { chunk ->
                    if (chunk.isFinal) {
                        finalAnswer = chunk.partialText
                        finalImages = chunk.imageThumbnails
                    } else if (chunk.partialText.isNotBlank()) {
                        _assistantState.value = AssistantUiState.Streaming(chunk.partialText)
                    }
                }

                if (finalAnswer.isNotBlank()) {
                    _assistantMessages.value = _assistantMessages.value + AssistantMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = finalAnswer,
                        suggestedQuery = effectiveQuestion,
                        imageThumbnails = finalImages
                    )
                    _assistantState.value = AssistantUiState.Idle
                } else {
                    _assistantState.value = AssistantUiState.Error("Magin AI returned an empty response.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI assistant error", e)
                _assistantState.value = AssistantUiState.Error(
                    e.localizedMessage ?: "Unable to reach Magin AI right now."
                )
            }
        }
    }

    fun undoAutoSavedMemory(memoryId: String, messageId: String) {
        viewModelScope.launch {
            val result = if (isGuestMode || repository == null) {
                localVault.deleteMemory(memoryId)
                Result.success(Unit)
            } else {
                repository.deleteMemory(memoryId)
            }
            result.onSuccess {
                _assistantMessages.value = _assistantMessages.value.map { msg ->
                    if (msg.id == messageId) msg.copy(autoSaveUndone = true) else msg
                }
                _snackbarMessage.value = "Undid automatic AI memory"
            }.onFailure { err ->
                _snackbarMessage.value = "Could not undo: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun saveAssistantIdeaAsMemory(ideaText: String) {
        val clean = ideaText.trim()
        if (clean.isBlank()) return
        val organized = RecallAiService.inferLocally(clean)
        val tags = (listOf("ai", "automatic") + organized.tags).distinct().take(6)
        viewModelScope.launch {
            val result = if (isGuestMode || repository == null) {
                localVault.createMemory(
                    ownerId = currentUserId,
                    title = organized.title,
                    content = clean,
                    category = organized.category,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = organized.actionableTask,
                    tags = tags,
                    subtasks = emptyList(),
                    sharedListId = null,
                    sharedListName = "Personal",
                    reminderAtMillis = organized.suggestedReminderMillis,
                    photoUri = null,
                    videoUri = null,
                    youtubeUrl = null,
                    aiOrganized = true,
                    aiNote = "Saved directly from Magin AI assistant."
                )
                Result.success("local")
            } else {
                repository.createMemory(
                    title = organized.title,
                    content = clean,
                    category = organized.category,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = organized.actionableTask,
                    tags = tags,
                    subtasks = emptyList(),
                    sharedListId = null,
                    sharedListName = "Personal",
                    reminderAtMillis = organized.suggestedReminderMillis,
                    aiOrganized = true,
                    aiNote = "Saved directly from Magin AI assistant."
                )
            }
            result.onSuccess {
                _snackbarMessage.value = "Saved AI idea to Memories"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save idea: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun clearAssistantError() {
        if (_assistantState.value is AssistantUiState.Error) {
            _assistantState.value = AssistantUiState.Idle
        }
    }

    fun resetAssistantChat() {
        _assistantMessages.value = emptyList()
        _assistantState.value = AssistantUiState.Idle
    }

    private companion object {
        const val TAG = "RecallVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
