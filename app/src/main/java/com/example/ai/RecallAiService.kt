package com.example.ai

import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.BuildConfig
import com.example.model.AiOrganizedResult
import com.example.model.AssistantMessage
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.util.TimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
private const val MAX_SEARCH_CANDIDATES = 150

private const val PLACEHOLDER_BAZAARLINK_KEY = "BAZAARLINK_API_KEY_DEFAULT_VALUE"

private const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"
private const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PLACEHOLDER_GEMINI_KEY = "GEMINI_API_KEY_DEFAULT_VALUE"

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/** One semantic search match: the memory id plus a short explanation. */
data class SemanticHit(val memoryId: String, val reason: String)

class RecallAiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build(),
    private val bazaarlinkService: BazaarlinkApiService = BazaarlinkServiceFactory.create(client)
) {

    private val organizerSystemInstruction =
        "You are Recall's calm AI organizer. Analyze quick user notes, thoughts, deadlines, and tasks. " +
            "Categorize accurately into URGENT, WORK, PERSONAL, IDEAS, REMINDERS, or PHOTOS_AND_WRITINGS. " +
            "Extract clean titles, concise tags, concrete subtasks, and infer a realistic future reminder ISO timestamp " +
            "only when the user mentions a time cue (e.g., 'later today', 'tomorrow morning', 'Friday 3pm', 'tonight', 'next week')."

    private val bazaarlinkOrganizerSystemInstruction =
        "$organizerSystemInstruction\n\n" +
            "Return ONLY a valid raw JSON object (no markdown fences or commentary) with these exact keys:\n" +
            "- \"title\": string (concise title, max 80 chars)\n" +
            "- \"category\": one of \"URGENT\", \"WORK\", \"PERSONAL\", \"IDEAS\", \"REMINDERS\", \"PHOTOS_AND_WRITINGS\"\n" +
            "- \"actionableTask\": boolean\n" +
            "- \"tags\": array of up to 4 short lowercase strings without #\n" +
            "- \"subtasks\": array of up to 5 concise actionable step strings, or [] if purely a thought\n" +
            "- \"suggestedReminderIso\": string in yyyy-MM-ddTHH:mm:ss local time if a time cue exists, otherwise \"\"\n" +
            "- \"suggestedReminderLabel\": short label like \"Today 5:00 PM\" if reminder inferred, otherwise \"\"\n" +
            "- \"aiNote\": one brief sentence explaining the organization or suggested next step (max 120 chars)"

    private val rankerSystemInstruction =
        "You rank a user's saved memories by how well they match a search query. Match by meaning, intent, " +
            "synonyms and time references (e.g. 'next week', 'urgent'), not only keywords. " +
            "Return ONLY a raw JSON object: {\"results\": [{\"id\": string, \"reason\": string}]} with at most 8 " +
            "entries ordered most to least relevant. Each id MUST be copied exactly from the list. " +
            "reason is one short sentence (max 100 chars). Return {\"results\": []} if nothing is relevant."

    private val assistantSystemInstruction =
        "You are Recall Assistant, a calm, concise personal memory & productivity companion. " +
            "Answer questions strictly grounded in the user's saved memories, tasks, reminders, and spaces provided in context. " +
            "Highlight overdue items clearly, suggest sensible prioritization when asked, and keep responses crisp, readable, and encouraging."

    private fun configuredBazaarlinkKey(): String? {
        val key = BuildConfig.BAZAARLINK_API_KEY.trim()
        return key.takeIf { it.isNotBlank() && it != PLACEHOLDER_BAZAARLINK_KEY }
    }

    private fun configuredGeminiKey(): String? {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        return key.takeIf { it.isNotBlank() && it != PLACEHOLDER_GEMINI_KEY }
    }

    private fun buildOrganizeSchemaJson(): JSONObject {
        val categoryEnum = JSONArray().apply {
            put("URGENT")
            put("WORK")
            put("PERSONAL")
            put("IDEAS")
            put("REMINDERS")
            put("PHOTOS_AND_WRITINGS")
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

    private fun extractOpenAiSseDeltaText(chunkJson: JSONObject): String {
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

    private suspend fun organizeWithBazaarlink(
        apiKey: String,
        userPrompt: String,
        systemText: String = bazaarlinkOrganizerSystemInstruction
    ): String {
        val authHeader = "Bearer $apiKey"
        val messages = listOf(
            BazaarlinkMessage(role = "system", content = systemText),
            BazaarlinkMessage(role = "user", content = userPrompt)
        )

        val primaryResponse = bazaarlinkService.createChatCompletion(
            authorization = authHeader,
            request = BazaarlinkChatRequest(
                model = BAZAARLINK_DEFAULT_MODEL,
                messages = messages,
                temperature = 0.2,
                stream = false,
                responseFormat = BazaarlinkResponseFormat(type = "json_object")
            )
        )

        val finalResponse = if (!primaryResponse.isSuccessful && primaryResponse.code() == 400) {
            val errBody = primaryResponse.errorBody()?.string()
            if (errBody?.contains("response_format", ignoreCase = true) == true ||
                errBody?.contains("json_object", ignoreCase = true) == true
            ) {
                bazaarlinkService.createChatCompletion(
                    authorization = authHeader,
                    request = BazaarlinkChatRequest(
                        model = BAZAARLINK_DEFAULT_MODEL,
                        messages = messages,
                        temperature = 0.2,
                        stream = false,
                        responseFormat = null
                    )
                )
            } else {
                throw IllegalStateException(parseApiErrorMessage("Bazaarlink", errBody, primaryResponse.code()))
            }
        } else {
            primaryResponse
        }

        if (!finalResponse.isSuccessful) {
            val errBody = finalResponse.errorBody()?.string()
            throw IllegalStateException(parseApiErrorMessage("Bazaarlink", errBody, finalResponse.code()))
        }

        val rawText = finalResponse.body()
            ?.choices
            ?.firstOrNull()
            ?.message
            ?.content
            .orEmpty()
            .trim()

        if (rawText.isBlank()) {
            throw IllegalStateException("Bazaarlink returned an empty organization result.")
        }

        return extractJsonObjectString(rawText)
    }

    private fun organizeWithGeminiBlocking(
        apiKey: String,
        userPrompt: String,
        systemText: String = organizerSystemInstruction,
        schema: JSONObject? = buildOrganizeSchemaJson()
    ): String {
        val payload = buildGeminiPayload(
            systemInstructionText = systemText,
            userPrompt = userPrompt,
            responseSchema = schema
        )
        val request = Request.Builder()
            .url("$GEMINI_API_BASE_URL/$DEFAULT_GEMINI_MODEL:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                val bodyText = response.body?.string()
                if (!response.isSuccessful) {
                    throw IllegalStateException(parseApiErrorMessage("Gemini API", bodyText, response.code))
                }
                val responseJson = JSONObject(
                    bodyText ?: throw IllegalStateException("Empty HTTP response from Gemini API.")
                )
                return extractGeminiCandidateText(responseJson).ifBlank {
                    throw IllegalStateException("Gemini API returned an empty organization result.")
                }
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        }
    }

    suspend fun organizeMemory(rawText: String, nowMillis: Long = System.currentTimeMillis()): Result<AiOrganizedResult> {
        return try {
            val bazaarlinkKey = configuredBazaarlinkKey()
            val geminiKey = configuredGeminiKey()

            if (bazaarlinkKey == null && geminiKey == null) {
                throw IllegalStateException(
                    "API key is not configured. Add BAZAARLINK_API_KEY (from api.bazaarlink.ai) or GEMINI_API_KEY in the Secrets panel."
                )
            }

            val currentLocalIso = TimeUtils.currentIsoLocalString(nowMillis)
            val prompt = """
                Current local date-time: $currentLocalIso
                User quick capture:
                "${rawText.trim()}"
                
                Organize this memory into structured JSON.
            """.trimIndent()

            val jsonString = withTimeout(45_000L) {
                withContext(Dispatchers.IO) {
                    if (bazaarlinkKey != null) {
                        try {
                            organizeWithBazaarlink(bazaarlinkKey, prompt)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (bazaarlinkErr: Exception) {
                            if (geminiKey != null) {
                                Log.w(TAG, "Bazaarlink organize failed; falling back to Gemini API", bazaarlinkErr)
                                organizeWithGeminiBlocking(geminiKey, prompt)
                            } else {
                                throw bazaarlinkErr
                            }
                        }
                    } else {
                        organizeWithGeminiBlocking(requireNotNull(geminiKey), prompt)
                    }
                }
            }

            Result.success(parseOrganizedResult(jsonString, rawText))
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

    /**
     * Ranks memories by meaning for a free-text query (semantic search). Returns at most 8 hits
     * in relevance order, each with a short reason. Only ids present in [memories] are returned.
     */
    suspend fun semanticSearch(
        query: String,
        memories: List<MemoryItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<List<SemanticHit>> {
        return try {
            val bazaarlinkKey = configuredBazaarlinkKey()
            val geminiKey = configuredGeminiKey()
            if (bazaarlinkKey == null && geminiKey == null) {
                throw IllegalStateException("Add BAZAARLINK_API_KEY or GEMINI_API_KEY to use AI search.")
            }

            val candidates = memories.take(MAX_SEARCH_CANDIDATES)
            if (candidates.isEmpty() || query.isBlank()) return Result.success(emptyList())

            val catalog = candidates.joinToString("\n") { m ->
                val body = m.content.replace("\n", " ").take(200)
                "id=${m.id} | title=${m.title.take(100)} | category=${m.categoryEnum.displayName} | " +
                    "tags=${m.tags.take(5).joinToString(",")} | status=${m.status} | note=$body"
            }
            val prompt = """
                Current local date-time: ${TimeUtils.currentIsoLocalString(nowMillis)}
                Search query: "${query.trim().take(300)}"
                Memories:
                $catalog
            """.trimIndent()

            val json = withTimeout(40_000L) {
                withContext(Dispatchers.IO) {
                    if (bazaarlinkKey != null) {
                        try {
                            organizeWithBazaarlink(bazaarlinkKey, prompt, rankerSystemInstruction)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (err: Exception) {
                            if (geminiKey != null) organizeWithGeminiBlocking(geminiKey, prompt, rankerSystemInstruction, null)
                            else throw err
                        }
                    } else {
                        organizeWithGeminiBlocking(requireNotNull(geminiKey), prompt, rankerSystemInstruction, null)
                    }
                }
            }

            val validIds = candidates.map { it.id }.toSet()
            val results = JSONObject(extractJsonObjectString(json)).optJSONArray("results") ?: JSONArray()
            val hits = (0 until results.length())
                .mapNotNull { i -> results.optJSONObject(i) }
                .mapNotNull { obj ->
                    val id = obj.optString("id")
                    if (id !in validIds) null
                    else SemanticHit(memoryId = id, reason = obj.optString("reason").take(120))
                }
                .distinctBy { it.memoryId }
                .take(8)
            Result.success(hits)
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("AI search timed out. Try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI semantic search failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateBriefingText(
        memories: List<MemoryItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<String> {
        return try {
            val bazaarlinkKey = configuredBazaarlinkKey()
            val geminiKey = configuredGeminiKey()

            if (bazaarlinkKey == null && geminiKey == null) {
                return Result.success("Add an API key in Secrets to activate personalized AI daily briefings.")
            }

            val overdue = memories.count { it.isOverdue(nowMillis) }
            val urgent = memories.count { it.categoryEnum == MemoryCategory.URGENT && it.statusEnum == MemoryStatus.ACTIVE }
            val active = memories.filter { it.statusEnum == MemoryStatus.ACTIVE }

            val prompt = """
                Today's date-time: ${TimeUtils.currentIsoLocalString(nowMillis)}
                Overdue items: $overdue
                Urgent items: $urgent
                Active tasks: ${active.take(10).joinToString { it.title }}
                
                Write ONE crisp, encouraging 1-2 sentence daily briefing recommendation for the user. Mention the top priority or recommend starting a focus block. Keep under 140 chars. No markdown.
            """.trimIndent()

            val text = withTimeout(30_000L) {
                withContext(Dispatchers.IO) {
                    if (bazaarlinkKey != null) {
                        try {
                            val res = bazaarlinkService.createChatCompletion(
                                authorization = "Bearer $bazaarlinkKey",
                                request = BazaarlinkChatRequest(
                                    messages = listOf(
                                        BazaarlinkMessage(role = "system", content = "You are Recall's concise morning AI coach. Keep advice to 1-2 sentences."),
                                        BazaarlinkMessage(role = "user", content = prompt)
                                    ),
                                    temperature = 0.4
                                )
                            )
                            res.body()?.choices?.firstOrNull()?.message?.content?.trim()
                                ?: throw IllegalStateException("Empty briefing from Bazaarlink")
                        } catch (e: Exception) {
                            if (geminiKey != null) {
                                val payload = buildGeminiPayload(
                                    systemInstructionText = "You are Recall's concise morning AI coach.",
                                    userPrompt = prompt
                                )
                                val req = Request.Builder()
                                    .url("$GEMINI_API_BASE_URL/$DEFAULT_GEMINI_MODEL:generateContent")
                                    .addHeader("x-goog-api-key", geminiKey)
                                    .addHeader("Content-Type", "application/json")
                                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                                    .build()
                                client.newCall(req).execute().use { response ->
                                    val body = response.body?.string() ?: ""
                                    extractGeminiCandidateText(JSONObject(body)).trim()
                                }
                            } else {
                                throw e
                            }
                        }
                    } else {
                        val payload = buildGeminiPayload(
                            systemInstructionText = "You are Recall's concise morning AI coach.",
                            userPrompt = prompt
                        )
                        val req = Request.Builder()
                            .url("$GEMINI_API_BASE_URL/$DEFAULT_GEMINI_MODEL:generateContent")
                            .addHeader("x-goog-api-key", requireNotNull(geminiKey))
                            .addHeader("Content-Type", "application/json")
                            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                            .build()
                        client.newCall(req).execute().use { response ->
                            val body = response.body?.string() ?: ""
                            extractGeminiCandidateText(JSONObject(body)).trim()
                        }
                    }
                }
            }

            Result.success(text.ifBlank { "You're all caught up! Choose any creative writing or project to focus on." })
        } catch (e: Exception) {
            Log.w(TAG, "Briefing generation failed, using fallback", e)
            Result.success("Focus on your top active task and start a timer to build momentum.")
        }
    }

    fun askAssistantStream(
        question: String,
        memories: List<MemoryItem>,
        recentHistory: List<AssistantMessage>,
        nowMillis: Long = System.currentTimeMillis()
    ): Flow<String> = flow {
        val bazaarlinkKey = configuredBazaarlinkKey()
        val geminiKey = configuredGeminiKey()

        if (bazaarlinkKey == null && geminiKey == null) {
            throw IllegalStateException(
                "API key is not configured. Add BAZAARLINK_API_KEY (from api.bazaarlink.ai) or GEMINI_API_KEY in the Secrets panel."
            )
        }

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
            if (bazaarlinkKey != null) {
                try {
                    streamFromBazaarlink(bazaarlinkKey, prompt) { chunkText ->
                        accumulated.append(chunkText)
                        emit(accumulated.toString())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (bazaarlinkErr: Exception) {
                    if (accumulated.isEmpty() && geminiKey != null) {
                        Log.w(TAG, "Bazaarlink stream failed before first token; falling back to Gemini API", bazaarlinkErr)
                        streamFromGemini(geminiKey, prompt) { chunkText ->
                            accumulated.append(chunkText)
                            emit(accumulated.toString())
                        }
                    } else {
                        throw bazaarlinkErr
                    }
                }
            } else {
                streamFromGemini(requireNotNull(geminiKey), prompt) { chunkText ->
                    accumulated.append(chunkText)
                    emit(accumulated.toString())
                }
            }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("Assistant returned an empty response.")
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun streamFromBazaarlink(
        apiKey: String,
        userPrompt: String,
        onChunk: suspend (String) -> Unit
    ) {
        val response = bazaarlinkService.streamChatCompletion(
            authorization = "Bearer $apiKey",
            request = BazaarlinkChatRequest(
                model = BAZAARLINK_DEFAULT_MODEL,
                messages = listOf(
                    BazaarlinkMessage(role = "system", content = assistantSystemInstruction),
                    BazaarlinkMessage(role = "user", content = userPrompt)
                ),
                temperature = 0.5,
                stream = true,
                responseFormat = null
            )
        )

        if (!response.isSuccessful) {
            val errBody = response.errorBody()?.string()
            throw IllegalStateException(parseApiErrorMessage("Bazaarlink", errBody, response.code()))
        }

        val body = response.body() ?: throw IllegalStateException("Empty stream body from Bazaarlink.")
        body.use { responseBody ->
            val reader = responseBody.charStream().buffered()
            val eventData = StringBuilder()

            while (true) {
                currentCoroutineContext().ensureActive()
                val line = reader.readLine() ?: break
                if (line.isBlank()) {
                    if (eventData.isNotEmpty()) {
                        val rawEvent = eventData.toString().trim()
                        eventData.setLength(0)
                        if (rawEvent != "[DONE]") {
                            val chunkJson = JSONObject(rawEvent)
                            val chunkText = extractOpenAiSseDeltaText(chunkJson)
                            if (chunkText.isNotEmpty()) {
                                onChunk(chunkText)
                            }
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
                val rawEvent = eventData.toString().trim()
                if (rawEvent != "[DONE]") {
                    val chunkJson = JSONObject(rawEvent)
                    val chunkText = extractOpenAiSseDeltaText(chunkJson)
                    if (chunkText.isNotEmpty()) {
                        onChunk(chunkText)
                    }
                }
            }
        }
    }

    private suspend fun streamFromGemini(
        apiKey: String,
        userPrompt: String,
        onChunk: suspend (String) -> Unit
    ) {
        val payload = buildGeminiPayload(
            systemInstructionText = assistantSystemInstruction,
            userPrompt = userPrompt
        )
        val request = Request.Builder()
            .url("$GEMINI_API_BASE_URL/$DEFAULT_GEMINI_MODEL:streamGenerateContent?alt=sse")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string()
                    throw IllegalStateException(parseApiErrorMessage("Gemini API", errorBody, response.code))
                }
                val body = response.body ?: throw IllegalStateException("Empty stream body from Gemini API.")
                val reader = body.charStream().buffered()
                val eventData = StringBuilder()

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) {
                        if (eventData.isNotEmpty()) {
                            val chunkJson = JSONObject(eventData.toString())
                            eventData.setLength(0)
                            val chunkText = extractGeminiCandidateText(chunkJson)
                            if (chunkText.isNotEmpty()) {
                                onChunk(chunkText)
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
                    val chunkText = extractGeminiCandidateText(chunkJson)
                    if (chunkText.isNotEmpty()) {
                        onChunk(chunkText)
                    }
                }
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        }
    }

    companion object {
        @VisibleForTesting
        internal fun extractJsonObjectString(raw: String): String {
            val trimmed = raw.trim()
            val fenceStripped = if (trimmed.startsWith("```")) {
                trimmed
                    .removePrefix("```json")
                    .removePrefix("```JSON")
                    .removePrefix("```")
                    .trimStart()
                    .let { body ->
                        val closingIdx = body.lastIndexOf("```")
                        if (closingIdx >= 0) body.substring(0, closingIdx) else body
                    }
                    .trim()
            } else {
                trimmed
            }

            val startIdx = fenceStripped.indexOf('{')
            val endIdx = fenceStripped.lastIndexOf('}')
            return if (startIdx >= 0 && endIdx > startIdx) {
                fenceStripped.substring(startIdx, endIdx + 1)
            } else {
                fenceStripped
            }
        }

        @VisibleForTesting
        internal fun parseOrganizedResult(jsonString: String, rawText: String): AiOrganizedResult {
            val json = JSONObject(extractJsonObjectString(jsonString))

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

            return AiOrganizedResult(
                title = title,
                category = category,
                actionableTask = actionableTask,
                tags = tags,
                subtasks = subtasks,
                suggestedReminderMillis = suggestedMillis,
                suggestedReminderLabel = suggestedLabel,
                aiNote = aiNote
            )
        }
    }
}
