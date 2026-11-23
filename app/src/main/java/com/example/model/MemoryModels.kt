package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MemoryCategory(val displayName: String) {
    URGENT("Urgent"),
    WORK("Work / School"),
    PERSONAL("Personal"),
    IDEAS("Ideas"),
    REMINDERS("Reminders"),
    PHOTOS_AND_WRITINGS("Photos & Writings");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory {
            return entries.firstOrNull { it.name == raw } ?: PERSONAL
        }
    }
}

enum class MemoryStatus(val displayName: String) {
    ACTIVE("Active"),
    COMPLETED("Completed"),
    SNOOZED("Snoozed");

    companion object {
        fun fromRaw(raw: String?): MemoryStatus {
            return entries.firstOrNull { it.name == raw } ?: ACTIVE
        }
    }
}

enum class SpaceAccent(val displayName: String) {
    FOREST("Forest"),
    TERRACOTTA("Terracotta"),
    SLATE("Slate"),
    OCHRE("Ochre");

    companion object {
        fun fromRaw(raw: String?): SpaceAccent {
            return entries.firstOrNull { it.name == raw } ?: FOREST
        }
    }
}

enum class SpaceCategory(val displayName: String) {
    CREATIVE("Creative & Studio"),
    PROJECTS("Projects & Tasks"),
    PERSONAL("Personal Archive"),
    COMMUNITY("Community & Shared");

    companion object {
        fun fromRaw(raw: String?): SpaceCategory {
            return entries.firstOrNull { it.name == raw } ?: PROJECTS
        }
    }
}

enum class ReminderFilter(val displayName: String) {
    ALL("All"),
    UPCOMING("Upcoming"),
    OVERDUE("Overdue"),
    HAS_REMINDER("Scheduled")
}

enum class AlarmSoundPreference(val displayName: String, val description: String) {
    ZEN_BELL("Zen Bell", "Harmonic calm resonance"),
    GENTLE_MELODY("Gentle Melody", "Warm acoustic marimba chime"),
    DIGITAL_PULSE("Digital Pulse", "Modern crisp synth pulse"),
    COSMIC_CHIME("Cosmic Chime", "Ambient electronic shimmer"),
    SYSTEM_DEFAULT("System Ringtone", "Device default alarm/notification");

    companion object {
        fun fromRaw(raw: String?): AlarmSoundPreference {
            return entries.firstOrNull { it.name == raw } ?: ZEN_BELL
        }
    }
}

@Keep
@IgnoreExtraProperties
data class TaskTimerState(
    val taskId: String? = null,
    val taskTitle: String = "Quick Focus",
    val totalDurationSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isRinging: Boolean = false,
    val soundPreference: AlarmSoundPreference = AlarmSoundPreference.ZEN_BELL
) {
    val progress: Float
        get() = if (totalDurationSeconds > 0) {
            (totalDurationSeconds - remainingSeconds).toFloat() / totalDurationSeconds.toFloat()
        } else 0f

    val formattedRemaining: String
        get() {
            val minutes = remainingSeconds / 60
            val seconds = remainingSeconds % 60
            return "%02d:%02d".format(minutes, seconds)
        }
}

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val content: String = "",
    val category: String = MemoryCategory.PERSONAL.name,
    val status: String = MemoryStatus.ACTIVE.name,
    val actionableTask: Boolean = false,
    val tags: List<String> = emptyList(),
    val subtasks: List<String> = emptyList(),
    val completedSubtasks: List<String> = emptyList(),
    val sharedListId: String? = null,
    val sharedListName: String = "Personal",
    val reminderAtMillis: Long? = null,
    val snoozedUntilMillis: Long? = null,
    val photoUri: String? = null,
    val youtubeUrl: String? = null,
    val aiOrganized: Boolean = false,
    val aiNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val categoryEnum: MemoryCategory
        get() = MemoryCategory.fromRaw(category)

    @get:Exclude
    val statusEnum: MemoryStatus
        get() = MemoryStatus.fromRaw(status)

    @get:Exclude
    val isShared: Boolean
        get() = memberUids.size > 1

    fun isOverdue(nowMillis: Long): Boolean {
        return statusEnum == MemoryStatus.ACTIVE &&
            reminderAtMillis != null &&
            reminderAtMillis < nowMillis
    }

    fun isUpcoming(nowMillis: Long): Boolean {
        return statusEnum == MemoryStatus.ACTIVE &&
            reminderAtMillis != null &&
            reminderAtMillis >= nowMillis
    }
}

@Keep
@IgnoreExtraProperties
data class SharedList(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val description: String = "",
    val accentKey: String = SpaceAccent.FOREST.name,
    val category: String = SpaceCategory.PROJECTS.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val accentEnum: SpaceAccent
        get() = SpaceAccent.fromRaw(accentKey)

    @get:Exclude
    val categoryEnum: SpaceCategory
        get() = SpaceCategory.fromRaw(category)

    @get:Exclude
    val isShared: Boolean
        get() = memberUids.size > 1
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarUri: String? = null,
    val youtubeChannel: String? = null,
    val savedVideos: List<String> = emptyList(),
    val samplesSeeded: Boolean = false,
    val aiAutoOrganize: Boolean = true,
    val alarmSound: String = AlarmSoundPreference.ZEN_BELL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AiOrganizedResult(
    val title: String,
    val category: MemoryCategory,
    val actionableTask: Boolean,
    val tags: List<String>,
    val subtasks: List<String>,
    val suggestedReminderMillis: Long?,
    val suggestedReminderLabel: String?,
    val aiNote: String
)

data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

object YouTubeUtils {
    private val YOUTUBE_REGEX = Regex(
        "(?:https?://)?(?:www\\.)?(?:youtube\\.com/(?:watch\\?v=|shorts/|embed/|live/|v/|@)|youtu\\.be/)([a-zA-Z0-9_-]{11})"
    )

    fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val match = YOUTUBE_REGEX.find(url.trim()) ?: return null
        return match.groupValues.getOrNull(1)
    }

    fun getThumbnailUrl(url: String?): String? {
        val videoId = extractVideoId(url) ?: return null
        return "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
    }

    fun findFirstYouTubeUrl(text: String): String? {
        val words = text.split("\\s+".toRegex())
        return words.firstOrNull { it.contains("youtube.com") || it.contains("youtu.be") }
    }
}
