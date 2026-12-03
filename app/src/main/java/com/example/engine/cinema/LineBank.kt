package com.example.engine.cinema

import android.content.Context
import android.util.Log
import org.json.JSONObject

/**
 * ⚑ LANDMARK Cinema engine · Line bank (v-2:4).
 *
 * `assets/cinema/lines/bank_v1.json` = hand-written lines per cutscene kind and speaker (40 per kind,
 * checked by `tools/cinema/check_bank.py`). Each mob's Groq brain still writes a fresh line first;
 * the bank is what plays when the brain is slow, offline or out of free quota (Groq's free plan
 * drops to 100 requests/day on 14 Dec 2026), so variety no longer depends on the network.
 *
 * Placeholders: {name} = player / MVP, {villain} = the villain in the scene, {partner} = the other
 * villain. A line whose placeholder has no value is skipped. Speaker ids = VoiceCharacter ids.
 */
object LineBank {
    private const val TAG = "LineBank"
    const val PATH = "cinema/lines/bank_v1.json"
    private val PH = Regex("\\{(\\w+)\\}")

    @Volatile private var beats: Map<String, Map<String, List<String>>> = emptyMap()

    val loaded: Boolean get() = beats.isNotEmpty()

    /** Reads the bank once (≈50 KB, a few ms). Safe to call repeatedly. */
    fun init(context: Context) {
        if (loaded) return
        runCatching {
            context.applicationContext.assets.open(PATH).bufferedReader().use { it.readText() }
        }.mapCatching { parse(it) }
            .onSuccess { beats = it }
            .onFailure { Log.w(TAG, "line bank not loaded: ${it.message}") }
    }

    internal fun parse(json: String): Map<String, Map<String, List<String>>> {
        val root = JSONObject(json).getJSONObject("beats")
        val out = HashMap<String, Map<String, List<String>>>()
        root.keys().forEach { kind ->
            val sp = root.getJSONObject(kind)
            val m = HashMap<String, List<String>>()
            sp.keys().forEach { who ->
                val a = sp.getJSONArray(who)
                m[who] = (0 until a.length()).map { a.getString(it) }.filter { it.isNotBlank() }
            }
            out[kind] = m
        }
        return out
    }

    /** Lines for [kind] + [who] with placeholders filled; empty when the bank has none (or isn't loaded). */
    fun lines(kind: String, who: String, values: Map<String, String>): List<String> =
        beats[kind]?.get(who).orEmpty().mapNotNull { fill(it, values) }

    /** Fills {placeholders}; null when one has no value (that line can't be used in this scene). */
    fun fill(line: String, values: Map<String, String>): String? {
        var missing = false
        val out = PH.replace(line) { m ->
            val v = values[m.groupValues[1]].orEmpty().trim()
            if (v.isEmpty()) { missing = true; "" } else v
        }
        return if (missing) null else out
    }
}
