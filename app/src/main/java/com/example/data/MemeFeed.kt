package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** One meme image (or GIF) that can be sent to a chat. */
data class MemeItem(val url: String, val title: String, val source: String)

enum class MemeCategory(val label: String, val subreddit: String) {
    TRENDING("Trending", "memes"),
    CLASSICS("Classics", "AdviceAnimals"),
    GAMING("Gaming", "gamingmemes"),
    ANIME("Anime", "animemes"),
    DANK("Dank", "dankmemes"),
    WHOLESOME("Wholesome", "wholesomememes")
}

/**
 * Keyless meme sources:
 *  - Categories: https://meme-api.com/gimme/{subreddit}/50 (random batches → infinite scroll)
 *  - Search: Reddit's public search JSON with `after` pagination; falls back to Imgflip's public
 *    template list when Reddit refuses anonymous requests.
 * Only direct .jpg/.jpeg/.png/.webp/.gif links are kept, and NSFW posts are dropped.
 */
object MemeFeed {
    private const val TAG = "MemeFeed"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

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

    /** A batch of up to 50 memes for a category. */
    suspend fun category(category: MemeCategory, count: Int = 50): List<MemeItem> = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("https://meme-api.com/gimme/${category.subreddit}/$count") ?: return@runCatching emptyList()
            val memes = JSONObject(body).optJSONArray("memes") ?: return@runCatching emptyList()
            (0 until memes.length()).mapNotNull { i ->
                val m = memes.optJSONObject(i) ?: return@mapNotNull null
                val url = m.optString("url")
                if (m.optBoolean("nsfw", false) || !isDirectImage(url)) return@mapNotNull null
                MemeItem(url, m.optString("title"), "r/${m.optString("subreddit", category.subreddit)}")
            }
        }.onFailure { Log.d(TAG, "category ${category.name} failed: ${it.message}") }.getOrDefault(emptyList())
    }

    data class SearchPage(val items: List<MemeItem>, val after: String?, val fromFallback: Boolean = false)

    /** Live web search (Reddit), paginated with [after]. Falls back to Imgflip templates. */
    suspend fun search(query: String, after: String?): SearchPage = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode("$query meme", "UTF-8")
        val afterParam = after?.let { "&after=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
        for (host in listOf("https://www.reddit.com", "https://old.reddit.com")) {
            val page = runCatching {
                val body = get("$host/search.json?q=$q&type=link&limit=50&raw_json=1&include_over_18=off$afterParam")
                    ?: return@runCatching null
                val data = JSONObject(body).optJSONObject("data") ?: return@runCatching null
                val children = data.optJSONArray("children")
                val items = if (children == null) emptyList() else (0 until children.length()).mapNotNull { i ->
                    val d = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                    if (d.optBoolean("over_18", false)) return@mapNotNull null
                    val url = d.optString("url_overridden_by_dest").ifBlank { d.optString("url") }
                    if (!isDirectImage(url)) return@mapNotNull null
                    MemeItem(url, d.optString("title"), "r/${d.optString("subreddit")}")
                }
                SearchPage(items, data.optString("after").takeIf { it.isNotBlank() && it != "null" })
            }.onFailure { Log.d(TAG, "reddit search failed: ${it.message}") }.getOrNull()
            if (page != null) return@withContext page
        }
        if (after != null) return@withContext SearchPage(emptyList(), null, fromFallback = true)
        SearchPage(imgflip(query), null, fromFallback = true)
    }

    /**
     * General picture search for MAGIN-X's `[ACTION:IMAGE:<q>]`: Reddit `search.json`, keeping only
     * direct .jpg/.png/.gif/.webp links with `over_18 == false`, best-scored first.
     */
    suspend fun imageSearch(query: String): List<MemeItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim().take(80), "UTF-8")
        for (host in listOf("https://www.reddit.com", "https://old.reddit.com")) {
            val items = runCatching {
                val body = get("$host/search.json?q=$q&type=link&sort=relevance&limit=40&raw_json=1&include_over_18=off")
                    ?: return@runCatching null
                val children = JSONObject(body).optJSONObject("data")?.optJSONArray("children") ?: return@runCatching null
                (0 until children.length()).mapNotNull { i ->
                    val d = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                    if (d.optBoolean("over_18", true)) return@mapNotNull null
                    val url = d.optString("url_overridden_by_dest").ifBlank { d.optString("url") }
                    if (!isDirectImage(url)) return@mapNotNull null
                    d.optInt("score", 0) to MemeItem(url, d.optString("title"), "r/${d.optString("subreddit")}")
                }.sortedByDescending { it.first }.map { it.second }
            }.onFailure { Log.d(TAG, "image search failed: ${it.message}") }.getOrNull()
            if (!items.isNullOrEmpty()) return@withContext items
        }
        search(query, null).items
    }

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
            MemeItem(url, name, "imgflip")
        }
    }.getOrDefault(emptyList())

    fun googleSearchUrl(query: String): String =
        "https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode("$query meme", "UTF-8")
}
