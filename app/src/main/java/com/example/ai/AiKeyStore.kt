package com.example.ai

import android.content.Context

/**
 * Optional on-device override for the Pro AI (NVIDIA NIM) key, so a key can be pasted in
 * Settings without rebuilding. The build-time key (`NVIDIA_API_KEY` in `.env` / the CI secret)
 * is used when no override is set. Stored in app-private SharedPreferences only.
 */
object AiKeyStore {
    private const val PREFS = "magin_ai_keys"
    private const val KEY_NVIDIA = "nvidia_api_key"

    @Volatile
    var runtimeNvidiaKey: String = ""
        private set

    fun init(context: Context) {
        runtimeNvidiaKey = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NVIDIA, "")
            .orEmpty()
            .trim()
    }

    fun setNvidiaKey(context: Context, key: String) {
        val clean = key.trim()
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .apply { if (clean.isBlank()) remove(KEY_NVIDIA) else putString(KEY_NVIDIA, clean) }
            .apply()
        runtimeNvidiaKey = clean
    }

    /** Key actually used by [NvidiaNimClient]: runtime override first, then the build-time key. */
    fun effectiveNvidiaKey(buildTimeKey: String): String =
        runtimeNvidiaKey.ifBlank { buildTimeKey }

    /** "nvapi-…a1B2" style masked preview for the UI. */
    fun maskedPreview(key: String): String {
        val k = key.trim()
        if (k.length <= 8) return if (k.isEmpty()) "" else "••••"
        return k.take(6) + "…" + k.takeLast(4)
    }
}
