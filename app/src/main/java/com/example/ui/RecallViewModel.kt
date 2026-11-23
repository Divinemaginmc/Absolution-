package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.RecallAiService
import com.example.data.RecallRepository
import com.example.data.SettingsRepository
import com.example.model.AlarmSoundPreference
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.AssistantMessage
import com.example.model.MemoriesLayoutMode
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.ReminderFilter
import com.example.model.SearchEngineOption
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.SpaceCategory
import com.example.model.TaskTimerState
import com.example.model.UserProfile
import com.example.model.YouTubePlaybackMode
import com.example.model.YouTubeUtils
import com.example.util.AlarmSoundPlayer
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

sealed interface SemanticSearchState {
    data object Idle : SemanticSearchState
    data object Loading : SemanticSearchState
    data class Results(val hits: List<Pair<MemoryItem, String>>) : SemanticSearchState
    data class Error(val message: String) : SemanticSearchState
}

data class WorkspaceFilters(
    val searchQuery: String = "",
    val selectedCategory: MemoryCategory? = null,
    val selectedStatus: MemoryStatus? = null,
    val selectedReminderFilter: ReminderFilter = ReminderFilter.ALL,
    val selectedSpaceName: String? = null
)

class RecallViewModel(
    private val repository: RecallRepository,
    private val aiService: RecallAiService,
    private val settingsRepository: SettingsRepository,
    val currentUserId: String,
    val currentDisplayName: String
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

    private val _pendingYouTubeUrl = MutableStateFlow<String?>(null)
    val pendingYouTubeUrl: StateFlow<String?> = _pendingYouTubeUrl.asStateFlow()

    private val _taskTimerState = MutableStateFlow(TaskTimerState())
    val taskTimerState: StateFlow<TaskTimerState> = _taskTimerState.asStateFlow()
    private var timerJob: Job? = null

    private val _briefingText = MutableStateFlow<String?>(null)
    val briefingText: StateFlow<String?> = _briefingText.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val allUsers: StateFlow<List<UserProfile>> = repository.observeAllUsers()
        .stateIn(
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

    private val _semanticSearchState = MutableStateFlow<SemanticSearchState>(SemanticSearchState.Idle)
    val semanticSearchState: StateFlow<SemanticSearchState> = _semanticSearchState.asStateFlow()

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> = repository.observeMemories(currentUserId)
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
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val sharedListsState: StateFlow<UiState<List<SharedList>>> = repository.observeSharedLists(currentUserId)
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
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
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
        viewModelScope.launch {
            repository.ensureUserProfileAndSeedSamples(
                userId = currentUserId,
                displayName = currentDisplayName
            ).onFailure { err ->
                _snackbarMessage.value = "Could not initialize profile: ${err.localizedMessage ?: "Unknown error"}"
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

    // --- Settings Actions ---
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setReducedMotion(enabled) }
    }

    fun setMemoriesLayout(layout: MemoriesLayoutMode) {
        viewModelScope.launch { settingsRepository.setMemoriesLayout(layout) }
    }

    fun setAiAutoOrganizeSetting(enabled: Boolean) {
        _aiAutoOrganizeEnabled.value = enabled
        viewModelScope.launch { settingsRepository.setAiAutoOrganize(enabled) }
    }

    fun setAiProactiveReminders(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAiProactiveReminders(enabled) }
    }

    fun setSearchEngine(engine: SearchEngineOption) {
        viewModelScope.launch { settingsRepository.setSearchEngine(engine) }
    }

    fun setYouTubePlaybackMode(mode: YouTubePlaybackMode) {
        viewModelScope.launch { settingsRepository.setYouTubePlaybackMode(mode) }
    }

    fun setAlarmSoundPreference(preference: AlarmSoundPreference) {
        _taskTimerState.value = _taskTimerState.value.copy(soundPreference = preference)
        viewModelScope.launch { settingsRepository.setAlarmSound(preference) }
    }

    fun updateDisplayName(newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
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

    fun clearAllMemories() {
        viewModelScope.launch {
            repository.clearAllUserMemories(currentUserId)
                .onSuccess { count ->
                    _snackbarMessage.value = if (count > 0) "Cleared $count memories" else "Vault is already empty"
                }
                .onFailure { err ->
                    _snackbarMessage.value = "Could not clear vault: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    // --- Capture & Add Tab Actions ---
    fun onCaptureTextChange(text: String) {
        _captureText.value = text
    }

    fun toggleAiAutoOrganize() {
        setAiAutoOrganizeSetting(!_aiAutoOrganizeEnabled.value)
    }

    fun setPendingPhotoUri(uri: String?) {
        _pendingPhotoUri.value = uri
    }

    fun setPendingYouTubeUrl(url: String?) {
        _pendingYouTubeUrl.value = YouTubeUtils.normalizeVideoUrl(url) ?: url?.trim()?.takeIf { it.isNotBlank() }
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
        val attachedYoutube = _pendingYouTubeUrl.value ?: YouTubeUtils.findFirstYouTubeUrl(raw)
        if (raw.isBlank() && attachedPhoto == null && attachedYoutube == null) return
        if (_isCapturing.value) return

        val manualReminder = _pendingReminderMillis.value
        val targetSpace = _pendingSpace.value
        val useAi = _aiAutoOrganizeEnabled.value

        viewModelScope.launch {
            _isCapturing.value = true
            try {
                var title = raw.lineSequence().firstOrNull()?.take(72)
                    ?: when {
                        attachedPhoto != null -> "Saved Photo"
                        attachedYoutube != null -> "Saved YouTube Video"
                        else -> raw.take(72)
                    }
                var category = when {
                    attachedYoutube != null -> MemoryCategory.YOUTUBE
                    attachedPhoto != null -> MemoryCategory.PHOTOS
                    manualReminder != null -> MemoryCategory.REMINDERS
                    else -> MemoryCategory.PERSONAL
                }
                var actionable = manualReminder != null
                var tags = emptyList<String>()
                var reminderMillis = manualReminder
                var aiOrganized = false
                var aiNote: String? = null

                if (useAi) {
                    val aiResult = aiService.organizeMemory(
                        rawText = raw,
                        hasPhoto = attachedPhoto != null,
                        youtubeUrl = attachedYoutube
                    )
                    aiResult.onSuccess { organized ->
                        title = organized.title
                        category = when {
                            attachedPhoto != null && organized.category == MemoryCategory.PERSONAL -> MemoryCategory.PHOTOS
                            attachedYoutube != null -> MemoryCategory.YOUTUBE
                            else -> organized.category
                        }
                        actionable = organized.actionableTask || manualReminder != null
                        tags = organized.tags
                        if (reminderMillis == null && organized.suggestedReminderMillis != null) {
                            reminderMillis = organized.suggestedReminderMillis
                        }
                        aiOrganized = true
                        aiNote = organized.aiNote
                    }
                }

                val finalContent = raw.ifBlank {
                    when {
                        attachedPhoto != null -> "Saved picture memory"
                        attachedYoutube != null -> "Saved YouTube video: $attachedYoutube"
                        else -> title
                    }
                }
                val createResult = repository.createMemory(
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
                    youtubeUrl = attachedYoutube,
                    aiOrganized = aiOrganized,
                    aiNote = aiNote
                )

                createResult.onSuccess {
                    _captureText.value = ""
                    _pendingPhotoUri.value = null
                    _pendingYouTubeUrl.value = null
                    _pendingReminderMillis.value = null
                    _snackbarMessage.value = if (aiOrganized) {
                        "Saved & organized under ${category.displayName}"
                    } else {
                        "Memory saved"
                    }
                    onSaved?.invoke()
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to save: ${err.localizedMessage ?: "Firestore error"}"
                }
            } finally {
                _isCapturing.value = false
            }
        }
    }

    fun saveYouTubeNoteToMemories(videoUrl: String, note: String, reminderMillis: Long? = null) {
        val normalized = YouTubeUtils.normalizeVideoUrl(videoUrl) ?: videoUrl.trim()
        if (normalized.isBlank()) return
        viewModelScope.launch {
            val aiResult = aiService.organizeMemory(
                rawText = note.ifBlank { "YouTube clip $normalized" },
                hasPhoto = false,
                youtubeUrl = normalized
            ).getOrNull()

            repository.createMemory(
                title = aiResult?.title ?: "Saved YouTube Clip",
                content = note.ifBlank { "Saved from YouTube tab: $normalized" },
                category = MemoryCategory.YOUTUBE,
                status = MemoryStatus.ACTIVE,
                actionableTask = reminderMillis != null || aiResult?.actionableTask == true,
                tags = aiResult?.tags ?: listOf("youtube"),
                reminderAtMillis = reminderMillis ?: aiResult?.suggestedReminderMillis,
                youtubeUrl = normalized,
                aiOrganized = true,
                aiNote = aiResult?.aiNote
            ).onSuccess {
                _snackbarMessage.value = "Video memory saved"
            }.onFailure { err ->
                _snackbarMessage.value = "Could not save video memory: ${err.localizedMessage ?: "Error"}"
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
                    val updateResult = repository.updateMemory(
                        memory = memory,
                        title = organized.title,
                        category = organized.category,
                        actionableTask = organized.actionableTask,
                        tags = if (organized.tags.isNotEmpty()) organized.tags else memory.tags,
                        reminderAtMillis = nextReminder,
                        aiOrganized = true,
                        aiNote = organized.aiNote
                    )
                    updateResult.onSuccess {
                        _snackbarMessage.value = "Local AI updated under ${organized.category.displayName}"
                    }.onFailure { err ->
                        _snackbarMessage.value = "Update failed: ${err.localizedMessage ?: "Error"}"
                    }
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
            val result = repository.updateMemory(
                memory = memory,
                status = status,
                reminderAtMillis = resolvedReminder,
                snoozedUntilMillis = resolvedSnooze
            )
            result.onFailure { err ->
                _snackbarMessage.value = "Failed to update status: ${err.localizedMessage ?: "Error"}"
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

    fun toggleSubtask(memory: MemoryItem, subtask: String) {
        viewModelScope.launch {
            val updatedCompleted = if (subtask in memory.completedSubtasks) {
                memory.completedSubtasks - subtask
            } else {
                (memory.completedSubtasks + subtask).distinct()
            }
            val result = repository.updateMemory(
                memory = memory,
                completedSubtasks = updatedCompleted
            )
            result.onFailure { err ->
                _snackbarMessage.value = "Failed to update note item: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun updateReminder(memory: MemoryItem, reminderMillis: Long?) {
        viewModelScope.launch {
            val nextStatus = if (reminderMillis != null && memory.statusEnum == MemoryStatus.SNOOZED) {
                MemoryStatus.ACTIVE
            } else {
                memory.statusEnum
            }
            val result = repository.updateMemory(
                memory = memory,
                status = nextStatus,
                reminderAtMillis = reminderMillis,
                snoozedUntilMillis = if (nextStatus == MemoryStatus.ACTIVE) null else memory.snoozedUntilMillis
            )
            result.onSuccess {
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
            val result = repository.updateMemory(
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
                snoozedUntilMillis = if (status == MemoryStatus.SNOOZED) {
                    memory.snoozedUntilMillis ?: TimeUtils.computePresetMillis(ReminderPreset.TOMORROW_MORNING)
                } else {
                    null
                }
            )
            result.onSuccess {
                _snackbarMessage.value = "Memory updated"
            }.onFailure { err ->
                _snackbarMessage.value = "Could not save changes: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(memoryId).onSuccess {
                _snackbarMessage.value = "Memory deleted"
            }.onFailure { err ->
                _snackbarMessage.value = "Delete failed: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun addCollaboratorToMemory(memory: MemoryItem, collaboratorUid: String) {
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
            repository.createSharedList(name, description, accent, category, collaboratorUid)
                .onSuccess {
                    _snackbarMessage.value = "Created album \"$name\""
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to create album: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun updateProfileAvatar(uri: String) {
        viewModelScope.launch {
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

    fun updateYoutubeChannel(handle: String) {
        viewModelScope.launch {
            repository.updateUserProfile(
                userId = currentUserId,
                youtubeChannel = handle.trim()
            ).onSuccess {
                _snackbarMessage.value = "YouTube channel saved"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to update channel: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun addSavedVideo(urlOrId: String) {
        val normalized = YouTubeUtils.normalizeVideoUrl(urlOrId)
        if (normalized == null) {
            _snackbarMessage.value = "Paste a valid YouTube link or 11-character video ID"
            return
        }
        val current = userProfile.value?.savedVideos ?: emptyList()
        val videoId = YouTubeUtils.extractVideoId(normalized)
        val alreadyExists = current.any {
            it == normalized || (videoId != null && YouTubeUtils.extractVideoId(it) == videoId)
        }
        if (alreadyExists) {
            _snackbarMessage.value = "Video is already saved"
            return
        }
        viewModelScope.launch {
            val updated = listOf(normalized) + current
            repository.updateUserProfile(
                userId = currentUserId,
                savedVideos = updated
            ).onSuccess {
                _snackbarMessage.value = "YouTube video saved"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to save video: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun removeSavedVideo(url: String) {
        val current = userProfile.value?.savedVideos ?: emptyList()
        viewModelScope.launch {
            val updated = current - url
            repository.updateUserProfile(
                userId = currentUserId,
                savedVideos = updated
            ).onSuccess {
                _snackbarMessage.value = "Video removed"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to remove video: ${err.localizedMessage ?: "Error"}"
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
            taskTitle = taskTitle.ifBlank { "Memory Focus" },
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

    fun addCollaboratorToSpace(space: SharedList, collaboratorUid: String) {
        viewModelScope.launch {
            repository.addCollaboratorToSharedList(space, collaboratorUid)
                .onSuccess {
                    _snackbarMessage.value = "Added collaborator to ${space.name}"
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to share album: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun askAssistant(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        if (_assistantState.value is AssistantUiState.Loading || _assistantState.value is AssistantUiState.Streaming) {
            return
        }

        val currentMemories = (memoriesState.value as? UiState.Success)?.data ?: emptyList()
        val historySnapshot = _assistantMessages.value
        val userMsg = AssistantMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed
        )
        _assistantMessages.value = historySnapshot + userMsg

        viewModelScope.launch {
            _assistantState.value = AssistantUiState.Loading
            var finalResponse = ""
            try {
                aiService.askAssistantStream(
                    question = trimmed,
                    memories = currentMemories,
                    recentHistory = historySnapshot
                ).collect { accumulated ->
                    finalResponse = accumulated
                    _assistantState.value = AssistantUiState.Streaming(accumulated)
                }

                if (finalResponse.isNotBlank()) {
                    _assistantMessages.value = _assistantMessages.value + AssistantMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = finalResponse,
                        suggestedQuery = trimmed
                    )
                    _assistantState.value = AssistantUiState.Idle
                } else {
                    _assistantState.value = AssistantUiState.Error("Local AI returned an empty response.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Local AI assistant error", e)
                _assistantState.value = AssistantUiState.Error(
                    e.localizedMessage ?: "Unable to answer right now."
                )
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

    fun runSemanticSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _semanticSearchState.value = SemanticSearchState.Idle
            return
        }
        val currentMemories = (memoriesState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            _semanticSearchState.value = SemanticSearchState.Loading
            try {
                val hits = RecallAiService.searchMemoriesLocally(trimmed, currentMemories)
                _semanticSearchState.value = SemanticSearchState.Results(hits)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _semanticSearchState.value = SemanticSearchState.Error(
                    e.localizedMessage ?: "Search failed"
                )
            }
        }
    }

    fun clearSemanticSearch() {
        _semanticSearchState.value = SemanticSearchState.Idle
    }

    private companion object {
        const val TAG = "RecallVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
