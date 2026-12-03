package com.absolute.maginx.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import com.absolute.maginx.data.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .build()

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

/** Free, keyless web search: DuckDuckGo Instant Answers + Wikipedia full-text search. */
object WebSearch {
    suspend fun search(query: String): List<Source> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Source>()
        runCatching {
            val req = Request.Builder()
                .url("https://api.duckduckgo.com/?q=${enc(query)}&format=json&no_html=1&skip_disambig=1")
                .header("User-Agent", "MAGIN-X/1.0 (Android)")
                .build()
            http.newCall(req).execute().use { r ->
                val o = JSONObject(r.body?.string().orEmpty())
                val abs = o.optString("AbstractText")
                if (abs.isNotBlank()) {
                    out += Source(o.optString("Heading").ifBlank { query }, o.optString("AbstractURL"), abs)
                }
                val answer = o.optString("Answer")
                if (answer.isNotBlank()) out += Source("Instant answer", "https://duckduckgo.com/?q=${enc(query)}", answer)
                val related = o.optJSONArray("RelatedTopics")
                if (related != null) {
                    for (i in 0 until minOf(related.length(), 4)) {
                        val item = related.optJSONObject(i) ?: continue
                        val text = item.optString("Text")
                        val url = item.optString("FirstURL")
                        if (text.isNotBlank() && url.isNotBlank()) out += Source(text.take(80), url, text)
                    }
                }
            }
        }.onFailure { Log.d("MaginX", "ddg: ${it.message}") }
        runCatching {
            val req = Request.Builder()
                .url("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&utf8=1&srlimit=4&srsearch=${enc(query)}")
                .header("User-Agent", "MAGIN-X/1.0 (Android; contact via app)")
                .build()
            http.newCall(req).execute().use { r ->
                val arr = JSONObject(r.body?.string().orEmpty()).optJSONObject("query")?.optJSONArray("search")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.getJSONObject(i)
                        val title = s.optString("title")
                        val snippet = s.optString("snippet").replace(Regex("<[^>]+>"), "").replace("&quot;", "\"").replace("&amp;", "&")
                        out += Source(title, "https://en.wikipedia.org/wiki/${title.replace(' ', '_')}", snippet)
                    }
                }
            }
        }.onFailure { Log.d("MaginX", "wiki: ${it.message}") }
        out.distinctBy { it.url }.take(6)
    }
}

/** Image generation: Pollinations (our key first, then the public endpoint). 90 s per try, one retry. Saves a JPEG. */
object ImageGen {
    data class Aspect(val label: String, val w: Int, val h: Int)

    val aspects = listOf(
        Aspect("1:1", 1024, 1024), Aspect("4:5", 896, 1120), Aspect("16:9", 1344, 768), Aspect("9:16", 768, 1344)
    )

    private val imageHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(95, TimeUnit.SECONDS)
        .build()

    private fun fetch(url: String, key: String, out: File): File? = runCatching {
        val b = Request.Builder().url(url).header("User-Agent", "MAGIN-X/1.1 (Android)")
        if (key.isNotBlank()) b.header("Authorization", "Bearer $key")
        imageHttp.newCall(b.build()).execute().use { r ->
            val type = r.header("Content-Type").orEmpty()
            if (!r.isSuccessful || !type.startsWith("image")) return@use null
            val bytes = r.body?.bytes() ?: return@use null
            if (bytes.size < 2_000) return@use null
            out.parentFile?.mkdirs()
            out.writeBytes(bytes)
            out
        }
    }.onFailure { Log.d("MaginX", "image: ${it.message}") }.getOrNull()

    private fun urls(prompt: String, w: Int, h: Int, seed: Long, key: String): List<Pair<String, String>> {
        val p = enc(prompt.take(900))
        return buildList {
            if (key.isNotBlank()) add("https://gen.pollinations.ai/image/$p?model=flux&width=$w&height=$h&seed=$seed&nologo=true" to key)
            add("https://image.pollinations.ai/prompt/$p?model=flux&width=$w&height=$h&seed=$seed&nologo=true" to "")
        }
    }

    suspend fun generate(prompt: String, aspect: Aspect, key: String, outDir: File): File? = withContext(Dispatchers.IO) {
        val seed = (System.currentTimeMillis() % 1_000_000L)
        repeat(2) { attempt ->
            for ((url, k) in urls(prompt, aspect.w, aspect.h, seed + attempt, key)) {
                fetch(url, k, File(outDir, "mx_${System.currentTimeMillis()}.jpg"))?.let { return@withContext it }
            }
        }
        null
    }

    /** Small template preview: free public endpoint first, our key only as a fallback. */
    suspend fun preview(prompt: String, seed: Int, key: String, out: File): File? = withContext(Dispatchers.IO) {
        val p = enc(prompt.take(600))
        val q = "model=flux&width=384&height=480&seed=$seed&nologo=true"
        fetch("https://image.pollinations.ai/prompt/$p?$q", "", out)
            ?: if (key.isNotBlank()) fetch("https://gen.pollinations.ai/image/$p?$q", key, out) else null
    }
}

/** Offline, free text-to-speech (Android engine). */
class Speaker(context: Context) {
    private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }

    init {
        runCatching { tts.setLanguage(Locale.getDefault()) }
        runCatching { tts.setSpeechRate(1.02f) }
    }

    fun speak(markdown: String) {
        if (!ready) return
        val text = PromptBuilder.speakable(markdown).take(3800)
        runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mx-${System.currentTimeMillis()}") }
    }

    fun isSpeaking(): Boolean = runCatching { tts.isSpeaking }.getOrDefault(false)

    fun stop() { runCatching { tts.stop() } }

    fun shutdown() { runCatching { tts.shutdown() } }
}
