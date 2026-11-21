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
    REMINDERS("Reminders");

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

enum class ReminderFilter(val displayName: String) {
    ALL("All"),
    UPCOMING("Upcoming"),
    OVERDUE("Overdue"),
    HAS_REMINDER("Scheduled")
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val accentEnum: SpaceAccent
        get() = SpaceAccent.fromRaw(accentKey)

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
    val samplesSeeded: Boolean = false,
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
