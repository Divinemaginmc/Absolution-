package com.absolute.maginx.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.absolute.maginx.data.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .build()

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

/**
 * Free, keyless web search: live DuckDuckGo web results (the HTML endpoint), DuckDuckGo Instant Answers and
 * Wikipedia full-text search. If DuckDuckGo refuses (rate limit or captcha) the other two still answer.
 */
object WebSearch {
    private val tagRx = Regex("<[^>]+>")
    private val resultRx = Regex(
        "<a[^>]+class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>.*?class=\"result__snippet\"[^>]*>(.*?)</(?:a|td|div)>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private fun unhtml(s: String): String = s.replace(tagRx, "")
        .replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'").replace("&amp;", "&")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

    /** DuckDuckGo wraps links as //duckduckgo.com/l/?uddg=<real url>&rut=…; returns the real URL. */
    fun realUrl(href: String): String {
        val i = href.indexOf("uddg=")
        if (i < 0) return if (href.startsWith("//")) "https:$href" else href
        val raw = href.substring(i + 5).substringBefore('&')
        return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }

    /** Parses DuckDuckGo HTML results into sources (ads skipped). Pure, unit-tested. */
    fun parseDdgHtml(html: String, max: Int = 6): List<Source> = resultRx.findAll(html)
        .map { m -> Source(unhtml(m.groupValues[2]).take(90), realUrl(m.groupValues[1]), unhtml(m.groupValues[3])) }
        .filter { it.url.startsWith("http") && !it.url.contains("duckduckgo.com/y.js") && it.title.isNotBlank() }
        .distinctBy { it.url }
        .take(max)
        .toList()

    suspend fun search(query: String): List<Source> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Source>()
        runCatching {
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=${enc(query)}&kl=wt-wt")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            http.newCall(req).execute().use { r -> if (r.isSuccessful) out += parseDdgHtml(r.body?.string().orEmpty(), 5) }
        }.onFailure { Log.d("MaginX", "ddg html: ${it.message}") }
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
        out.distinctBy { it.url }.take(8)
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

    /** Image-edit models on gen.pollinations.ai that are not paid-only, best first. */
    val EDIT_MODELS = listOf("microsoft/mai-image-2.7-flash", "microsoft/mai-image-2.6-flash", "microsoft/mai-image-2.7")

    /**
     * Edits the user's own photo with an instruction ("turn this into an anime illustration"):
     * POST /v1/images/edits (OpenAI-compatible, multipart). Needs a gen.pollinations.ai key; returns null when
     * every model refuses, so the caller can fall back to describe-then-draw.
     */
    suspend fun edit(photo: File, instruction: String, aspect: Aspect, key: String, outDir: File): Pair<File, String>? = withContext(Dispatchers.IO) {
        if (key.isBlank() || !photo.exists()) return@withContext null
        for (model in EDIT_MODELS) {
            val f = runCatching {
                val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("model", model)
                    .addFormDataPart("prompt", instruction.take(3000))
                    .addFormDataPart("size", "${aspect.w}x${aspect.h}")
                    .addFormDataPart("response_format", "b64_json")
                    .addFormDataPart("image", photo.name, photo.asRequestBody("image/jpeg".toMediaType()))
                    .build()
                val req = Request.Builder().url("https://gen.pollinations.ai/v1/images/edits")
                    .header("Authorization", "Bearer $key").header("User-Agent", "MAGIN-X/1.2 (Android)")
                    .post(body).build()
                imageHttp.newCall(req).execute().use { r ->
                    val txt = r.body?.string().orEmpty()
                    if (!r.isSuccessful) { Log.d("MaginX", "edit $model: ${r.code} ${txt.take(200)}"); return@use null }
                    val d = JSONObject(txt).optJSONArray("data")?.optJSONObject(0) ?: return@use null
                    val b64 = d.optString("b64_json")
                    val bytes = if (b64.isNotBlank()) Base64.decode(b64, Base64.DEFAULT) else {
                        val u = d.optString("url")
                        if (u.isBlank()) null else imageHttp.newCall(Request.Builder().url(u).build()).execute().use { it.body?.bytes() }
                    }
                    if (bytes == null || bytes.size < 2_000) return@use null
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                    outDir.mkdirs()
                    val out = File(outDir, "mx_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    out
                }
            }.onFailure { Log.d("MaginX", "edit $model: ${it.message}") }.getOrNull()
            if (f != null) return@withContext f to model.substringAfter('/')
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
