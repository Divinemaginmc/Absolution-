package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale

/** A single HTML5 game from the GamePix v2 JSON feed. */
data class GamePixGame(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    /** `banner_image` from the feed — preferred card thumbnail. */
    val bannerImage: String,
    /** `image` from the feed — fallback icon when the banner is missing or fails to load. */
    val image: String,
    /** `url` from the feed — the embeddable game URL that is loaded inside the player iframe. */
    val url: String
) {
    val thumbnailUrl: String get() = bannerImage.ifBlank { image }

    val categoryLabel: String
        get() = category
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
}

/** One page of the feed: the parsed games plus the `next_url` used by "Load More Games". */
data class GamePixPage(
    val games: List<GamePixGame>,
    val nextUrl: String?
)

object GamePixFeed {

    /** First page of the GamePix feed, ordered by quality, 96 games per page. */
    const val FIRST_PAGE_URL: String =
        "https://feeds.gamepix.com/v2/json?order=quality&page=1&pagination=96&sid=1"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /** Downloads and parses a feed page. Runs on [Dispatchers.IO]. */
    suspend fun fetchPage(pageUrl: String = FIRST_PAGE_URL): Result<GamePixPage> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = normalizeUrl(pageUrl)
                ?: throw IOException("Invalid feed URL")
            val connection = (URI(safeUrl).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IOException("GamePix feed returned HTTP $code")
                }
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parse(body)
            } finally {
                connection.disconnect()
            }
        }
    }

    /**
     * Parses the feed JSON. Games are read from `data.items` and the next page from
     * `data.next_url`. A root-level `items` / `next_url` is accepted as a fallback so the
     * loader keeps working if the response is not wrapped in a `data` object.
     * Entries without an `id` or a playable `url` are skipped.
     */
    fun parse(rawJson: String): GamePixPage {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data")

        val items = data?.optJSONArray("items") ?: root.optJSONArray("items")
        val games = buildList {
            if (items != null) {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val id = item.cleanString("id")
                    val url = normalizeUrl(item.cleanString("url")) ?: continue
                    if (id.isBlank()) continue
                    add(
                        GamePixGame(
                            id = id,
                            title = item.cleanString("title").ifBlank { "Untitled Game" },
                            description = item.cleanString("description"),
                            category = item.cleanString("category"),
                            bannerImage = normalizeUrl(item.cleanString("banner_image")).orEmpty(),
                            image = normalizeUrl(item.cleanString("image")).orEmpty(),
                            url = url
                        )
                    )
                }
            }
        }

        val rawNext = data?.cleanString("next_url")?.takeIf { it.isNotBlank() }
            ?: root.cleanString("next_url")
        return GamePixPage(games = games, nextUrl = normalizeUrl(rawNext))
    }

    /**
     * Returns an https URL, or null if the value is blank or not a web URL. Decodes
     * HTML-escaped ampersands and upgrades `http://` / protocol-relative URLs to https.
     */
    fun normalizeUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.replace("&amp;", "&").orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
        val upgraded = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> return null
        }
        return upgraded
    }

    private fun JSONObject.cleanString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "").trim()
    }
}
