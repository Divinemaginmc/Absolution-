package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * How the player loads a game:
 * - [AUTO] (default) and [DIRECT]: the game URL is loaded straight into the WebView, exactly like
 *   Chrome opens it — the fastest and most compatible option.
 * - [IFRAME]: inside a full-screen `<iframe>` (no `sandbox`) hosted by a tiny local HTML shell;
 *   switches to direct loading automatically if the site forbids framing.
 */
enum class ArcadeEmbedMode {
    AUTO, IFRAME, DIRECT;

    companion object {
        fun fromRaw(raw: String?): ArcadeEmbedMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

data class ArcadeGame(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    /** Image URL, or `bundled:<drawable_name>` for a thumbnail shipped inside the APK. */
    val thumbnail: String,
    val url: String,
    val embedMode: ArcadeEmbedMode = ArcadeEmbedMode.AUTO,
    val sortOrder: Int = 100
) {
    val bundledThumbnailName: String?
        get() = thumbnail.takeIf { it.startsWith(BUNDLED_PREFIX) }?.removePrefix(BUNDLED_PREFIX)?.trim()

    val host: String
        get() = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull().orEmpty()

    companion object {
        const val BUNDLED_PREFIX = "bundled:"
    }
}

enum class ArcadeCatalogSource { BUILT_IN, CACHED, SUPABASE }

data class ArcadeCatalogSnapshot(
    val games: List<ArcadeGame>,
    val source: ArcadeCatalogSource
)

object ArcadeCatalog {

    private const val FAMOBI_IMG = "https://img.cdn.famobi.com/portal/html5games/images/tmp"
    private const val PREFS = "arcade_catalog"
    private const val KEY_ROWS_JSON = "supabase_rows_json"
    private const val PLACEHOLDER_SUFFIX = "_DEFAULT_VALUE"

    /** Curated, WebView-friendly games bundled in the APK. Always available, even offline. */
    val builtInGames: List<ArcadeGame> = listOf(
        ArcadeGame(
            id = "om-nom-run", title = "Om Nom Run", category = "Action",
            description = "Run, jump and dash through the city with Om Nom.",
            thumbnail = "$FAMOBI_IMG/OmNomRunTeaser.jpg",
            url = "https://play.famobi.com/om-nom-run", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 10
        ),
        ArcadeGame(
            id = "moto-x3m-pool-party", title = "Moto X3M Pool Party", category = "Racing",
            description = "Stunt-filled bike racing across summer water parks.",
            thumbnail = "$FAMOBI_IMG/MotoX3mPoolPartyTeaser.jpg",
            url = "https://play.famobi.com/moto-x3m-pool-party", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 20
        ),
        ArcadeGame(
            id = "table-tennis-world-tour", title = "Table Tennis World Tour", category = "Sports",
            description = "Swipe to smash your way through a ping-pong world tour.",
            thumbnail = "$FAMOBI_IMG/TableTennis_WorldTour_Teaser.jpg",
            url = "https://play.famobi.com/table-tennis-world-tour", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 30
        ),
        ArcadeGame(
            id = "tower-crash-3d", title = "Tower Crash 3D", category = "Arcade",
            description = "Smash through spinning towers without hitting the black blocks.",
            thumbnail = "$FAMOBI_IMG/TowerCrash3dTeaser.jpg",
            url = "https://play.famobi.com/tower-crash-3d", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 40
        ),
        ArcadeGame(
            id = "archery-world-tour", title = "Archery World Tour", category = "Sports",
            description = "Aim, account for the wind and hit the bullseye.",
            thumbnail = "$FAMOBI_IMG/ArcheryWorldTourTeaser.jpg",
            url = "https://play.famobi.com/archery-world-tour", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 50
        ),
        ArcadeGame(
            id = "hextris", title = "Hextris", category = "Puzzle",
            description = "Fast-paced hexagonal Tetris-like puzzle. Tap left or right to rotate.",
            thumbnail = "https://hextris.io/images/facebook-opengraph.png",
            url = "https://hextris.io/", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 60
        ),
        ArcadeGame(
            id = "astray", title = "Astray 3D Maze", category = "Adventure",
            description = "Roll a ball through a dark WebGL labyrinth to find the exit.",
            thumbnail = "${ArcadeGame.BUNDLED_PREFIX}thumb_astray",
            url = "https://wwwtyro.github.io/Astray/", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 70
        ),
        ArcadeGame(
            id = "tower-stack", title = "Tower Stack", category = "Arcade",
            description = "Drop swinging floors to build the tallest tower you can.",
            thumbnail = "${ArcadeGame.BUNDLED_PREFIX}thumb_tower_stack",
            url = "https://iamkun.github.io/tower_game/", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 80
        ),
        ArcadeGame(
            id = "radius-raid", title = "Radius Raid", category = "Action",
            description = "Retro space shoot 'em up from js13kGames 2013.",
            thumbnail = "https://og.js13kgames.com/2013/games/radius-raid.png",
            url = "https://js13kgames.com/games/radius-raid/index.html", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 90
        ),
        ArcadeGame(
            id = "2048", title = "2048", category = "Puzzle",
            description = "Swipe to merge tiles and reach the 2048 tile.",
            thumbnail = "https://play2048.co/ogImage.jpg",
            url = "https://play2048.co/", embedMode = ArcadeEmbedMode.AUTO, sortOrder = 100
        )
    )

    // ---------------------------------------------------------------- Supabase

    val supabaseUrl: String get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    private val supabaseKey: String get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isSupabaseConfigured: Boolean
        get() = isUsableConfig(supabaseUrl, supabaseKey)

    fun isUsableConfig(url: String, key: String): Boolean =
        url.startsWith("https://") && key.isNotBlank() &&
            !url.endsWith(PLACEHOLDER_SUFFIX) && !key.endsWith(PLACEHOLDER_SUFFIX)

    /** Last successful Supabase result (instant start), otherwise the built-in list. */
    fun initialSnapshot(context: Context): ArcadeCatalogSnapshot {
        val cachedJson = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ROWS_JSON, null)
        val cached = cachedJson?.let { runCatching { parseSupabaseRows(it) }.getOrNull() }.orEmpty()
        return if (cached.isNotEmpty()) {
            ArcadeCatalogSnapshot(cached, ArcadeCatalogSource.CACHED)
        } else {
            ArcadeCatalogSnapshot(builtInGames, ArcadeCatalogSource.BUILT_IN)
        }
    }

    /**
     * Fetches active rows from the Supabase `games` table. An empty table falls back to the
     * built-in list so the Arcade is never blank.
     */
    suspend fun refreshFromSupabase(context: Context): Result<ArcadeCatalogSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isSupabaseConfigured) throw IOException("Supabase is not configured")
            val select = URLEncoder.encode(
                "id,title,category,description,thumbnail_url,url,embed_mode,sort_order", "UTF-8"
            )
            val endpoint = "$supabaseUrl/rest/v1/games?select=$select&is_active=eq.true" +
                "&order=sort_order.asc,created_at.asc"
            val connection = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("apikey", supabaseKey)
                // Legacy anon keys are JWTs and also go in Authorization; new sb_publishable_ keys do not.
                if (!supabaseKey.startsWith("sb_")) {
                    setRequestProperty("Authorization", "Bearer $supabaseKey")
                }
            }
            val body = try {
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("Supabase returned HTTP $code")
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
            val rows = parseSupabaseRows(body)
            if (rows.isEmpty()) {
                ArcadeCatalogSnapshot(builtInGames, ArcadeCatalogSource.BUILT_IN)
            } else {
                context.applicationContext
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_ROWS_JSON, body).apply()
                ArcadeCatalogSnapshot(rows, ArcadeCatalogSource.SUPABASE)
            }
        }
    }

    /** Parses the PostgREST JSON array returned for the `games` table. Invalid rows are skipped. */
    fun parseSupabaseRows(rawJson: String): List<ArcadeGame> {
        val array = JSONArray(rawJson)
        val out = ArrayList<ArcadeGame>(array.length())
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val url = normalizeUrl(row.clean("url")) ?: continue
            val id = row.clean("id").ifBlank { url }
            if (!seen.add(id)) continue
            val thumbRaw = row.clean("thumbnail_url")
            val thumbnail = if (thumbRaw.startsWith(ArcadeGame.BUNDLED_PREFIX)) thumbRaw else normalizeUrl(thumbRaw).orEmpty()
            out += ArcadeGame(
                id = id,
                title = row.clean("title").ifBlank { "Untitled Game" },
                category = row.clean("category").ifBlank { "Arcade" },
                description = row.clean("description"),
                thumbnail = thumbnail,
                url = url,
                embedMode = ArcadeEmbedMode.fromRaw(row.clean("embed_mode")),
                sortOrder = row.optInt("sort_order", 100)
            )
        }
        return out.sortedBy { it.sortOrder }
    }

    /** https-only URL normalisation (upgrades http:// and protocol-relative URLs). */
    fun normalizeUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.replace("&amp;", "&").orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> null
        }
    }

    private fun JSONObject.clean(key: String): String =
        if (!has(key) || isNull(key)) "" else optString(key, "").trim()

    // ------------------------------------------------------------ User agent

    /**
     * Turns the WebView's default UA into the equivalent Chrome UA by removing the WebView-only
     * markers ("; wv", "Build/…", "Version/4.0"). Keeps the real Chrome version, so games see the
     * same browser they get in Chrome instead of an outdated hard-coded one.
     */
    fun chromeLikeUserAgent(defaultUserAgent: String): String {
        if (!defaultUserAgent.contains("Chrome/")) return defaultUserAgent
        return defaultUserAgent
            .replace("; wv)", ")")
            .replace(Regex(" Build/[^;)]+"), "")
            .replace(Regex("\\s*Version/\\d+(\\.\\d+)*"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    // ------------------------------------------------------- Framing detection

    private val framingCache = ConcurrentHashMap<String, Boolean>()

    fun cachedFramingBlocked(url: String): Boolean? = framingCache[url]

    /**
     * Returns true when the site's response headers forbid embedding it in a frame
     * (X-Frame-Options DENY/SAMEORIGIN, or a CSP `frame-ancestors` list that does not allow
     * every origin). Network failures return false so the iframe is still tried.
     */
    suspend fun isFramingBlocked(url: String): Boolean = withContext(Dispatchers.IO) {
        framingCache[url]?.let { return@withContext it }
        val blocked = runCatching {
            val connection = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
            }
            try {
                connection.responseCode
                headersBlockFraming(
                    xFrameOptions = connection.getHeaderField("X-Frame-Options"),
                    contentSecurityPolicy = connection.getHeaderField("Content-Security-Policy")
                )
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(false)
        framingCache[url] = blocked
        blocked
    }

    fun headersBlockFraming(xFrameOptions: String?, contentSecurityPolicy: String?): Boolean {
        val xfo = xFrameOptions?.trim()?.lowercase(Locale.US).orEmpty()
        if (xfo.contains("deny") || xfo.contains("sameorigin") || xfo.contains("allow-from")) return true

        val frameAncestors = contentSecurityPolicy.orEmpty()
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.lowercase(Locale.US).startsWith("frame-ancestors") }
            ?: return false
        val sources = frameAncestors.split(Regex("\\s+")).drop(1).map { it.lowercase(Locale.US) }
        return sources.none { it == "*" || it == "https:" || it == "https://*" }
    }
}
