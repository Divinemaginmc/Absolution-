package com.example.ai

import android.util.Log
import com.example.BuildConfig
import com.example.model.AiOrganizedResult
import com.example.model.AssistantMessage
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.util.TimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "RecallAiService"

private const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"
private const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PLACEHOLDER_GEMINI_KEY = "GEMINI_API_KEY_DEFAULT_VALUE"

private const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"
private const val GROQ_API_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val PLACEHOLDER_GROQ_KEY = "GROQ_API_KEY_DEFAULT_VALUE"

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private sealed interface AiProviderConfig {
    data class Groq(val apiKey: String) : AiProviderConfig
    data class Gemini(val apiKey: String) : AiProviderConfig
}

class RecallAiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
) {

    private val organizerSystemInstruction =
        "You are Recall's calm AI organizer. Analyze quick user notes, thoughts, deadlines, and tasks. " +
            "Categorize accurately into URGENT, WORK, PERSONAL, IDEAS, or REMINDERS. " +
            "Extract clean titles, concise tags, concrete subtasks, and infer a realistic future reminder ISO timestamp " +
            "only when the user mentions a time cue (e.g., 'later today', 'tomorrow morning', 'Friday 3pm', 'tonight', 'next week')."

    private val groqOrganizerSystemInstruction =
        "$organizerSystemInstruction\n\n" +
            "Return ONLY a valid JSON object with these exact keys:\n" +
            "- \"title\": string (concise title, max 80 chars)\n" +
            "- \"category\": one of \"URGENT\", \"WORK\", \"PERSONAL\", \"IDEAS\", \"REMINDERS\"\n" +
            "- \"actionableTask\": boolean\n" +
            "- \"tags\": array of up to 4 short lowercase strings without #\n" +
            "- \"subtasks\": array of up to 5 concise actionable step strings, or [] if purely a thought\n" +
            "- \"suggestedReminderIso\": string in yyyy-MM-ddTHH:mm:ss local time if a time cue exists, otherwise \"\"\n" +
            "- \"suggestedReminderLabel\": short label like \"Today 5:00 PM\" if reminder inferred, otherwise \"\"\n" +
            "- \"aiNote\": one brief sentence explaining the organization or suggested next step (max 120 chars)"

    private val assistantSystemInstruction =
        "You are Recall Assistant, a calm, concise personal memory & productivity companion. " +
            "Answer questions strictly grounded in the user's saved memories, tasks, reminders, and spaces provided in context. " +
            "Highlight overdue items clearly, suggest sensible prioritization when asked, and keep responses crisp, readable, and encouraging."

    private fun resolveProvider(): AiProviderConfig {
        val groqKey = BuildConfig.GROQ_API_KEY.trim()
        if (groqKey.isNotBlank() && groqKey != PLACEHOLDER_GROQ_KEY) {
            return AiProviderConfig.Groq(groqKey)
        }

        val geminiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (geminiKey.isNotBlank() && geminiKey != PLACEHOLDER_GEMINI_KEY) {
            return AiProviderConfig.Gemini(geminiKey)
        }

        Log.e(TAG, "Neither GROQ_API_KEY nor GEMINI_API_KEY is configured.")
        throw IllegalStateException(
            "API key is not configured. Add GROQ_API_KEY (from console.groq.com) or GEMINI_API_KEY in the Secrets panel."
        )
    }

    private fun buildOrganizeSchemaJson(): JSONObject {
        val categoryEnum = JSONArray().apply {
            put("URGENT")
            put("WORK")
            put("PERSONAL")
            put("IDEAS")
            put("REMINDERS")
        }

        val properties = JSONObject().apply {
            put(
                "title",
                JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Concise, clear title summarizing the memory or task (max 80 chars).")
                }
            )
            put(
                "category",
                JSONObject().apply {
                    put("type", "STRING")
                    put("enum", categoryEnum)
                    put("description", "Best matching category.")
                }
            )
            put(
                "actionableTask",
                JSONObject().apply {
                    put("type", "BOOLEAN")
                    put("description", "True if the note contains an action item, task, or deadline.")
                }
            )
            put(
                "tags",
                JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply { put("type", "STRING") })
                    put("description", "Up to 4 short lowercase keyword tags without #.")
                }
            )
            put(
                "subtasks",
                JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply { put("type", "STRING") })
                    put("description", "Up to 5 concise actionable subtasks extracted from the text, or empty if purely a thought.")
                }
            )
            put(
                "suggestedReminderIso",
                JSONObject().apply {
                    put("type", "STRING")
                    put("nullable", true)
                    put("description", "ISO-8601 local date-time yyyy-MM-ddTHH:mm:ss if a time/deadline cue exists in the text, otherwise empty string.")
                }
            )
            put(
                "suggestedReminderLabel",
                JSONObject().apply {
                    put("type", "STRING")
                    put("nullable", true)
                    put("description", "Short human label like 'Today 5:00 PM' or 'Tomorrow 9:00 AM' if a reminder was inferred, otherwise empty string.")
                }
            )
            put(
                "aiNote",
                JSONObject().apply {
                    put("type", "STRING")
                    put("description", "One brief sentence explaining the organization or suggested next step (max 120 chars).")
                }
            )
        }

        val required = JSONArray().apply {
            put("title")
            put("category")
            put("actionableTask")
            put("tags")
            put("subtasks")
            put("aiNote")
        }

        return JSONObject().apply {
            put("type", "OBJECT")
            put("properties", properties)
            put("required", required)
        }
    }

    private fun buildGeminiPayload(
        systemInstructionText: String,
        userPrompt: String,
        responseSchema: JSONObject? = null
    ): String {
        val root = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().apply {
                    put(
                        "parts",
                        JSONArray().apply {
                            put(JSONObject().apply { put("text", systemInstructionText) })
                        }
                    )
                }
            )
            put(
                "contents",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().apply {
                                    put(JSONObject().apply { put("text", userPrompt) })
                                }
                            )
                        }
                    )
                }
            )
            if (responseSchema != null) {
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseMimeType", "application/json")
                        put("responseSchema", responseSchema)
                    }
                )
            }
        }
        return root.toString()
    }

    private fun buildGroqPayload(
        systemInstructionText: String,
        userPrompt: String,
        jsonMode: Boolean,
        stream: Boolean
    ): String {
        val messages = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstructionText)
                }
            )
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                }
            )
        }

        return JSONObject().apply {
            put("model", DEFAULT_GROQ_MODEL)
            put("messages", messages)
            put("temperature", if (jsonMode) 0.2 else 0.5)
            put("stream", stream)
            if (jsonMode) {
                put(
                    "response_format",
                    JSONObject().apply {
                        put("type", "json_object")
                    }
                )
            }
        }.toString()
    }

    private fun extractGeminiCandidateText(responseJson: JSONObject): String {
        val candidates = responseJson.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val firstCandidate = candidates.optJSONObject(0) ?: return ""
        val content = firstCandidate.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val builder = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val text = part.optString("text", "")
            if (text.isNotEmpty()) {
                builder.append(text)
            }
        }
        return builder.toString()
    }

    private fun extractGroqMessageText(responseJson: JSONObject): String {
        val choices = responseJson.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val firstChoice = choices.optJSONObject(0) ?: return ""
        val message = firstChoice.optJSONObject("message") ?: return ""
        return message.optString("content", "")
    }

    private fun extractGroqDeltaText(chunkJson: JSONObject): String {
        val choices = chunkJson.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val firstChoice = choices.optJSONObject(0) ?: return ""
        val delta = firstChoice.optJSONObject("delta") ?: return ""
        return if (delta.isNull("content")) "" else delta.optString("content", "")
    }

    private fun parseApiErrorMessage(providerName: String, rawBody: String?, statusCode: Int): String {
        if (!rawBody.isNullOrBlank()) {
            try {
                val json = JSONObject(rawBody)
                val errorObj = json.optJSONObject("error")
                val message = errorObj?.optString("message").orEmpty().trim()
                if (message.isNotEmpty()) {
                    return "$providerName error ($statusCode): $message"
                }
            } catch (_: Exception) {
                // Fall back to status code message
            }
        }
        return "$providerName request failed with HTTP $statusCode."
    }

    suspend fun organizeMemory(rawText: String, nowMillis: Long = System.currentTimeMillis()): Result<AiOrganizedResult> {
        return try {
            val provider = resolveProvider()
            val currentLocalIso = TimeUtils.currentIsoLocalString(nowMillis)
            val prompt = """
                Current local date-time: $currentLocalIso
                User quick capture:
                "${rawText.trim()}"
                
                Organize this memory into structured JSON.
            """.trimIndent()

            val jsonString = withTimeout(45_000L) {
                withContext(Dispatchers.IO) {
                    val (request, providerName, isGroq) = when (provider) {
                        is AiProviderConfig.Groq -> {
                            val payload = buildGroqPayload(
                                systemInstructionText = groqOrganizerSystemInstruction,
                                userPrompt = prompt,
                                jsonMode = true,
                                stream = false
                            )
                            val req = Request.Builder()
                                .url(GROQ_API_URL)
                                .addHeader("Authorization", "Bearer ${provider.apiKey}")
                                .addHeader("Content-Type", "application/json")
                                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                                .build()
                            Triple(req, "Groq API", true)
                        }
                        is AiProviderConfig.Gemini -> {
                            val payload = buildGeminiPayload(
                                systemInstructionText = organizerSystemInstruction,
                                userPrompt = prompt,
                                responseSchema = buildOrganizeSchemaJson()
                            )
                            val req = Request.Builder()
                                .url("$GEMINI_API_BASE_URL/$DEFAULT_GEMINI_MODEL:generateContent")
                                .addHeader("x-goog-api-key", provider.apiKey)
                                .addHeader("Content-Type", "application/json")
                                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                                .build()
                            Triple(req, "Gemini API", false)
                        }
                    }

                    val call = client.newCall(request)
                    try {
                        call.execute().use { response ->
                            val bodyText = response.body?.string()
                            if (!response.isSuccessful) {
                                throw IllegalStateException(parseApiErrorMessage(providerName, bodyText, response.code))
                            }
                            val responseJson = JSONObject(bodyText ?: throw IllegalStateException("Empty HTTP response from $providerName."))
                            val content = if (isGroq) {
                                extractGroqMessageText(responseJson)
                            } else {
                                extractGeminiCandidateText(responseJson)
                            }
                            content.ifBlank {
                                throw IllegalStateException("AI returned an empty organization result.")
                            }
                        }
                    } catch (e: CancellationException) {
                        call.cancel()
                        throw e
                    }
                }
            }

            val json = JSONObject(jsonString)

            val title = json.optString("title").trim().ifBlank { rawText.trim().take(72) }
            val categoryRaw = json.optString("category", "PERSONAL").trim().uppercase()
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
        val provider = resolveProvider()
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

        val (request, providerName, isGroq) = when (provider) {
            is AiProviderConfig.Groq -> {
                val payload = buildGroqPayload(
                    systemInstructionText = assistantSystemInstruction,
                    userPrompt = prompt,
                    jsonMode = false,
                    stream = true
                )
                val req = Request.Builder()
                    .url(GROQ_API_URL)
                    .addHeader("Authorization", "Bearer ${provider.apiKey}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Accept", "text/event-stream")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                Triple(req, "Groq API", true)
            }
            is AiProviderConfig.Gemini -> {
                val payload = buildGeminiPayload(
                    systemInstructionText = assistantSystemInstruction,
                    userPrompt = prompt
                )
                val req = Request.Builder()
                    .url("$GEMINI_API_BASE_URL/$DEFAULT_GEMINI_MODEL:streamGenerateContent?alt=sse")
                    .addHeader("x-goog-api-key", provider.apiKey)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Accept", "text/event-stream")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                Triple(req, "Gemini API", false)
            }
        }

        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            val call = client.newCall(request)
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val errorBody = response.body?.string()
                        throw IllegalStateException(parseApiErrorMessage(providerName, errorBody, response.code))
                    }
                    val body = response.body ?: throw IllegalStateException("Empty stream body from $providerName.")
                    val reader = body.charStream().buffered()
                    val eventData = StringBuilder()

                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) {
                            if (eventData.isNotEmpty()) {
                                val chunkJson = JSONObject(eventData.toString())
                                eventData.setLength(0)
                                val chunkText = if (isGroq) {
                                    extractGroqDeltaText(chunkJson)
                                } else {
                                    extractGeminiCandidateText(chunkJson)
                                }
                                if (chunkText.isNotEmpty()) {
                                    accumulated.append(chunkText)
                                    emit(accumulated.toString())
                                }
                            }
                        } else if (line.startsWith("data:")) {
                            val dataPart = line.removePrefix("data:").trimStart()
                            if (dataPart == "[DONE]") {
                                break
                            }
                            if (eventData.isNotEmpty()) eventData.append('\n')
                            eventData.append(dataPart)
                        }
                    }

                    if (eventData.isNotEmpty()) {
                        val chunkJson = JSONObject(eventData.toString())
                        val chunkText = if (isGroq) {
                            extractGroqDeltaText(chunkJson)
                        } else {
                            extractGeminiCandidateText(chunkJson)
                        }
                        if (chunkText.isNotEmpty()) {
                            accumulated.append(chunkText)
                            emit(accumulated.toString())
                        }
                    }
                }
            } catch (e: CancellationException) {
                call.cancel()
                throw e
            }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("Assistant returned an empty response.")
        }
    }.flowOn(Dispatchers.IO)
}
