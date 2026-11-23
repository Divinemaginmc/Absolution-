package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.RecallAiService
import com.example.data.RecallRepository
import com.example.model.AlarmSoundPreference
import com.example.model.AssistantMessage
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.ReminderFilter
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.SpaceCategory
import com.example.model.TaskTimerState
import com.example.model.UserProfile
import com.example.model.YouTubeUtils
import com.example.util.AlarmSoundPlayer
import com.example.util.NotificationHelper
import com.example.util.ReminderPreset
import com.example.util.TimeUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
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
    val currentUserId: String,
    val currentDisplayName: String
) : ViewModel() {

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

    private val _taskTimerState = MutableStateFlow(TaskTimerState())
    val taskTimerState: StateFlow<TaskTimerState> = _taskTimerState.asStateFlow()
    private var timerJob: kotlinx.coroutines.Job? = null

    private val _briefingText = MutableStateFlow<String?>(null)
    val briefingText: StateFlow<String?> = _briefingText.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _reorganizingMemoryId = MutableStateFlow<String?>(null)
    val reorganizingMemoryId: StateFlow<String?> = _reorganizingMemoryId.asStateFlow()

    private val _assistantMessages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    val assistantMessages: StateFlow<List<AssistantMessage>> = _assistantMessages.asStateFlow()

    private val _assistantState = MutableStateFlow<AssistantUiState>(AssistantUiState.Idle)
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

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
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load shared spaces."))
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
        all.filter { item ->
            val matchesQuery = activeFilters.searchQuery.isBlank() ||
                item.title.contains(activeFilters.searchQuery, ignoreCase = true) ||
                item.content.contains(activeFilters.searchQuery, ignoreCase = true) ||
                item.tags.any { it.contains(activeFilters.searchQuery, ignoreCase = true) }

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
                { it.categoryEnum != MemoryCategory.URGENT },
                { it.reminderAtMillis ?: Long.MAX_VALUE }
            ).thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    init {
        // Load persisted preferences once the profile arrives from Firestore.
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId).collect { profile ->
                if (profile == null) return@collect
                _aiAutoOrganizeEnabled.value = profile.aiAutoOrganize
                _taskTimerState.value = _taskTimerState.value.copy(
                    soundPreference = AlarmSoundPreference.fromRaw(profile.alarmSound)
                )
            }
        }

        viewModelScope.launch {
            val seedResult = repository.ensureUserProfileAndSeedSamples(
                userId = currentUserId,
                displayName = currentDisplayName
            )
            seedResult.onFailure { err ->
                _snackbarMessage.value = "Could not initialize workspace: ${err.localizedMessage ?: "Unknown error"}"
            }
            refreshBriefing()
        }
    }

    fun onCaptureTextChange(text: String) {
        _captureText.value = text
    }

    fun toggleAiAutoOrganize() {
        val enabled = !_aiAutoOrganizeEnabled.value
        _aiAutoOrganizeEnabled.value = enabled
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, aiAutoOrganize = enabled)
                .onFailure { err ->
                    _snackbarMessage.value = "Could not save setting: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun setPendingPhotoUri(uri: String?) {
        _pendingPhotoUri.value = uri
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

    fun captureMemory() {
        val raw = _captureText.value.trim()
        val attachedPhoto = _pendingPhotoUri.value
        if (raw.isBlank() && attachedPhoto == null) return
        if (_isCapturing.value) return

        val manualReminder = _pendingReminderMillis.value
        val targetSpace = _pendingSpace.value
        val useAi = _aiAutoOrganizeEnabled.value
        val detectedYoutube = YouTubeUtils.findFirstYouTubeUrl(raw)

        viewModelScope.launch {
            _isCapturing.value = true
            try {
                var title = raw.lineSequence().firstOrNull()?.take(72) ?: if (attachedPhoto != null) "Photo Memory" else raw.take(72)
                var category = when {
                    manualReminder != null -> MemoryCategory.REMINDERS
                    attachedPhoto != null -> MemoryCategory.PHOTOS_AND_WRITINGS
                    else -> MemoryCategory.PERSONAL
                }
                var actionable = manualReminder != null
                var tags = emptyList<String>()
                var subtasks = emptyList<String>()
                var reminderMillis = manualReminder
                var aiOrganized = false
                var aiNote: String? = null
                var aiWarning: String? = null

                if (useAi && raw.isNotBlank()) {
                    val aiResult = aiService.organizeMemory(raw)
                    aiResult.onSuccess { organized ->
                        title = organized.title
                        category = if (attachedPhoto != null && organized.category == MemoryCategory.PERSONAL) {
                            MemoryCategory.PHOTOS_AND_WRITINGS
                        } else {
                            organized.category
                        }
                        actionable = organized.actionableTask || manualReminder != null
                        tags = organized.tags
                        subtasks = organized.subtasks
                        if (reminderMillis == null && organized.suggestedReminderMillis != null) {
                            reminderMillis = organized.suggestedReminderMillis
                        }
                        aiOrganized = true
                        aiNote = organized.aiNote
                    }.onFailure { err ->
                        aiWarning = "AI organizer unavailable (${err.localizedMessage ?: "error"}); saved note directly."
                    }
                }

                val finalContent = raw.ifBlank { "Photo memory" }
                val createResult = repository.createMemory(
                    title = title,
                    content = finalContent,
                    category = category,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = actionable,
                    tags = tags,
                    subtasks = subtasks,
                    sharedListId = targetSpace?.id,
                    sharedListName = targetSpace?.name ?: "Personal",
                    memberUids = targetSpace?.memberUids,
                    reminderAtMillis = reminderMillis,
                    photoUri = attachedPhoto,
                    youtubeUrl = detectedYoutube,
                    aiOrganized = aiOrganized,
                    aiNote = aiNote
                )

                createResult.onSuccess {
                    _captureText.value = ""
                    _pendingPhotoUri.value = null
                    _pendingReminderMillis.value = null
                    _snackbarMessage.value = aiWarning ?: if (aiOrganized) {
                        "Captured & organized under ${category.displayName}"
                    } else {
                        "Memory saved"
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to save: ${err.localizedMessage ?: "Firestore error"}"
                }
            } finally {
                _isCapturing.value = false
            }
        }
    }

    fun reorganizeWithAi(memory: MemoryItem) {
        if (_reorganizingMemoryId.value != null) return
        viewModelScope.launch {
            _reorganizingMemoryId.value = memory.id
            try {
                val aiResult = aiService.organizeMemory(memory.content)
                aiResult.onSuccess { organized ->
                    val nextReminder = memory.reminderAtMillis ?: organized.suggestedReminderMillis
                    val mergedSubtasks = if (organized.subtasks.isNotEmpty()) organized.subtasks else memory.subtasks
                    val updateResult = repository.updateMemory(
                        memory = memory,
                        title = organized.title,
                        category = organized.category,
                        actionableTask = organized.actionableTask,
                        tags = if (organized.tags.isNotEmpty()) organized.tags else memory.tags,
                        subtasks = mergedSubtasks,
                        reminderAtMillis = nextReminder,
                        aiOrganized = true,
                        aiNote = organized.aiNote
                    )
                    updateResult.onSuccess {
                        _snackbarMessage.value = "Re-organized under ${organized.category.displayName}"
                    }.onFailure { err ->
                        _snackbarMessage.value = "Update failed: ${err.localizedMessage ?: "Error"}"
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = "AI organize failed: ${err.localizedMessage ?: "Check connection"}"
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
                _snackbarMessage.value = "Failed to update step: ${err.localizedMessage ?: "Error"}"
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
                    "Reminder set for ${TimeUtils.formatReminderRelative(reminderMillis)}"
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
                _snackbarMessage.value = "Changes saved"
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
            _snackbarMessage.value = "Enter a valid Recall User ID"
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
        category: SpaceCategory = SpaceCategory.PROJECTS,
        collaboratorUid: String?
    ) {
        viewModelScope.launch {
            repository.createSharedList(name, description, accent, category, collaboratorUid)
                .onSuccess {
                    _snackbarMessage.value = "Created space \"$name\""
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to create space: ${err.localizedMessage ?: "Error"}"
                }
        }
    }

    fun updateProfileAvatar(uri: String) {
        viewModelScope.launch {
            repository.updateUserProfile(
                userId = currentUserId,
                avatarUri = uri
            ).onSuccess {
                _snackbarMessage.value = "Profile photo updated"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to update photo: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun updateYoutubeChannel(handle: String) {
        viewModelScope.launch {
            repository.updateUserProfile(
                userId = currentUserId,
                youtubeChannel = handle
            ).onSuccess {
                _snackbarMessage.value = "YouTube channel updated"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to update channel: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun addSavedVideo(url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val current = userProfile.value?.savedVideos ?: emptyList()
        if (cleanUrl in current) {
            _snackbarMessage.value = "Video already in showcase"
            return
        }
        viewModelScope.launch {
            val updated = current + cleanUrl
            repository.updateUserProfile(
                userId = currentUserId,
                savedVideos = updated
            ).onSuccess {
                _snackbarMessage.value = "Video added to showcase"
            }.onFailure { err ->
                _snackbarMessage.value = "Failed to add video: ${err.localizedMessage ?: "Error"}"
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
            taskTitle = taskTitle.ifBlank { "Quick Focus" },
            totalDurationSeconds = durationSeconds,
            remainingSeconds = durationSeconds,
            isRunning = true,
            isRinging = false,
            soundPreference = _taskTimerState.value.soundPreference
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

    fun setAlarmSoundPreference(preference: AlarmSoundPreference) {
        _taskTimerState.value = _taskTimerState.value.copy(soundPreference = preference)
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, alarmSound = preference.name)
                .onFailure { err ->
                    _snackbarMessage.value = "Could not save alarm sound: ${err.localizedMessage ?: "Error"}"
                }
        }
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
            result.onSuccess {
                _briefingText.value = it
            }
        }
    }

    fun addCollaboratorToSpace(space: SharedList, collaboratorUid: String) {
        viewModelScope.launch {
            repository.addCollaboratorToSharedList(space, collaboratorUid)
                .onSuccess {
                    _snackbarMessage.value = "Added collaborator to ${space.name}"
                }.onFailure { err ->
                    _snackbarMessage.value = "Failed to share space: ${err.localizedMessage ?: "Error"}"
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
                        text = finalResponse
                    )
                    _assistantState.value = AssistantUiState.Idle
                } else {
                    _assistantState.value = AssistantUiState.Error("Assistant returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Assistant request timed out", e)
                _assistantState.value = AssistantUiState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Assistant request failed", e)
                _assistantState.value = AssistantUiState.Error(
                    e.localizedMessage ?: "Unable to reach Recall Assistant right now."
                )
            }
        }
    }

    private val _semanticState = MutableStateFlow<SemanticSearchState>(SemanticSearchState.Idle)
    val semanticState: StateFlow<SemanticSearchState> = _semanticState.asStateFlow()

    /** AI-ranked search: matches by meaning, not just keywords. */
    fun runSemanticSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _semanticState.value = SemanticSearchState.Idle
            return
        }
        val memories = (memoriesState.value as? UiState.Success)?.data ?: emptyList()
        _semanticState.value = SemanticSearchState.Loading
        viewModelScope.launch {
            aiService.semanticSearch(trimmed, memories)
                .onSuccess { hits ->
                    val byId = memories.associateBy { it.id }
                    _semanticState.value = SemanticSearchState.Results(
                        hits.mapNotNull { hit -> byId[hit.memoryId]?.let { it to hit.reason } }
                    )
                }
                .onFailure { err ->
                    _semanticState.value = SemanticSearchState.Error(
                        err.localizedMessage ?: "Search failed"
                    )
                }
        }
    }

    fun clearSemanticSearch() {
        _semanticState.value = SemanticSearchState.Idle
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
