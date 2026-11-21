package com.example.ai

import android.util.Log
import com.example.model.AiOrganizedResult
import com.example.model.AssistantMessage
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.util.TimeUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "RecallAiService"
private const val DEFAULT_MODEL = "gemini-3.8-flash"

class RecallAiService {

    private val organizeSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise, clear title summarizing the memory or task (max 80 chars)."),
            "category" to Schema.enumeration(
                values = listOf("URGENT", "WORK", "PERSONAL", "IDEAS", "REMINDERS"),
                description = "Best matching category."
            ),
            "actionableTask" to Schema.boolean(description = "True if the note contains an action item, task, or deadline."),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "Up to 4 short lowercase keyword tags without #."
            ),
            "subtasks" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 concise actionable subtasks extracted from the text, or empty if purely a thought."
            ),
            "suggestedReminderIso" to Schema.string(
                description = "ISO-8601 local date-time yyyy-MM-ddTHH:mm:ss if a time/deadline cue exists in the text, otherwise empty string.",
                nullable = true
            ),
            "suggestedReminderLabel" to Schema.string(
                description = "Short human label like 'Today 5:00 PM' or 'Tomorrow 9:00 AM' if a reminder was inferred, otherwise empty string.",
                nullable = true
            ),
            "aiNote" to Schema.string(
                description = "One brief sentence explaining the organization or suggested next step (max 120 chars)."
            )
        ),
        optionalProperties = listOf("suggestedReminderIso", "suggestedReminderLabel")
    )

    private val organizerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = organizeSchema
            },
            systemInstruction = content {
                text(
                    "You are Recall's calm AI organizer. Analyze quick user notes, thoughts, deadlines, and tasks. " +
                        "Categorize accurately into URGENT, WORK, PERSONAL, IDEAS, or REMINDERS. " +
                        "Extract clean titles, concise tags, concrete subtasks, and infer a realistic future reminder ISO timestamp " +
                        "only when the user mentions a time cue (e.g., 'later today', 'tomorrow morning', 'Friday 3pm', 'tonight', 'next week')."
                )
            }
        )
    }

    private val assistantModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            systemInstruction = content {
                text(
                    "You are Recall Assistant, a calm, concise personal memory & productivity companion. " +
                        "Answer questions strictly grounded in the user's saved memories, tasks, reminders, and spaces provided in context. " +
                        "Highlight overdue items clearly, suggest sensible prioritization when asked, and keep responses crisp, readable, and encouraging."
                )
            }
        )
    }

    suspend fun organizeMemory(rawText: String, nowMillis: Long = System.currentTimeMillis()): Result<AiOrganizedResult> {
        return try {
            val currentLocalIso = TimeUtils.currentIsoLocalString(nowMillis)
            val prompt = """
                Current local date-time: $currentLocalIso
                User quick capture:
                "${rawText.trim()}"
                
                Organize this memory into structured JSON.
            """.trimIndent()

            val response = withTimeout(45_000L) {
                organizerModel.generateContent(prompt)
            }
            val jsonString = response.text ?: throw IllegalStateException("AI returned an empty organization result.")
            val json = JSONObject(jsonString)

            val title = json.optString("title").trim().ifBlank { rawText.trim().take(72) }
            val categoryRaw = json.optString("category", "PERSONAL").trim()
            val category = MemoryCategory.fromRaw(categoryRaw)
            val actionableTask = json.optBoolean("actionableTask", true)

            val tagsJson = json.optJSONArray("tags")
            val tags = buildList {
                if (tagsJson != null) {
                    for (i in 0 until minOf(tagsJson.length(), 6)) {
                        val tag = tagsJson.optString(i).trim().lowercase().removePrefix("#")
                        if (tag.isNotBlank()) add(tag)
                    }
                }
            }

            val subtasksJson = json.optJSONArray("subtasks")
            val subtasks = buildList {
                if (subtasksJson != null) {
                    for (i in 0 until minOf(subtasksJson.length(), 6)) {
                        val step = subtasksJson.optString(i).trim()
                        if (step.isNotBlank()) add(step)
                    }
                }
            }

            val suggestedIso = json.optString("suggestedReminderIso").trim().ifBlank { null }
            val suggestedMillis = TimeUtils.parseLocalIsoToMillis(suggestedIso)
            val suggestedLabel = json.optString("suggestedReminderLabel").trim().ifBlank { null }
            val aiNote = json.optString("aiNote").trim().ifBlank {
                "Auto-organized under ${category.displayName}."
            }

            Result.success(
                AiOrganizedResult(
                    title = title,
                    category = category,
                    actionableTask = actionableTask,
                    tags = tags,
                    subtasks = subtasks,
                    suggestedReminderMillis = suggestedMillis,
                    suggestedReminderLabel = suggestedLabel,
                    aiNote = aiNote
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI organization timed out", e)
            Result.failure(Exception("AI organization timed out. Saved or try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI organization failed", e)
            Result.failure(e)
        }
    }

    fun askAssistantStream(
        question: String,
        memories: List<MemoryItem>,
        recentHistory: List<AssistantMessage>,
        nowMillis: Long = System.currentTimeMillis()
    ): Flow<String> = flow {
        val currentLocalIso = TimeUtils.currentIsoLocalString(nowMillis)
        val memoriesContext = if (memories.isEmpty()) {
            "The user currently has 0 saved memories or tasks."
        } else {
            memories.take(40).joinToString(separator = "\n") { item ->
                val reminderDesc = when {
                    item.reminderAtMillis == null -> "no reminder"
                    item.isOverdue(nowMillis) -> "OVERDUE (${TimeUtils.formatFullDateTime(item.reminderAtMillis)})"
                    else -> "UPCOMING (${TimeUtils.formatFullDateTime(item.reminderAtMillis)})"
                }
                val subtaskDesc = if (item.subtasks.isEmpty()) {
                    ""
                } else {
                    val remaining = item.subtasks.filterNot { it in item.completedSubtasks }
                    " | subtasks(${item.completedSubtasks.size}/${item.subtasks.size} done; remaining: ${remaining.joinToString(", ")})"
                }
                "- [${item.status}] [${item.category}] Title: ${item.title} | Space: ${item.sharedListName} | Reminder: $reminderDesc | Tags: ${item.tags.joinToString(", ")}$subtaskDesc | Note: ${item.content}"
            }
        }

        val conversationSnippet = recentHistory.takeLast(6).joinToString(separator = "\n") { msg ->
            val role = if (msg.isUser) "User" else "Assistant"
            "$role: ${msg.text}"
        }

        val prompt = buildString {
            appendLine("Current local date-time: $currentLocalIso")
            appendLine()
            appendLine("=== SAVED MEMORIES, REMINDERS & TASKS ===")
            appendLine(memoriesContext)
            if (conversationSnippet.isNotBlank()) {
                appendLine()
                appendLine("=== RECENT CONVERSATION ===")
                appendLine(conversationSnippet)
            }
            appendLine()
            appendLine("=== USER QUESTION ===")
            appendLine(question.trim())
        }

        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            assistantModel.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text.orEmpty()
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("Assistant returned an empty response.")
        }
    }
}
