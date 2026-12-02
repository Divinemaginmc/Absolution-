package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * One meme, GIF, or picture that can be sent to a chat.
 * [thumb] is a lightweight preview used by the grid — the full [url] is sent when tapped.
 */
data class MemeItem(
    val url: String,
    val title: String,
    val source: String,
    val thumb: String? = null,
    val aspect: Float? = null,
    val score: Int = 0,
    val createdUtc: Long = 0L
) {
    val isGif: Boolean get() = url.substringBefore('?').lowercase().endsWith(".gif")
    val gridUrl: String get() = thumb ?: url
}

enum class MemeCategory(val label: String, val subreddit: String, val googleHint: String) {
    TRENDING("Trending", "memes", "funny trending memes"),
    CLASSICS("Classics", "AdviceAnimals", "classic reaction memes"),
    GAMING("Gaming", "gamingmemes", "gaming memes"),
    ANIME("Anime", "animemes", "anime memes"),
    DANK("Dank", "dankmemes", "dank memes"),
    WHOLESOME("Wholesome", "wholesomememes", "wholesome memes")
}

enum class NonMemeCategory(val label: String, val query: String) {
    TRENDING("Trending", "aesthetic reaction gif"),
    GIFS("Reaction GIFs", "reaction gif"),
    ANIME_ART("Anime Art", "anime aesthetic art"),
    GAMING("Gaming", "gaming wallpaper art"),
    AESTHETIC("Aesthetic", "neon cyberpunk aesthetic"),
    NATURE("Photography", "cinematic nature photography")
}

enum class MemeSortMode(val label: String) {
    RELEVANCE("Best"),
    TOP("Top"),
    NEW("Newest"),
    GIFS_FIRST("GIFs"),
    SHUFFLE("Shuffle")
}

/**
 * Keyless meme + image + GIF feed powered by Google Images, Bing Images, Reddit, Openverse,
 * meme-api, and Imgflip. Supports both Meme Mode and Non-Meme Mode plus sorting & pagination.
 */
object MemeFeed {
    private const val TAG = "MemeFeed"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 20 })
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile private var cacheDir: File? = null
    private val memory = ConcurrentHashMap<MemeCategory, List<MemeItem>>()
    private val afterByCategory = ConcurrentHashMap<MemeCategory, String>()
    private val pageCounter = ConcurrentHashMap<MemeCategory, AtomicInteger>()

    fun attach(context: Context) {
        if (cacheDir == null) cacheDir = File(context.applicationContext.cacheDir, "meme_feed").apply { mkdirs() }
    }

    fun isDirectImage(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.startsWith("http")) return false
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") ||
            path.endsWith(".webp") || path.endsWith(".gif")
    }

    private fun get(url: String, accept: String = "application/json"): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", accept)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.d(TAG, "HTTP ${response.code} for $url")
                    null
                } else {
                    response.body?.string()
                }
            }
        }.getOrNull()
    }

    // ------------------------------------------------------------------ instant cache

    fun cached(category: MemeCategory): List<MemeItem> {
        memory[category]?.let { if (it.isNotEmpty()) return it }
        val file = cacheDir?.let { File(it, "${category.name.lowercase()}.json") } ?: return emptyList()
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                MemeItem(
                    url = o.optString("u"),
                    title = o.optString("t"),
                    source = o.optString("s"),
                    thumb = o.optString("th").takeIf { it.isNotBlank() },
                    aspect = o.optDouble("a", Double.NaN).takeIf { !it.isNaN() }?.toFloat(),
                    score = o.optInt("sc", 0),
                    createdUtc = o.optLong("ts", 0L)
                ).takeIf { isDirectImage(it.url) }
            }
        }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) memory[category] = it }
    }

    private fun remember(category: MemeCategory, items: List<MemeItem>) {
        if (items.isEmpty()) return
        memory[category] = items
        val file = cacheDir?.let { File(it, "${category.name.lowercase()}.json") } ?: return
        runCatching {
            val arr = JSONArray()
            items.take(60).forEach { m ->
                arr.put(JSONObject().apply {
                    put("u", m.url); put("t", m.title); put("s", m.source)
                    m.thumb?.let { put("th", it) }
                    m.aspect?.let { put("a", it.toDouble()) }
                    if (m.score != 0) put("sc", m.score)
                    if (m.createdUtc != 0L) put("ts", m.createdUtc)
                })
            }
            file.writeText(arr.toString())
        }
    }

    // ------------------------------------------------------------------ Google & Bing Images

    private fun buildImageQuery(
        rawQuery: String,
        nonMemeMode: Boolean,
        sortMode: MemeSortMode,
        page: Int,
        refreshSeed: Int
    ): String {
        val base = rawQuery.trim()
        val gifSuffix = if (sortMode == MemeSortMode.GIFS_FIRST && !base.contains("gif", ignoreCase = true)) " gif" else ""
        if (nonMemeMode) {
            val modifiers = listOf("", "hd", "aesthetic", "art", "wallpaper")
            val mod = if (page > 1 || refreshSeed > 0) modifiers[(page - 1 + refreshSeed).mod(modifiers.size)] else ""
            return listOf(base, gifSuffix.trim(), mod).filter { it.isNotBlank() }.joinToString(" ")
        }
        val memeModifiers = listOf("meme", "funny meme", "reaction meme", "trending meme", "meme template")
        val hasMemeWord = base.contains("meme", ignoreCase = true)
        val mod = if (hasMemeWord) "" else memeModifiers[(page - 1 + refreshSeed).mod(memeModifiers.size)]
        val newHint = if (sortMode == MemeSortMode.NEW) "new" else ""
        return listOf(base, mod, gifSuffix.trim(), newHint).filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun isBadScrapedAsset(url: String): Boolean {
        val lower = url.lowercase()
        return lower.isBlank() ||
            !lower.startsWith("http") ||
            lower.contains("google.com") ||
            lower.contains("gstatic.com") ||
            lower.contains("googleapis.com") ||
            lower.contains("googleusercontent.com") ||
            lower.contains("bing.com") ||
            lower.contains("microsoft.com") ||
            lower.contains("schema.org") ||
            lower.contains("favicon") ||
            lower.contains("sprite") ||
            lower.contains("/logo") ||
            lower.endsWith(".svg")
    }

    private fun fetchGoogleImages(
        query: String,
        nonMemeMode: Boolean,
        sortMode: MemeSortMode,
        page: Int,
        refreshSeed: Int
    ): List<MemeItem> {
        val searchText = buildImageQuery(query, nonMemeMode, sortMode, page, refreshSeed)
        val encoded = URLEncoder.encode(searchText, "UTF-8")
        val ijn = (page - 1).coerceAtLeast(0)
        val tbs = if (sortMode == MemeSortMode.GIFS_FIRST) "&tbs=itp:animated" else ""
        val html = get(
            url = "https://www.google.com/search?tbm=isch&q=$encoded&safe=active&ijn=$ijn$tbs",
            accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        ) ?: return emptyList()

        val regex = Regex("""https://[^"'\s<>\\]+\.(?:jpg|jpeg|png|webp|gif)(?:\?[^"'\s<>\\]*)?""", RegexOption.IGNORE_CASE)
        val seen = LinkedHashSet<String>()
        regex.findAll(html).forEach { match ->
            val raw = match.value
                .replace("\\u003d", "=")
                .replace("\\u0026", "&")
                .replace("\\/", "/")
            if (!isBadScrapedAsset(raw) && seen.size < 30) {
                seen += raw
            }
        }
        return seen.mapIndexed { idx, imgUrl ->
            MemeItem(
                url = imgUrl,
                title = query.trim().ifBlank { searchText },
                source = "Google",
                score = 500 - idx
            )
        }
    }

    private fun fetchBingImages(
        query: String,
        nonMemeMode: Boolean,
        sortMode: MemeSortMode,
        page: Int,
        refreshSeed: Int
    ): List<MemeItem> {
        val searchText = buildImageQuery(query, nonMemeMode, sortMode, page + 1, refreshSeed)
        val encoded = URLEncoder.encode(searchText, "UTF-8")
        val first = ((page - 1).coerceAtLeast(0) * 24 + refreshSeed * 7) + 1
        val qft = if (sortMode == MemeSortMode.GIFS_FIRST) "&qft=+filterui:photo-animatedgif" else ""
        val html = get(
            url = "https://www.bing.com/images/async?q=$encoded&first=$first&count=28&adlt=moderate$qft",
            accept = "text/html,application/xhtml+xml,*/*;q=0.8"
        ) ?: return emptyList()

        val seen = LinkedHashSet<String>()
        val murlRegex = Regex("""murl(?:&quot;|")?\s*:\s*(?:&quot;|")?(https?://[^"&]+)(?:&quot;|")""", RegexOption.IGNORE_CASE)
        murlRegex.findAll(html).forEach { match ->
            val raw = match.groupValues.getOrNull(1)
                ?.replace("\\/", "/")
                ?.replace("&amp;", "&")
                ?.trim()
                .orEmpty()
            if (!isBadScrapedAsset(raw) && isDirectImage(raw) && seen.size < 28) {
                seen += raw
            }
        }
        return seen.mapIndexed { idx, imgUrl ->
            MemeItem(
                url = imgUrl,
                title = query.trim().ifBlank { searchText },
                source = "Bing",
                score = 450 - idx
            )
        }
    }

    // ------------------------------------------------------------------ Reddit / API helpers

    private fun redditThumb(d: JSONObject): Pair<String?, Float?> {
        val image = d.optJSONObject("preview")?.optJSONArray("images")?.optJSONObject(0) ?: return null to null
        val source = image.optJSONObject("source")
        val aspect = source?.let {
            val w = it.optInt("width"); val h = it.optInt("height")
            if (w > 0 && h > 0) w.toFloat() / h else null
        }
        val res = image.optJSONArray("resolutions")
        var best: String? = null
        if (res != null) {
            for (i in 0 until res.length()) {
                val r = res.optJSONObject(i) ?: continue
                val u = r.optString("url").replace("&amp;", "&")
                if (u.isBlank()) continue
                best = u
                if (r.optInt("width") >= 300) break
            }
        }
        return best to aspect
    }

    private fun parseRedditListing(body: String, fallbackSub: String): Pair<List<MemeItem>, String?> {
        val data = JSONObject(body).optJSONObject("data") ?: return emptyList<MemeItem>() to null
        val children = data.optJSONArray("children") ?: return emptyList<MemeItem>() to null
        val items = (0 until children.length()).mapNotNull { i ->
            val d = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
            if (d.optBoolean("over_18", false) || d.optBoolean("stickied", false)) return@mapNotNull null
            val url = d.optString("url_overridden_by_dest").ifBlank { d.optString("url") }
            if (!isDirectImage(url)) return@mapNotNull null
            val (thumb, aspect) = redditThumb(d)
            MemeItem(
                url = url,
                title = d.optString("title"),
                source = "r/${d.optString("subreddit", fallbackSub)}",
                thumb = thumb,
                aspect = aspect,
                score = d.optInt("score", 0),
                createdUtc = d.optLong("created_utc", 0L)
            )
        }
        return items to data.optString("after").takeIf { it.isNotBlank() && it != "null" }
    }

    private suspend fun <T> firstNonEmpty(timeoutMs: Long, sources: List<suspend () -> List<T>>): List<T> = coroutineScope {
        val winner = CompletableDeferred<List<T>>()
        val left = AtomicInteger(sources.size)
        val jobs = sources.map { src ->
            launch(Dispatchers.IO) {
                val r = runCatching { src() }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
                if (r.isNotEmpty()) winner.complete(r)
                if (left.decrementAndGet() == 0) winner.complete(emptyList())
            }
        }
        val res = withTimeoutOrNull(timeoutMs) { winner.await() } ?: emptyList()
        jobs.forEach { it.cancel() }
        res
    }

    private fun interleaveAndDedup(batches: List<List<MemeItem>>): List<MemeItem> {
        val seen = HashSet<String>()
        val out = mutableListOf<MemeItem>()
        val maxLen = batches.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (batch in batches) {
                if (i < batch.size) {
                    val item = batch[i]
                    if (seen.add(item.url)) out += item
                }
            }
        }
        return out
    }

    fun sortItems(items: List<MemeItem>, sortMode: MemeSortMode, seed: Int = 0): List<MemeItem> = when (sortMode) {
        MemeSortMode.RELEVANCE -> items
        MemeSortMode.TOP -> items.sortedWith(
            compareByDescending<MemeItem> { it.score }
                .thenByDescending { it.source == "Google" }
                .thenByDescending { it.aspect != null }
        )
        MemeSortMode.NEW -> items.sortedWith(
            compareByDescending<MemeItem> { it.createdUtc }
                .thenByDescending { it.source == "Google" }
        )
        MemeSortMode.GIFS_FIRST -> items.sortedWith(
            compareByDescending<MemeItem> { it.isGif }
                .thenByDescending { it.source == "Google" }
                .thenByDescending { it.score }
        )
        MemeSortMode.SHUFFLE -> items.shuffled(Random(System.currentTimeMillis() + seed * 31L))
    }

    // ------------------------------------------------------------------ Unified Google + Multi-Source Discovery

    data class SearchPage(val items: List<MemeItem>, val after: String?, val fromFallback: Boolean = false)

    /**
     * Unified discovery for [MemePickerSheet]:
     * Fetches directly from Google Images + Bing Images + Reddit/Openverse/meme-api in parallel,
     * honors [nonMemeMode] (pure image/GIF search without forcing "meme"), and sorts via [sortMode].
     */
    suspend fun discover(
        query: String,
        memeCategory: MemeCategory,
        nonMemeCategory: NonMemeCategory,
        nonMemeMode: Boolean,
        sortMode: MemeSortMode,
        page: Int,
        refreshSeed: Int,
        redditAfter: String?
    ): SearchPage = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val effectiveQuery = when {
            trimmed.isNotBlank() -> trimmed
            nonMemeMode -> nonMemeCategory.query
            else -> memeCategory.googleHint
        }

        val redditSort = when (sortMode) {
            MemeSortMode.TOP -> "top"
            MemeSortMode.NEW -> "new"
            else -> "relevance"
        }

        var nextAfter: String? = null
        val googleJob = async { fetchGoogleImages(effectiveQuery, nonMemeMode, sortMode, page, refreshSeed) }
        val bingJob = async { fetchBingImages(effectiveQuery, nonMemeMode, sortMode, page, refreshSeed) }
        val thirdJob = async {
            when {
                trimmed.isNotBlank() || nonMemeMode -> {
                    val qSuffix = if (!nonMemeMode && !trimmed.contains("meme", ignoreCase = true)) "$effectiveQuery meme" else effectiveQuery
                    val q = URLEncoder.encode(qSuffix.take(80), "UTF-8")
                    val afterParam = redditAfter?.let { "&after=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
                    val redditBody = get("https://www.reddit.com/search.json?q=$q&type=link&sort=$redditSort&limit=40&raw_json=1&include_over_18=off$afterParam")
                    val redditItems = if (redditBody != null) {
                        val (parsed, next) = parseRedditListing(redditBody, "")
                        if (parsed.isNotEmpty()) nextAfter = next
                        parsed
                    } else emptyList()
                    if (redditItems.isNotEmpty() || !nonMemeMode) redditItems else openverse(effectiveQuery, page)
                }
                else -> {
                    val subSort = when (sortMode) {
                        MemeSortMode.TOP -> "top"
                        MemeSortMode.NEW -> "new"
                        else -> "hot"
                    }
                    val afterParam = redditAfter?.let { "&after=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
                    val body = get("https://www.reddit.com/r/${memeCategory.subreddit}/$subSort.json?t=week&limit=40&raw_json=1$afterParam")
                    val redditItems = if (body != null) {
                        val (parsed, next) = parseRedditListing(body, memeCategory.subreddit)
                        if (parsed.isNotEmpty()) nextAfter = next
                        parsed
                    } else emptyList()
                    if (redditItems.isNotEmpty()) redditItems else fetchMemeApi(memeCategory, 30)
                }
            }
        }

        val results = withTimeoutOrNull(8_500L) {
            val g = runCatching { googleJob.await() }.getOrDefault(emptyList())
            val b = runCatching { bingJob.await() }.getOrDefault(emptyList())
            val t = runCatching { thirdJob.await() }.getOrDefault(emptyList())
            interleaveAndDedup(listOf(g, b, t))
        }.orEmpty()

        if (results.isNotEmpty()) {
            if (trimmed.isBlank() && !nonMemeMode && page == 1) {
                remember(memeCategory, results)
            }
            return@withContext SearchPage(
                items = sortItems(results, sortMode, refreshSeed),
                after = nextAfter ?: "page_${page + 1}",
                fromFallback = false
            )
        }

        if (!nonMemeMode && page == 1) {
            val fallback = imgflip(effectiveQuery)
            if (fallback.isNotEmpty()) {
                return@withContext SearchPage(sortItems(fallback, sortMode, refreshSeed), null, fromFallback = true)
            }
        }
        SearchPage(emptyList(), null, fromFallback = true)
    }

    // ------------------------------------------------------------------ Existing API compatibility

    private fun fetchMemeApi(category: MemeCategory, count: Int): List<MemeItem> {
        val body = get("https://meme-api.com/gimme/${category.subreddit}/$count") ?: return emptyList()
        val memes = JSONObject(body).optJSONArray("memes") ?: return emptyList()
        return (0 until memes.length()).mapNotNull { i ->
            val m = memes.optJSONObject(i) ?: return@mapNotNull null
            val url = m.optString("url")
            if (m.optBoolean("nsfw", false) || !isDirectImage(url)) return@mapNotNull null
            val previews = m.optJSONArray("preview")
            val thumb = previews?.let { p ->
                if (p.length() == 0) null else p.optString(minOf(2, p.length() - 1)).takeIf { it.startsWith("http") }
            }
            MemeItem(url, m.optString("title"), "r/${m.optString("subreddit", category.subreddit)}", thumb, score = m.optInt("ups", 0))
        }
    }

    suspend fun category(category: MemeCategory, count: Int = 50): List<MemeItem> = withContext(Dispatchers.IO) {
        val page = pageCounter.getOrPut(category) { AtomicInteger(0) }.getAndIncrement()
        val after = afterByCategory[category]
        val afterParam = if (page > 0 && after != null) "&after=" + URLEncoder.encode(after, "UTF-8") else ""
        val redditHosts: List<suspend () -> List<MemeItem>> = listOf("https://www.reddit.com", "https://old.reddit.com").map { host ->
            suspend {
                val body = get("$host/r/${category.subreddit}/hot.json?limit=50&raw_json=1$afterParam")
                if (body == null) emptyList() else {
                    val (items, next) = parseRedditListing(body, category.subreddit)
                    if (next != null && items.isNotEmpty()) afterByCategory[category] = next
                    items
                }
            }
        }
        val memeApi: suspend () -> List<MemeItem> = { fetchMemeApi(category, count) }
        val googleSrc: suspend () -> List<MemeItem> = {
            fetchGoogleImages(category.googleHint, nonMemeMode = false, sortMode = MemeSortMode.RELEVANCE, page = page + 1, refreshSeed = 0)
        }
        val result = firstNonEmpty(7_000L, redditHosts + listOf(googleSrc, memeApi))
        if (page == 0) remember(category, result)
        result
    }

    fun resetPaging(category: MemeCategory) {
        pageCounter[category]?.set(0)
        afterByCategory.remove(category)
    }

    suspend fun prefetch(category: MemeCategory = MemeCategory.TRENDING, warm: (List<MemeItem>) -> Unit) {
        val have = cached(category)
        if (have.isNotEmpty()) warm(have.take(18))
        if (System.currentTimeMillis() - prefetchedAt < 180_000L && have.isNotEmpty()) return
        prefetchedAt = System.currentTimeMillis()
        val fresh = category(category)
        resetPaging(category)
        if (fresh.isNotEmpty()) warm(fresh.take(18))
    }

    @Volatile private var prefetchedAt = 0L

    suspend fun search(query: String, after: String?): SearchPage = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode("$query meme", "UTF-8")
        val afterParam = after?.let { "&after=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
        var nextAfter: String? = null
        val sources = listOf("https://www.reddit.com", "https://old.reddit.com").map { host ->
            suspend {
                val body = get("$host/search.json?q=$q&type=link&limit=50&raw_json=1&include_over_18=off$afterParam")
                if (body == null) emptyList<MemeItem>() else {
                    val (items, next) = parseRedditListing(body, "")
                    if (items.isNotEmpty()) nextAfter = next
                    items
                }
            }
        } + listOf(suspend { fetchGoogleImages(query, nonMemeMode = false, sortMode = MemeSortMode.RELEVANCE, page = 1, refreshSeed = 0) })
        val items = firstNonEmpty(9_000L, sources)
        if (items.isNotEmpty()) return@withContext SearchPage(items, nextAfter)
        if (after != null) return@withContext SearchPage(emptyList(), null, fromFallback = true)
        SearchPage(imgflip(query), null, fromFallback = true)
    }

    /** General picture search for MAGIN-X's `[ACTION:IMAGE:<q>]`. */
    suspend fun imageSearch(query: String): List<MemeItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim().take(80), "UTF-8")
        val sources = listOf("https://www.reddit.com", "https://old.reddit.com").map { host ->
            suspend {
                val body = get("$host/search.json?q=$q&type=link&sort=relevance&limit=40&raw_json=1&include_over_18=off")
                val children = body?.let { JSONObject(it).optJSONObject("data")?.optJSONArray("children") }
                if (children == null) emptyList<MemeItem>() else (0 until children.length()).mapNotNull { i ->
                    val d = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                    if (d.optBoolean("over_18", true)) return@mapNotNull null
                    val url = d.optString("url_overridden_by_dest").ifBlank { d.optString("url") }
                    if (!isDirectImage(url)) return@mapNotNull null
                    val (thumb, aspect) = redditThumb(d)
                    d.optInt("score", 0) to MemeItem(url, d.optString("title"), "r/${d.optString("subreddit")}", thumb, aspect)
                }.sortedByDescending { it.first }.map { it.second }
            }
        }
        val items = firstNonEmpty(9_000L, sources + listOf(
            suspend { fetchGoogleImages(query, nonMemeMode = true, sortMode = MemeSortMode.RELEVANCE, page = 1, refreshSeed = 0) },
            suspend { openverse(query, 1) }
        ))
        if (items.isNotEmpty()) items else search(query, null).items
    }

    private fun openverse(query: String, page: Int = 1): List<MemeItem> = runCatching {
        val q = URLEncoder.encode(query.trim().take(80), "UTF-8")
        val body = get("https://api.openverse.org/v1/images/?q=$q&page=$page&page_size=30&mature=false") ?: return@runCatching emptyList()
        val results = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
        (0 until results.length()).mapNotNull { i ->
            val o = results.optJSONObject(i) ?: return@mapNotNull null
            if (o.optBoolean("mature", false)) return@mapNotNull null
            val url = o.optString("url")
            if (!url.startsWith("https://")) return@mapNotNull null
            val w = o.optInt("width"); val h = o.optInt("height")
            MemeItem(url, o.optString("title"), "Openverse", o.optString("thumbnail").takeIf { it.startsWith("https://") }, if (w > 0 && h > 0) w.toFloat() / h else null)
        }
    }.getOrDefault(emptyList())

    private fun imgflip(query: String): List<MemeItem> = runCatching {
        val body = get("https://api.imgflip.com/get_memes") ?: return@runCatching emptyList()
        val memes = JSONObject(body).optJSONObject("data")?.optJSONArray("memes") ?: return@runCatching emptyList()
        val words = query.lowercase().split(' ').filter { it.length > 1 }
        (0 until memes.length()).mapNotNull { i ->
            val m = memes.optJSONObject(i) ?: return@mapNotNull null
            val name = m.optString("name")
            val url = m.optString("url")
            if (!isDirectImage(url)) return@mapNotNull null
            if (words.isNotEmpty() && words.none { name.lowercase().contains(it) }) return@mapNotNull null
            val w = m.optInt("width"); val h = m.optInt("height")
            MemeItem(url, name, "Imgflip", aspect = if (w > 0 && h > 0) w.toFloat() / h else null)
        }
    }.getOrDefault(emptyList())

    fun googleSearchUrl(query: String, nonMemeMode: Boolean = false): String {
        val q = if (nonMemeMode) query.trim() else "${query.trim()} meme"
        return "https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode(q, "UTF-8")
    }
}
