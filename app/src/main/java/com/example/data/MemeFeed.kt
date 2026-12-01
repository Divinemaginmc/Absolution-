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

/**
 * One meme image (or GIF) that can be sent to a chat.
 * [thumb] is a small (~320–640 px) preview used by the grid — the full [url] is only fetched when
 * the meme is actually sent/opened. [aspect] = width / height when known (no layout jumps).
 */
data class MemeItem(
    val url: String,
    val title: String,
    val source: String,
    val thumb: String? = null,
    val aspect: Float? = null
) {
    val isGif: Boolean get() = url.substringBefore('?').lowercase().endsWith(".gif")
    val gridUrl: String get() = thumb ?: url
}

enum class MemeCategory(val label: String, val subreddit: String) {
    TRENDING("Trending", "memes"),
    CLASSICS("Classics", "AdviceAnimals"),
    GAMING("Gaming", "gamingmemes"),
    ANIME("Anime", "animemes"),
    DANK("Dank", "dankmemes"),
    WHOLESOME("Wholesome", "wholesomememes")
}

/**
 * TURBO meme feed — keyless sources raced in parallel, first non-empty answer wins:
 *  - Categories: Reddit `hot.json` (paginated with `after`) ⟂ meme-api.com/gimme (random batches).
 *  - Search: www.reddit.com ⟂ old.reddit.com search JSON; Imgflip templates as the last resort.
 * Every item carries Reddit's resized preview as [MemeItem.thumb], so the grid downloads ~30 KB
 * thumbnails instead of multi-MB originals. Batches are cached on disk, so the picker opens with
 * memes already on screen, and [prefetch] warms everything before the picker is even opened.
 * Only direct .jpg/.jpeg/.png/.webp/.gif links are kept, and NSFW posts are dropped.
 */
object MemeFeed {
    private const val TAG = "MemeFeed"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /** Shared turbo client: many parallel connections per host (i.redd.it / preview.redd.it). */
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

    private fun get(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.d(TAG, "HTTP ${response.code} for $url")
                return null
            }
            return response.body?.string()
        }
    }

    // ------------------------------------------------------------------ instant cache

    /** Memes already known for a category (memory → disk). Shown the instant the picker opens. */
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
                    aspect = o.optDouble("a", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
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
                })
            }
            file.writeText(arr.toString())
        }
    }

    // ------------------------------------------------------------------ parsing helpers

    /** Picks the preview closest to ~480 px wide from Reddit's `preview.images[0]` block. */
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
                if (r.optInt("width") >= 300) break // 320 px preview ≈ 15–30 KB: instant grid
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
            MemeItem(url, d.optString("title"), "r/${d.optString("subreddit", fallbackSub)}", thumb, aspect)
        }
        return items to data.optString("after").takeIf { it.isNotBlank() && it != "null" }
    }

    // ------------------------------------------------------------------ racing

    /** Runs all [sources] at once and returns the first non-empty result (or empty). */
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

    /** A batch of memes for a category — Reddit hot (paged) raced against meme-api. */
    suspend fun category(category: MemeCategory, count: Int = 50): List<MemeItem> = withContext(Dispatchers.IO) {
        val page = pageCounter.getOrPut(category) { AtomicInteger(0) }.getAndIncrement()
        val after = afterByCategory[category]
        val afterParam = if (page > 0 && after != null) "&after=" + URLEncoder.encode(after, "UTF-8") else ""
        // Both Reddit hosts race each other (was: www first, old only after www timed out).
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
        val memeApi: suspend () -> List<MemeItem> = {
            val body = get("https://meme-api.com/gimme/${category.subreddit}/$count")
            val memes = body?.let { JSONObject(it).optJSONArray("memes") }
            if (memes == null) emptyList() else (0 until memes.length()).mapNotNull { i ->
                val m = memes.optJSONObject(i) ?: return@mapNotNull null
                val url = m.optString("url")
                if (m.optBoolean("nsfw", false) || !isDirectImage(url)) return@mapNotNull null
                val previews = m.optJSONArray("preview")
                val thumb = previews?.let { p ->
                    if (p.length() == 0) null else p.optString(minOf(2, p.length() - 1)).takeIf { it.startsWith("http") }
                }
                MemeItem(url, m.optString("title"), "r/${m.optString("subreddit", category.subreddit)}", thumb)
            }
        }
        val result = firstNonEmpty(7_000L, redditHosts + memeApi)
            .onEmpty { Log.d(TAG, "category ${category.name} empty") }
        if (page == 0) remember(category, result)
        result
    }

    private inline fun <T> List<T>.onEmpty(block: () -> Unit): List<T> { if (isEmpty()) block(); return this }

    @Volatile private var prefetchedAt = 0L

    fun resetPaging(category: MemeCategory) {
        pageCounter[category]?.set(0)
        afterByCategory.remove(category)
    }

    /** Warms the first batch of [category] and its thumbnails (called when a chat opens). */
    suspend fun prefetch(category: MemeCategory = MemeCategory.TRENDING, warm: (List<MemeItem>) -> Unit) {
        val have = cached(category)
        if (have.isNotEmpty()) warm(have.take(18))
        if (System.currentTimeMillis() - prefetchedAt < 180_000L && have.isNotEmpty()) return
        prefetchedAt = System.currentTimeMillis()
        val fresh = category(category)
        resetPaging(category)
        if (fresh.isNotEmpty()) warm(fresh.take(18))
    }

    data class SearchPage(val items: List<MemeItem>, val after: String?, val fromFallback: Boolean = false)

    /** Live web search (Reddit, both hosts raced), paginated with [after]. Falls back to Imgflip. */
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
        }
        val items = firstNonEmpty(9_000L, sources)
        if (items.isNotEmpty()) return@withContext SearchPage(items, nextAfter)
        if (after != null) return@withContext SearchPage(emptyList(), null, fromFallback = true)
        SearchPage(imgflip(query), null, fromFallback = true)
    }

    /**
     * General picture search for MAGIN-X's `[ACTION:IMAGE:<q>]`: Reddit `search.json`, keeping only
     * direct .jpg/.png/.gif/.webp links with `over_18 == false`, best-scored first.
     */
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
        val items = firstNonEmpty(9_000L, sources + listOf(suspend { openverse(query) }))
        if (items.isNotEmpty()) items else search(query, null).items
    }

    /** Openverse (CC-licensed, keyless, mature content filtered out by default). */
    private fun openverse(query: String): List<MemeItem> = runCatching {
        val q = URLEncoder.encode(query.trim().take(80), "UTF-8")
        val body = get("https://api.openverse.org/v1/images/?q=$q&page_size=30&mature=false") ?: return@runCatching emptyList()
        val results = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
        (0 until results.length()).mapNotNull { i ->
            val o = results.optJSONObject(i) ?: return@mapNotNull null
            if (o.optBoolean("mature", false)) return@mapNotNull null
            val url = o.optString("url")
            if (!url.startsWith("https://")) return@mapNotNull null
            val w = o.optInt("width"); val h = o.optInt("height")
            MemeItem(url, o.optString("title"), "openverse", o.optString("thumbnail").takeIf { it.startsWith("https://") }, if (w > 0 && h > 0) w.toFloat() / h else null)
        }
    }.getOrDefault(emptyList())

    /** Imgflip's public meme templates whose name matches the query (no key needed). */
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
            MemeItem(url, name, "imgflip", aspect = if (w > 0 && h > 0) w.toFloat() / h else null)
        }
    }.getOrDefault(emptyList())

    fun googleSearchUrl(query: String): String =
        "https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode("$query meme", "UTF-8")
}
