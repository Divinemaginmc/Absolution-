package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

private val Context.pspVaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "absolution_psp_vault"
)

enum class PspStorageMode(val displayName: String, val shortLabel: String) {
    LINK("Persistent File Link (0 Extra MB)", "Persistent Link"),
    COPY("Copy to App Vault (Offline Safe)", "Copy to Vault");

    companion object {
        fun fromRaw(raw: String?): PspStorageMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LINK
        }
    }
}

enum class PspFpsPreset(
    val shortBadge: String,
    val title: String,
    val subtitle: String,
    val specs: List<Pair<String, String>>
) {
    HEAVY_3D_60FPS(
        shortBadge = "60 FPS 3D",
        title = "60 FPS Heavy 3D",
        subtitle = "God of War, GTA Vice City Stories, Tekken 6",
        specs = listOf(
            "Backend" to "Vulkan (fallback to OpenGL if older GPU)",
            "Rendering Resolution" to "2x PSP (960x544) — 1x PSP for budget phones",
            "Frame Skipping" to "1 (Auto Frame Skip: ON)",
            "Buffer Graphics Commands" to "Up to 2",
            "Spline/Bezier Curves Quality" to "Low",
            "Lazy Texture Caching (Speedup)" to "ON"
        )
    ),
    ANIME_JRPG_HD(
        shortBadge = "HD Anime",
        title = "Crisp Anime & JRPG HD",
        subtitle = "Naruto Ultimate Ninja Impact, Persona 3, Bleach Heat the Soul",
        specs = listOf(
            "Backend" to "Vulkan",
            "Rendering Resolution" to "3x or 4x PSP (1080p HD)",
            "Texture Scaling (xBRZ)" to "2x Hybrid + Bicubic (razor sharp cel-shading)",
            "Anisotropic Filtering" to "8x",
            "Frame Skipping" to "OFF"
        )
    ),
    BATTERY_SAVER(
        shortBadge = "Battery",
        title = "Battery Saver / Low-End Android",
        subtitle = "Long flights, budget devices & thermal efficiency",
        specs = listOf(
            "Backend" to "OpenGL",
            "Rendering Resolution" to "1x PSP (480x272)",
            "Hardware Transform & Software Skinning" to "ON",
            "Simulate Block Transfer Effects" to "OFF"
        )
    );

    fun toClipboardText(): String = buildString {
        appendLine("PPSSPP Android Preset: $title ($subtitle)")
        specs.forEach { (k, v) -> appendLine("- $k: $v") }
    }.trim()

    companion object {
        fun fromRaw(raw: String?): PspFpsPreset {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANIME_JRPG_HD
        }
    }
}

data class PspGameEntry(
    val id: String,
    val title: String,
    val fileName: String,
    val uriOrPath: String,
    val storageMode: PspStorageMode = PspStorageMode.LINK,
    val coverArtUri: String? = null,
    val fpsPreset: PspFpsPreset = PspFpsPreset.ANIME_JRPG_HD,
    val addedAtMillis: Long = System.currentTimeMillis(),
    val lastPlayedAtMillis: Long? = null
)

class PspVaultStore(private val context: Context) {

    private object Keys {
        val GAMES_JSON = stringPreferencesKey("psp_games_json")
        val STORAGE_MODE = stringPreferencesKey("psp_storage_mode")
    }

    val gamesFlow: Flow<List<PspGameEntry>> = context.pspVaultDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs -> parseGames(prefs[Keys.GAMES_JSON]) }

    val storageModeFlow: Flow<PspStorageMode> = context.pspVaultDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs -> PspStorageMode.fromRaw(prefs[Keys.STORAGE_MODE]) }

    suspend fun setStorageMode(mode: PspStorageMode) {
        context.pspVaultDataStore.edit { it[Keys.STORAGE_MODE] = mode.name }
    }

    suspend fun importRomFromUri(
        uri: Uri,
        mode: PspStorageMode
    ): Result<PspGameEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(uri)
            val ext = fileName.substringAfterLast('.', "").lowercase()
            require(ext in setOf("iso", "cso", "pbp")) {
                "Unsupported file \"$fileName\". Pick a .ISO, .CSO, or .PBP PSP ROM."
            }

            val cleanTitle = fileName
                .replace(Regex("\\.(iso|cso|pbp)$", RegexOption.IGNORE_CASE), "")
                .replace('_', ' ')
                .trim()
                .ifBlank { "PSP UMD Title" }

            val id = "umd_${UUID.randomUUID().toString().take(8)}"
            val storedTarget: String = if (mode == PspStorageMode.COPY) {
                val dir = File(context.filesDir, "psp_roms").apply { mkdirs() }
                val dest = File(dir, "${id}_$fileName")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Could not open ROM stream.")
                dest.absolutePath
            } else {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                    // Some providers don't support persistable grants; keep URI directly
                }
                uri.toString()
            }

            val entry = PspGameEntry(
                id = id,
                title = cleanTitle,
                fileName = fileName,
                uriOrPath = storedTarget,
                storageMode = mode,
                coverArtUri = null,
                fpsPreset = inferPresetFromTitle(cleanTitle),
                addedAtMillis = System.currentTimeMillis(),
                lastPlayedAtMillis = null
            )

            context.pspVaultDataStore.edit { prefs ->
                val current = parseGames(prefs[Keys.GAMES_JSON])
                prefs[Keys.GAMES_JSON] = encodeGames(listOf(entry) + current)
            }
            entry
        }
    }

    suspend fun updateGame(updated: PspGameEntry) {
        context.pspVaultDataStore.edit { prefs ->
            val current = parseGames(prefs[Keys.GAMES_JSON])
            prefs[Keys.GAMES_JSON] = encodeGames(
                current.map { if (it.id == updated.id) updated else it }
            )
        }
    }

    suspend fun markPlayed(gameId: String) {
        val now = System.currentTimeMillis()
        context.pspVaultDataStore.edit { prefs ->
            val current = parseGames(prefs[Keys.GAMES_JSON])
            prefs[Keys.GAMES_JSON] = encodeGames(
                current.map { if (it.id == gameId) it.copy(lastPlayedAtMillis = now) else it }
            )
        }
    }

    suspend fun deleteGame(gameId: String) {
        var deletedEntry: PspGameEntry? = null
        context.pspVaultDataStore.edit { prefs ->
            val current = parseGames(prefs[Keys.GAMES_JSON])
            deletedEntry = current.firstOrNull { it.id == gameId }
            prefs[Keys.GAMES_JSON] = encodeGames(current.filterNot { it.id == gameId })
        }
        val toClean = deletedEntry
        if (toClean != null && toClean.storageMode == PspStorageMode.COPY) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(toClean.uriOrPath)
                    if (file.exists() && file.absolutePath.startsWith(context.filesDir.absolutePath)) {
                        file.delete()
                    }
                }
            }
        }
    }

    suspend fun snapshotGames(): Pair<PspStorageMode, List<PspGameEntry>> {
        val prefs = context.pspVaultDataStore.data.first()
        return PspStorageMode.fromRaw(prefs[Keys.STORAGE_MODE]) to parseGames(prefs[Keys.GAMES_JSON])
    }

    suspend fun mergeImportedGames(mode: PspStorageMode?, imported: List<PspGameEntry>): Int {
        var addedCount = 0
        context.pspVaultDataStore.edit { prefs ->
            if (mode != null) prefs[Keys.STORAGE_MODE] = mode.name
            val existing = parseGames(prefs[Keys.GAMES_JSON]).toMutableList()
            imported.forEach { entry ->
                val dup = existing.any {
                    it.id == entry.id ||
                        (it.fileName.equals(entry.fileName, ignoreCase = true) && it.uriOrPath == entry.uriOrPath)
                }
                if (!dup) {
                    existing.add(entry)
                    addedCount++
                }
            }
            prefs[Keys.GAMES_JSON] = encodeGames(existing)
        }
        return addedCount
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Custom_ROM.iso" } ?: "Custom_ROM.iso"
    }

    private fun inferPresetFromTitle(title: String): PspFpsPreset {
        val lower = title.lowercase()
        return when {
            lower.contains("god of war") || lower.contains("tekken") || lower.contains("gta") || lower.contains("midnight") ->
                PspFpsPreset.HEAVY_3D_60FPS
            else -> PspFpsPreset.ANIME_JRPG_HD
        }
    }

    companion object {
        fun encodeGamesToJsonArray(games: List<PspGameEntry>): JSONArray {
            val arr = JSONArray()
            games.forEach { g ->
                arr.put(
                    JSONObject().apply {
                        put("id", g.id)
                        put("title", g.title)
                        put("fileName", g.fileName)
                        put("uriOrPath", g.uriOrPath)
                        put("storageMode", g.storageMode.name)
                        put("coverArtUri", g.coverArtUri ?: JSONObject.NULL)
                        put("fpsPreset", g.fpsPreset.name)
                        put("addedAtMillis", g.addedAtMillis)
                        put("lastPlayedAtMillis", g.lastPlayedAtMillis ?: JSONObject.NULL)
                    }
                )
            }
            return arr
        }

        fun parseGamesFromJsonArray(arr: JSONArray?): List<PspGameEntry> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = o.optString("title").ifBlank { "PSP UMD Title" }
                    val fileName = o.optString("fileName").ifBlank { "$title.iso" }
                    val uriOrPath = o.optString("uriOrPath").takeIf { it.isNotBlank() } ?: continue
                    add(
                        PspGameEntry(
                            id = id,
                            title = title,
                            fileName = fileName,
                            uriOrPath = uriOrPath,
                            storageMode = PspStorageMode.fromRaw(o.optString("storageMode")),
                            coverArtUri = o.optString("coverArtUri").takeIf { it.isNotBlank() && it != "null" },
                            fpsPreset = PspFpsPreset.fromRaw(o.optString("fpsPreset")),
                            addedAtMillis = o.optLong("addedAtMillis", System.currentTimeMillis()),
                            lastPlayedAtMillis = if (o.isNull("lastPlayedAtMillis")) null else o.optLong("lastPlayedAtMillis").takeIf { it > 0L }
                        )
                    )
                }
            }
        }

        private fun encodeGames(games: List<PspGameEntry>): String = encodeGamesToJsonArray(games).toString()

        private fun parseGames(raw: String?): List<PspGameEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching { parseGamesFromJsonArray(JSONArray(raw)) }.getOrDefault(emptyList())
        }
    }
}
