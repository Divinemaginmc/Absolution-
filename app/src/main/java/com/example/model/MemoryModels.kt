package com.example.model

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.net.URLEncoder

enum class MemoryCategory(val displayName: String) {
    PHOTOS("Photos"),
    WRITINGS("Writings"),
    REMINDERS("Reminders"),
    IDEAS("Ideas"),
    YOUTUBE("YouTube"),
    PERSONAL("Personal");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory {
            val upper = raw?.trim()?.uppercase() ?: return PERSONAL
            return when (upper) {
                "PHOTOS_AND_WRITINGS" -> PHOTOS
                "WORK" -> WRITINGS
                "URGENT" -> REMINDERS
                else -> entries.firstOrNull { it.name == upper } ?: PERSONAL
            }
        }
    }
}

enum class MemoryStatus(val displayName: String) {
    ACTIVE("Saved"),
    COMPLETED("Done"),
    SNOOZED("Snoozed");

    companion object {
        fun fromRaw(raw: String?): MemoryStatus {
            return entries.firstOrNull { it.name == raw?.trim()?.uppercase() } ?: ACTIVE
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
    PROJECTS("Memory Albums"),
    PERSONAL("Personal Archive"),
    COMMUNITY("Community & Shared");

    companion object {
        fun fromRaw(raw: String?): SpaceCategory {
            return entries.firstOrNull { it.name == raw } ?: PERSONAL
        }
    }
}

enum class ReminderFilter(val displayName: String) {
    ALL("All"),
    UPCOMING("Upcoming"),
    OVERDUE("Needs Recall"),
    HAS_REMINDER("With Reminder")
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

enum class AppThemeMode(val displayName: String) {
    YOUTUBE_DARK("YouTube Dark"),
    AMOLED_BLACK("AMOLED Black"),
    CLEAN_LIGHT("Clean Light");

    companion object {
        fun fromRaw(raw: String?): AppThemeMode {
            return entries.firstOrNull { it.name == raw } ?: YOUTUBE_DARK
        }
    }
}

enum class MemoriesLayoutMode(val displayName: String) {
    FEED("Feed"),
    GRID("Photo Grid");

    companion object {
        fun fromRaw(raw: String?): MemoriesLayoutMode {
            return entries.firstOrNull { it.name == raw } ?: FEED
        }
    }
}

enum class SearchEngineOption(val displayName: String) {
    GOOGLE("Google & Google Images"),
    DUCKDUCKGO("DuckDuckGo"),
    WIKIPEDIA("Wikipedia Fact Check");

    companion object {
        fun fromRaw(raw: String?): SearchEngineOption {
            return entries.firstOrNull { it.name == raw } ?: GOOGLE
        }
    }
}

enum class YouTubePlaybackMode(val displayName: String) {
    IN_APP("In-App Player"),
    EXTERNAL_APP("YouTube App / Browser");

    companion object {
        fun fromRaw(raw: String?): YouTubePlaybackMode {
            return entries.firstOrNull { it.name == raw } ?: IN_APP
        }
    }
}

@Immutable
data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.YOUTUBE_DARK,
    val reducedMotion: Boolean = false,
    val memoriesLayout: MemoriesLayoutMode = MemoriesLayoutMode.FEED,
    val aiAutoOrganize: Boolean = true,
    val aiProactiveReminders: Boolean = true,
    val searchEngine: SearchEngineOption = SearchEngineOption.GOOGLE,
    val youtubePlaybackMode: YouTubePlaybackMode = YouTubePlaybackMode.IN_APP,
    val alarmSound: AlarmSoundPreference = AlarmSoundPreference.ZEN_BELL
)

@Immutable
@Keep
@IgnoreExtraProperties
data class TaskTimerState(
    val taskId: String? = null,
    val taskTitle: String = "Memory Focus",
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

@Immutable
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

@Immutable
@Keep
@IgnoreExtraProperties
data class SharedList(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val description: String = "",
    val accentKey: String = SpaceAccent.FOREST.name,
    val category: String = SpaceCategory.PERSONAL.name,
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

@Immutable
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

@Immutable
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

@Immutable
data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val suggestedQuery: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

object YouTubeUtils {
    private val RAW_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val YOUTUBE_PATH_REGEX = Regex(
        "(?:https?://)?(?:www\\.|m\\.|music\\.)?(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|live/|v/)|youtu\\.be/)([a-zA-Z0-9_-]{11})"
    )

    fun extractVideoId(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()
        if (RAW_ID_REGEX.matches(trimmed)) return trimmed
        val match = YOUTUBE_PATH_REGEX.find(trimmed) ?: return null
        return match.groupValues.getOrNull(1)
    }

    fun normalizeVideoUrl(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()
        val videoId = extractVideoId(trimmed)
        if (videoId != null) {
            return "https://www.youtube.com/watch?v=$videoId"
        }
        return if (trimmed.contains("youtube.com", ignoreCase = true) || trimmed.contains("youtu.be", ignoreCase = true)) {
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        } else {
            null
        }
    }

    fun getEmbedUrl(input: String?): String? {
        val videoId = extractVideoId(input) ?: return null
        return "https://www.youtube.com/embed/$videoId?playsinline=1&rel=0"
    }

    fun getThumbnailUrl(input: String?): String? {
        val videoId = extractVideoId(input) ?: return null
        return "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
    }

    fun normalizeChannelUrl(channelInput: String?): String? {
        val raw = channelInput?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return when {
            raw.startsWith("https://", ignoreCase = true) -> raw
            raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.removePrefix("http://")
            raw.contains("youtube.com/", ignoreCase = true) -> "https://$raw"
            raw.startsWith("@") -> "https://www.youtube.com/$raw"
            else -> "https://www.youtube.com/@$raw"
        }
    }

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun findFirstYouTubeUrl(text: String): String? {
        val words = text.split("\\s+".toRegex())
        return words.firstOrNull {
            it.contains("youtube.com", ignoreCase = true) || it.contains("youtu.be", ignoreCase = true)
        }?.let { normalizeVideoUrl(it) }
    }

    fun openExternalUrl(context: Context, url: String): Boolean {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) {
            url
        } else {
            "https://$url"
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
