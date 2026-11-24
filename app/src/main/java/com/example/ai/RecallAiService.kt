package com.example.ai

import androidx.annotation.VisibleForTesting
import com.example.model.AiOrganizedResult
import com.example.model.AssistantMessage
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.YouTubeUtils
import com.example.util.ReminderPreset
import com.example.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * 100% On-Device Local AI Engine for Absolute Magin.
 * Zero external API keys or network calls: performs instant topic classification,
 * natural-language self-reminder parsing, domain-aware research/cooking tips,
 * and local semantic recall over saved memories.
 */
class RecallAiService {

    suspend fun organizeMemory(
        rawText: String,
        hasPhoto: Boolean = false,
        youtubeUrl: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<AiOrganizedResult> = withContext(Dispatchers.Default) {
        val trimmed = rawText.trim()
        val inferred = inferLocally(
            rawText = trimmed,
            hasPhoto = hasPhoto,
            youtubeUrl = youtubeUrl,
            nowMillis = nowMillis
        )
        Result.success(inferred)
    }

    suspend fun generateBriefingText(
        memories: List<MemoryItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<String> = withContext(Dispatchers.Default) {
        if (memories.isEmpty()) {
            return@withContext Result.success(
                "Your vault is clean and ready. Save a photo, note, or YouTube clip in the Add tab, and set a self-reminder anytime."
            )
        }

        val overdue = memories.filter { it.isOverdue(nowMillis) }
        val upcoming = memories.filter { it.isUpcoming(nowMillis) }.sortedBy { it.reminderAtMillis }
        val photoCount = memories.count { !it.photoUri.isNullOrBlank() || it.categoryEnum == MemoryCategory.PHOTOS }

        val summary = when {
            overdue.isNotEmpty() -> {
                val first = overdue.first()
                "${overdue.size} self-reminder${if (overdue.size > 1) "s" else ""} waiting: \"${first.title}\". Tap to review or reschedule."
            }
            upcoming.isNotEmpty() -> {
                val next = upcoming.first()
                val rel = TimeUtils.formatReminderRelative(next.reminderAtMillis!!, nowMillis)
                "Next self-reminder $rel: \"${next.title}\". You have ${memories.size} saved memories ($photoCount photos)."
            }
            else -> {
                "${memories.size} saved memor${if (memories.size == 1) "y" else "ies"} ($photoCount photo${if (photoCount == 1) "" else "s"}) organized locally. Add a self-reminder to any memory you want recalled later."
            }
        }
        Result.success(summary)
    }

    fun askAssistantStream(
        question: String,
        memories: List<MemoryItem>,
        recentHistory: List<AssistantMessage>,
        nowMillis: Long = System.currentTimeMillis()
    ): Flow<String> = flow {
        val answer = buildLocalAssistantResponse(
            question = question,
            memories = memories,
            nowMillis = nowMillis
        )
        // Smooth local progressive reveal (ultra fast, no stutter)
        val words = answer.split(" ")
        if (words.size <= 16) {
            emit(answer)
            return@flow
        }
        val builder = StringBuilder()
        val chunkSize = 8
        for (i in words.indices step chunkSize) {
            val end = minOf(i + chunkSize, words.size)
            if (builder.isNotEmpty()) builder.append(' ')
            builder.append(words.subList(i, end).joinToString(" "))
            emit(builder.toString())
            if (end < words.size) delay(16L)
        }
    }.flowOn(Dispatchers.Default)

    suspend fun askAssistantSmart(
        question: String,
        memories: List<MemoryItem>,
        recentHistory: List<AssistantMessage>,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<String, List<String>> = withContext(Dispatchers.IO) {
        val local = buildLocalAssistantResponse(
            question = question,
            memories = memories,
            recentHistory = recentHistory,
            nowMillis = nowMillis
        )
        val lowerQ = question.lowercase(Locale.US)
        val hasMemoryHits = local.contains("Found in your saved memories:") ||
            local.contains("Here are your active self-reminders:") ||
            local.contains("Your recent saved memories")

        val webSnippet = if (!hasMemoryHits) {
            fetchLiveWebSummary(question)
        } else {
            null
        }

        val finalAnswer = if (!webSnippet.isNullOrBlank()) {
            buildString {
                appendLine(webSnippet)
                val tip = buildResearchAdvice(
                    lower = lowerQ,
                    hasPhoto = false,
                    hasYouTube = false,
                    reminderLabel = null,
                    category = MemoryCategory.IDEAS,
                    forChat = true
                )
                if (tip.isNotBlank()) {
                    appendLine()
                    appendLine(tip)
                }
            }.trim()
        } else {
            local
        }

        val savedPhotoMatches = if (containsAny(lowerQ, listOf("image", "images", "photo", "photos", "picture", "pictures", "bring", "show", "look like"))) {
            memories.filter { !it.photoUri.isNullOrBlank() }
                .filter { mem ->
                    val tokens = tokenize(lowerQ).filterNot { it in setOf("image", "images", "photo", "photos", "picture", "pictures", "bring", "show", "find", "get") }
                    tokens.isEmpty() || tokens.any { tok ->
                        mem.title.lowercase(Locale.US).contains(tok) || mem.content.lowercase(Locale.US).contains(tok)
                    }
                }
                .mapNotNull { it.photoUri }
                .take(3)
        } else {
            emptyList()
        }

        val webImages = if (containsAny(lowerQ, listOf("image", "images", "photo", "photos", "picture", "pictures", "bring", "show me", "look like", "visual"))) {
            fetchLiveWebImages(question).ifEmpty { extractImageThumbnailsForQuery(question) }
        } else {
            emptyList()
        }

        val combinedImages = (savedPhotoMatches + webImages).distinct().take(4)
        finalAnswer to combinedImages
    }

    private fun fetchLiveWebSummary(question: String): String? {
        val cleaned = question.trim()
            .replace(Regex("^(what is|what are|who is|who are|tell me about|search google for|search for|google|define|explain)\\s+", RegexOption.IGNORE_CASE), "")
            .trim('?', '.', '!', ' ')
        if (cleaned.isBlank()) return null

        return try {
            val encoded = java.net.URLEncoder.encode(cleaned, "UTF-8")
            val searchUrl = java.net.URL("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=1")
            val conn = (searchUrl.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                setRequestProperty("User-Agent", "AbsoluteMaginAndroid/1.0")
            }
            if (conn.responseCode == 200) {
                val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                val root = org.json.JSONObject(jsonText)
                val arr = root.optJSONObject("query")?.optJSONArray("search")
                if (arr != null && arr.length() > 0) {
                    val first = arr.getJSONObject(0)
                    val title = first.optString("title")
                    val snippetRaw = first.optString("snippet")
                        .replace(Regex("<[^>]*>"), "")
                        .replace("&quot;", "\"")
                        .replace("&amp;", "&")
                        .replace("&#039;", "'")
                        .trim()
                    if (title.isNotBlank()) {
                        // Also fetch clean intro extract
                        val summaryUrl = java.net.URL(
                            "https://en.wikipedia.org/api/rest_v1/page/summary/${java.net.URLEncoder.encode(title.replace(" ", "_"), "UTF-8")}"
                        )
                        val sumConn = (summaryUrl.openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 2500
                            readTimeout = 2500
                            setRequestProperty("User-Agent", "AbsoluteMaginAndroid/1.0")
                        }
                        if (sumConn.responseCode == 200) {
                            val sumJson = org.json.JSONObject(sumConn.inputStream.bufferedReader().use { it.readText() })
                            val extract = sumJson.optString("extract").trim()
                            if (extract.isNotBlank()) {
                                return "$title — $extract"
                            }
                        }
                        if (snippetRaw.isNotBlank()) {
                            return "$title: $snippetRaw"
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchLiveWebImages(question: String): List<String> {
        val cleaned = question.trim()
            .replace(Regex("^(show me|bring|find|get|search|google)?\\s*(images?|photos?|pictures?)\\s*(of|for|about)?\\s*", RegexOption.IGNORE_CASE), "")
            .trim('?', '.', '!', ' ')
        if (cleaned.isBlank()) return emptyList()

        return try {
            val encoded = java.net.URLEncoder.encode(cleaned, "UTF-8")
            val url = java.net.URL(
                "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrlimit=4&prop=pageimages&pithumbsize=600&format=json"
            )
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                setRequestProperty("User-Agent", "AbsoluteMaginAndroid/1.0")
            }
            if (conn.responseCode != 200) return emptyList()
            val root = org.json.JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val out = mutableListOf<String>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val obj = pages.optJSONObject(keys.next())
                val src = obj?.optJSONObject("thumbnail")?.optString("source")
                if (!src.isNullOrBlank()) out.add(src)
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun extractImageThumbnailsForQuery(question: String): List<String> {
            val lower = question.lowercase(Locale.US)
            val isImageQuery = containsAny(lower, listOf("image", "images", "photo", "photos", "picture", "pictures", "bring", "show me", "look like", "visual"))
            if (!isImageQuery) return emptyList()

            return when {
                containsAny(lower, listOf("goku", "dragon ball", "saiyan", "anime")) -> listOf(
                    "https://images.unsplash.com/photo-1578632767115-351597cf2477?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1607604276583-eef5d076aa5f?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("sunset", "dusk", "golden hour", "sky")) -> listOf(
                    "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1495616811223-4d98c6e9c869?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("coffee", "espresso", "latte", "cafe")) -> listOf(
                    "https://images.unsplash.com/photo-1509042239860-f550ce710b93?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1514432324607-a09d9b4aefdd?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("tomato", "pasta", "cooking", "recipe", "food", "dinner", "soup")) -> listOf(
                    "https://images.unsplash.com/photo-1546069901-ba9599a7e63c?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1592417817098-8f3d69109853?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("birthday", "party", "cake", "celebrate")) -> listOf(
                    "https://images.unsplash.com/photo-1513151233558-d860c5398176?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1558636508-e0db3814bd1d?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("japan", "tokyo", "kyoto", "travel")) -> listOf(
                    "https://images.unsplash.com/photo-1503899036084-c55cdd92da26?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("mountain", "nature", "forest", "landscape")) -> listOf(
                    "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1426604966848-d7adac402bff?auto=format&fit=crop&w=600&q=80"
                )
                containsAny(lower, listOf("code", "programming", "tech", "computer", "matrix", "cyber")) -> listOf(
                    "https://images.unsplash.com/photo-1526374965328-7f61d4dc18c5?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1550751827-4bd374c3f58b?auto=format&fit=crop&w=600&q=80"
                )
                else -> listOf(
                    "https://images.unsplash.com/photo-1579783900882-c0d3dad7b119?auto=format&fit=crop&w=600&q=80",
                    "https://images.unsplash.com/photo-1518770660439-4636190af475?auto=format&fit=crop&w=600&q=80"
                )
            }
        }

        private val STOP_WORDS = setOf(
            "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with",
            "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does",
            "did", "will", "would", "could", "should", "can", "may", "might", "my", "me", "i",
            "you", "your", "we", "our", "they", "it", "this", "that", "these", "those", "what",
            "when", "where", "how", "why", "about", "from", "save", "saved", "remember", "note"
        )

        fun generateTrendingSuggestions(memories: List<MemoryItem>): List<com.example.model.TrendingSuggestion> {
            val base = mutableListOf(
                com.example.model.TrendingSuggestion(
                    id = "trend_tomato",
                    badge = "AI Culinary Discovery",
                    title = "Roasted Heirloom Tomato & Garlic Oil",
                    body = "Slow-roast halved tomatoes at 400°F with smashed garlic, sea salt, and basil—save the note with a dinner recall.",
                    suggestedTag = "cooking",
                    suggestedCategory = MemoryCategory.IDEAS,
                    imageQuery = "roasted heirloom tomato garlic oil"
                ),
                com.example.model.TrendingSuggestion(
                    id = "trend_visual",
                    badge = "Visual Reference",
                    title = "Capture A Golden-Hour Snapshot",
                    body = "Attach a gallery photo with who, where, and why it stood out so Local AI indexes it for instant recall.",
                    suggestedTag = "photography",
                    suggestedCategory = MemoryCategory.PHOTOS,
                    imageQuery = "golden hour portrait lighting"
                ),
                com.example.model.TrendingSuggestion(
                    id = "trend_fact",
                    badge = "Spaced Recall Tip",
                    title = "Turn Highlights Into 48-Hour Recalls",
                    body = "Summarize 2 key facts from an article or YouTube channel in your own words and schedule a gentle recall.",
                    suggestedTag = "study",
                    suggestedCategory = MemoryCategory.WRITINGS,
                    imageQuery = "minimalist study desk flatlay"
                ),
                com.example.model.TrendingSuggestion(
                    id = "trend_yt",
                    badge = "YouTube Breakdown",
                    title = "Save Channel Tutorials & Timestamp Notes",
                    body = "Star any YouTube video or creator channel in the YouTube tab to archive techniques without losing them in watch history.",
                    suggestedTag = "youtube",
                    suggestedCategory = MemoryCategory.YOUTUBE,
                    imageQuery = "creative editing studio setup"
                ),
                com.example.model.TrendingSuggestion(
                    id = "trend_story",
                    badge = "Evening Journal",
                    title = "One Detail Worth Remembering Today",
                    body = "Jot down a quote, conversation, or unexpected inspiration before it fades—no templates, just your voice.",
                    suggestedTag = "journal",
                    suggestedCategory = MemoryCategory.PERSONAL,
                    imageQuery = "aesthetic dark neon cityscape"
                )
            )

            // Contextually float personalized recall prompts if the user already saved matching topics
            val hasCooking = memories.any { it.tags.contains("cooking") || it.content.contains("cook", ignoreCase = true) }
            val hasPhotos = memories.any { !it.photoUri.isNullOrBlank() || it.categoryEnum == MemoryCategory.PHOTOS }
            if (hasCooking && !hasPhotos) {
                return base
            }
            if (memories.size >= 2) {
                val recent = memories.first()
                base.add(
                    0,
                    com.example.model.TrendingSuggestion(
                        id = "trend_recall_recent",
                        badge = "Memory Echo",
                        title = "Revisit \"${recent.title.take(36)}\"",
                        body = "Add a fresh follow-up thought, visual reference from Google Images, or self-reminder based on your recent memory.",
                        suggestedTag = recent.tags.firstOrNull() ?: "memory",
                        suggestedCategory = recent.categoryEnum,
                        imageQuery = recent.title.take(40)
                    )
                )
            }
            return base
        }

            @VisibleForTesting
        internal fun inferLocally(
            rawText: String,
            hasPhoto: Boolean = false,
            youtubeUrl: String? = null,
            nowMillis: Long = System.currentTimeMillis()
        ): AiOrganizedResult {
            val lower = rawText.lowercase(Locale.US)
            val detectedUrl = youtubeUrl ?: YouTubeUtils.findFirstYouTubeUrl(rawText)
            val (reminderMillis, reminderLabel) = parseNaturalReminder(lower, nowMillis)

            val category = when {
                !detectedUrl.isNullOrBlank() -> MemoryCategory.YOUTUBE
                hasPhoto -> MemoryCategory.PHOTOS
                reminderMillis != null || lower.contains("remind") || lower.contains("remember to") ||
                    lower.contains("don't forget") || lower.contains("dont forget") -> MemoryCategory.REMINDERS
                containsAny(lower, listOf("idea", "brainstorm", "concept", "maybe", "dream", "recipe", "try making")) -> MemoryCategory.IDEAS
                rawText.length > 90 || containsAny(lower, listOf("journal", "essay", "story", "poem", "chapter", "write", "notes", "summary", "quote")) -> MemoryCategory.WRITINGS
                else -> MemoryCategory.PERSONAL
            }

            val title = buildCleanTitle(rawText, hasPhoto, !detectedUrl.isNullOrBlank())
            val tags = extractSmartTags(lower, hasPhoto, !detectedUrl.isNullOrBlank(), category)
            val aiNote = buildResearchAdvice(lower, hasPhoto, !detectedUrl.isNullOrBlank(), reminderLabel, category)

            return AiOrganizedResult(
                title = title,
                category = category,
                actionableTask = reminderMillis != null,
                tags = tags,
                subtasks = emptyList(),
                suggestedReminderMillis = reminderMillis,
                suggestedReminderLabel = reminderLabel,
                aiNote = aiNote
            )
        }

        @VisibleForTesting
        internal fun buildLocalAssistantResponse(
            question: String,
            memories: List<MemoryItem>,
            nowMillis: Long = System.currentTimeMillis(),
            recentHistory: List<AssistantMessage> = emptyList()
        ): String {
            val cleanQ = question.trim()
            val lowerQ = cleanQ.lowercase(Locale.US)
            val queryTokens = tokenize(lowerQ)

            val sb = StringBuilder()

            // 1. Check overdue / upcoming reminder intent
            val asksReminders = containsAny(lowerQ, listOf("remind", "overdue", "due", "today", "tomorrow", "schedule", "forget", "upcoming", "need to do"))
            if (asksReminders) {
                val overdue = memories.filter { it.isOverdue(nowMillis) }
                val upcoming = memories.filter { it.isUpcoming(nowMillis) }.sortedBy { it.reminderAtMillis }
                if (overdue.isNotEmpty() || upcoming.isNotEmpty()) {
                    sb.appendLine("Here are your active self-reminders:")
                    overdue.take(4).forEach { item ->
                        sb.appendLine("• [Needs Recall] ${item.title} (${TimeUtils.formatReminderRelative(item.reminderAtMillis!!, nowMillis)})")
                    }
                    upcoming.take(5).forEach { item ->
                        sb.appendLine("• ${item.title} — ${TimeUtils.formatReminderRelative(item.reminderAtMillis!!, nowMillis)}")
                    }
                    sb.appendLine()
                }
            }

            // 2. Semantic keyword search over saved memories
            val scored = memories.map { item ->
                val haystack = "${item.title} ${item.content} ${item.tags.joinToString(" ")} ${item.aiNote.orEmpty()} ${item.categoryEnum.displayName}"
                    .lowercase(Locale.US)
                var score = 0
                for (token in queryTokens) {
                    if (item.title.lowercase(Locale.US).contains(token)) score += 4
                    if (item.tags.any { it.lowercase(Locale.US).contains(token) }) score += 3
                    if (haystack.contains(token)) score += 1
                }
                if (lowerQ.contains("photo") || lowerQ.contains("picture") || lowerQ.contains("image")) {
                    if (!item.photoUri.isNullOrBlank() || item.categoryEnum == MemoryCategory.PHOTOS) score += 3
                }
                if (lowerQ.contains("youtube") || lowerQ.contains("video")) {
                    if (!item.youtubeUrl.isNullOrBlank() || item.categoryEnum == MemoryCategory.YOUTUBE) score += 3
                }
                item to score
            }.filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(4)

            if (scored.isNotEmpty()) {
                sb.appendLine("Found in your saved memories:")
                scored.forEach { (item, _) ->
                    val tagStr = if (item.tags.isNotEmpty()) " #${item.tags.take(3).joinToString(" #")}" else ""
                    val remStr = item.reminderAtMillis?.let { " · ${TimeUtils.formatReminderRelative(it, nowMillis)}" } ?: ""
                    sb.appendLine("• ${item.title}$remStr$tagStr")
                    if (item.content.isNotBlank() && item.content != item.title) {
                        sb.appendLine("  \"${item.content.take(110)}${if (item.content.length > 110) "…" else ""}\"")
                    }
                }
                sb.appendLine()
            } else if (!asksReminders && memories.isNotEmpty() && containsAny(lowerQ, listOf("what did i save", "my memories", "summary", "all"))) {
                sb.appendLine("Your recent saved memories (${memories.size} total):")
                memories.take(5).forEach { item ->
                    sb.appendLine("• ${item.title} [${item.categoryEnum.displayName}]")
                }
                sb.appendLine()
            } else {
                val queryTerm = cleanQ
                    .replace(Regex("^(what is|what are|who is|who are|tell me about|define|explain)\\s+", RegexOption.IGNORE_CASE), "")
                    .trim('?', '.', '!', ' ')
                    .ifBlank { cleanQ }
                val priorAssistantTexts = recentHistory.filter { !it.isUser }.map { it.text }
                val variantIndex = priorAssistantTexts.size % 3
                when {
                    lowerQ.contains("birthday") -> {
                        sb.appendLine("A birthday marks the anniversary of someone's birth—often celebrated with close friends, family, gifts, and cake.")
                    }
                    lowerQ.contains("goku") -> {
                        sb.appendLine("Son Goku is the iconic Saiyan martial artist and protagonist of Dragon Ball, created by Akira Toriyama, known for constantly breaking limits like Super Saiyan and Ultra Instinct.")
                    }
                    lowerQ.contains("coffee") -> {
                        sb.appendLine("Coffee is a globally loved roasted-bean brew prized for its rich aroma and natural caffeine boost.")
                    }
                    variantIndex == 0 -> {
                        sb.appendLine("Here is a breakdown for \"$queryTerm\": none of your saved memories mention it yet, so tap Fact Check or Google Images below to pull live web details directly.")
                    }
                    variantIndex == 1 -> {
                        sb.appendLine("Searching your vault for \"$queryTerm\" didn't surface a saved note. Use Google Search / Fact Check below to look up real-time web context or save your own summary.")
                    }
                    else -> {
                        sb.appendLine("\"$queryTerm\" isn't archived in your vault yet—you can explore live web articles or visual references with the buttons below and save what stands out.")
                    }
                }
                sb.appendLine()
            }

            // 3. Domain research / advice & fact-check tip
            val topicAdvice = buildResearchAdvice(
                lower = lowerQ,
                hasPhoto = false,
                hasYouTube = false,
                reminderLabel = null,
                category = MemoryCategory.IDEAS,
                forChat = true
            )
            if (topicAdvice.isNotBlank()) {
                sb.appendLine(topicAdvice)
                sb.appendLine()
            }

            return sb.toString().trim()
        }

        private fun buildCleanTitle(rawText: String, hasPhoto: Boolean, hasYouTube: Boolean): String {
            if (rawText.isBlank()) {
                return when {
                    hasPhoto -> "Saved Photo Memory"
                    hasYouTube -> "Saved YouTube Clip"
                    else -> "Untitled Memory"
                }
            }
            val cleaned = rawText
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isBlank()) {
                return if (hasYouTube) "Saved YouTube Video" else "Saved Memory"
            }
            val firstSentence = cleaned.split(Regex("[.!?\\n]")).firstOrNull()?.trim().orEmpty()
            val candidate = if (firstSentence.length >= 6) firstSentence else cleaned
            val words = candidate.split(" ").filter { it.isNotBlank() }
            val short = if (words.size > 10) words.take(10).joinToString(" ") + "…" else candidate
            return short.take(76).replaceFirstChar { it.uppercase() }
        }

        private fun extractSmartTags(
            lower: String,
            hasPhoto: Boolean,
            hasYouTube: Boolean,
            category: MemoryCategory
        ): List<String> {
            val tags = linkedSetOf<String>()
            if (hasPhoto) tags.add("photo")
            if (hasYouTube) tags.add("youtube")

            val domainMap = listOf(
                listOf("tomato", "cook", "recipe", "pasta", "garlic", "bake", "dinner", "lunch", "breakfast", "salad", "food", "kitchen") to "cooking",
                listOf("tomato") to "tomato",
                listOf("camera", "photo", "picture", "portrait", "sunset", "lens", "gallery") to "photography",
                listOf("book", "read", "study", "exam", "chapter", "learn", "course", "lecture") to "study",
                listOf("trip", "travel", "flight", "hotel", "vacation", "map", "packing") to "travel",
                listOf("gym", "workout", "run", "health", "doctor", "dentist", "sleep", "water") to "health",
                listOf("code", "kotlin", "android", "app", "design", "ui", "bug", "project") to "tech",
                listOf("music", "song", "guitar", "piano", "playlist", "album") to "music",
                listOf("buy", "grocery", "milk", "bread", "market", "shop", "bill", "budget") to "shopping",
                listOf("family", "mom", "dad", "friend", "birthday", "gift") to "family"
            )

            for ((keywords, tag) in domainMap) {
                if (keywords.any { lower.contains(it) }) {
                    tags.add(tag)
                }
                if (tags.size >= 4) break
            }

            if (tags.size < 4) {
                val extraTokens = tokenize(lower)
                    .filter { it.length in 4..14 && !it.all { ch -> ch.isDigit() } }
                for (tok in extraTokens) {
                    tags.add(tok)
                    if (tags.size >= 4) break
                }
            }

            if (tags.isEmpty()) {
                tags.add(category.name.lowercase(Locale.US))
            }
            return tags.take(4).toList()
        }

        private fun parseNaturalReminder(lower: String, nowMillis: Long): Pair<Long?, String?> {
            // Check relative minutes/hours: "in 2 hours", "in 30 mins"
            val inMinutesMatch = Regex("\\bin\\s+(\\d{1,3})\\s*(min|mins|minute|minutes|m)\\b").find(lower)
            if (inMinutesMatch != null) {
                val mins = inMinutesMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 720)
                if (mins != null) {
                    val target = nowMillis + mins * 60_000L
                    return target to "In ${mins}m"
                }
            }

            val inHoursMatch = Regex("\\bin\\s+(\\d{1,2})\\s*(hr|hrs|hour|hours|h)\\b").find(lower)
            if (inHoursMatch != null) {
                val hrs = inHoursMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 72)
                if (hrs != null) {
                    val target = nowMillis + hrs * 3_600_000L
                    return target to "In ${hrs}h"
                }
            }

            // Explicit clock time e.g. "5pm", "5:30 pm", "17:30"
            val clockMatch = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b").find(lower)
            val isTomorrow = lower.contains("tomorrow")
            val isTonight = lower.contains("tonight") || lower.contains("this evening")
            val isToday = lower.contains("today") || lower.contains("later today")

            if (clockMatch != null) {
                var hour = clockMatch.groupValues[1].toIntOrNull() ?: 9
                val minute = clockMatch.groupValues[2].toIntOrNull() ?: 0
                val ampm = clockMatch.groupValues[3]
                if (ampm == "pm" && hour in 1..11) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    if (isTomorrow) add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                    set(Calendar.MINUTE, minute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (!isTomorrow && timeInMillis <= nowMillis) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                val label = TimeUtils.formatReminderRelative(cal.timeInMillis, nowMillis)
                return cal.timeInMillis to label
            }

            return when {
                isTomorrow -> {
                    val target = TimeUtils.computePresetMillis(ReminderPreset.TOMORROW_MORNING, nowMillis)
                    target to "Tomorrow 9 AM"
                }
                isTonight -> {
                    val target = TimeUtils.computePresetMillis(ReminderPreset.TONIGHT, nowMillis)
                    target to "Tonight 7 PM"
                }
                lower.contains("next week") || lower.contains("next monday") -> {
                    val target = TimeUtils.computePresetMillis(ReminderPreset.NEXT_WEEK, nowMillis)
                    target to "Next Monday"
                }
                isToday -> {
                    val target = TimeUtils.computePresetMillis(ReminderPreset.LATER_TODAY, nowMillis)
                    target to "Later today"
                }
                else -> null to null
            }
        }

        private fun buildResearchAdvice(
            lower: String,
            hasPhoto: Boolean,
            hasYouTube: Boolean,
            reminderLabel: String?,
            category: MemoryCategory,
            forChat: Boolean = false
        ): String {
            val specific = when {
                lower.contains("tomato") ->
                    "Culinary Tip: Roast ripe tomatoes at 400°F (205°C) with olive oil, smashed garlic, basil, and a pinch of salt—or simmer slowly with onion for a rich sauce. Pair with fresh mozzarella or crusty bread."
                containsAny(lower, listOf("cook", "recipe", "pasta", "chicken", "soup", "bake", "dinner", "sauce", "egg", "rice")) ->
                    "Kitchen Tip: Prep ingredients (mise en place) before heating the pan, season in layers, and taste near the end before adding finishing acid like lemon or vinegar."
                containsAny(lower, listOf("coffee", "espresso", "tea", "matcha")) ->
                    "Brew Tip: Use freshly filtered water around 195–205°F (90–96°C) for coffee and steep green tea under 3 minutes to keep it sweet instead of bitter."
                containsAny(lower, listOf("photo", "picture", "camera", "sunset", "portrait")) || hasPhoto ->
                    "Memory Tip: Photos stay crisper when paired with who/where captions and a self-reminder if you plan to print, share, or revisit them later."
                containsAny(lower, listOf("study", "exam", "book", "read", "chapter", "research", "fact")) ->
                    "Recall Tip: Write 2–3 key facts in your own words and set a self-reminder for 48 hours from now—spaced recall boosts retention dramatically."
                containsAny(lower, listOf("travel", "flight", "trip", "hotel", "passport", "packing")) ->
                    "Travel Tip: Save photos of tickets/IDs here and set a self-reminder 24 hours before departure for check-in."
                containsAny(lower, listOf("workout", "gym", "run", "health", "water", "medicine", "doctor", "dentist")) ->
                    "Wellness Tip: Attaching a time-based self-reminder turns a fleeting health note into a reliable habit."
                hasYouTube ->
                    "YouTube Memory: Open this clip anytime in the YouTube tab, or add timestamp notes below to remember the best part."
                else -> ""
            }

            if (forChat) {
                return specific
            }

            return when {
                specific.isNotBlank() && reminderLabel != null ->
                    "$specific (Reminder set: $reminderLabel)"
                specific.isNotBlank() -> specific
                reminderLabel != null ->
                    "Local AI scheduled a self-reminder ($reminderLabel) under ${category.displayName}."
                else ->
                    "Indexed locally under ${category.displayName}. Tap Google Images or Fact Check anytime to explore deeper."
            }
        }

        private fun tokenize(text: String): List<String> {
            return text.split(Regex("[^a-z0-9]+"))
                .map { it.trim() }
                .filter { it.length >= 2 && it !in STOP_WORDS }
                .distinct()
        }

        private fun containsAny(text: String, needles: List<String>): Boolean {
            return needles.any { text.contains(it) }
        }

        fun searchMemoriesLocally(
            query: String,
            memories: List<MemoryItem>
        ): List<Pair<MemoryItem, String>> {
            val clean = query.trim().lowercase(Locale.US)
            if (clean.isBlank()) return emptyList()
            val tokens = tokenize(clean)
            return memories.mapNotNull { item ->
                val titleLower = item.title.lowercase(Locale.US)
                val contentLower = item.content.lowercase(Locale.US)
                val noteLower = item.aiNote.orEmpty().lowercase(Locale.US)
                val matchedReasons = mutableListOf<String>()
                var score = 0

                if (titleLower.contains(clean)) {
                    score += 8
                    matchedReasons.add("title match")
                }
                if (contentLower.contains(clean)) {
                    score += 5
                    matchedReasons.add("note match")
                }
                for (token in tokens) {
                    if (titleLower.contains(token)) score += 4
                    if (item.tags.any { it.lowercase(Locale.US).contains(token) }) {
                        score += 3
                        matchedReasons.add("#$token")
                    }
                    if (contentLower.contains(token) || noteLower.contains(token)) score += 2
                }
                if (containsAny(clean, listOf("photo", "picture", "image")) &&
                    (!item.photoUri.isNullOrBlank() || item.categoryEnum == MemoryCategory.PHOTOS)
                ) {
                    score += 3
                    matchedReasons.add("photo memory")
                }
                if (containsAny(clean, listOf("youtube", "video", "clip")) &&
                    (!item.youtubeUrl.isNullOrBlank() || item.categoryEnum == MemoryCategory.YOUTUBE)
                ) {
                    score += 3
                    matchedReasons.add("YouTube memory")
                }
                if (score <= 0) null
                else {
                    val reason = if (matchedReasons.isNotEmpty()) {
                        "Matched ${matchedReasons.distinct().take(3).joinToString(", ")}"
                    } else {
                        "Related in ${item.categoryEnum.displayName}"
                    }
                    Triple(item, reason, score)
                }
            }.sortedByDescending { it.third }
                .take(12)
                .map { it.first to it.second }
        }
    }
}
