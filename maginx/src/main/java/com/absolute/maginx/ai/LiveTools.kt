package com.absolute.maginx.ai

import android.util.Log
import com.absolute.maginx.data.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Live-data plugins. All free and keyless, so they work for every user without sign-up:
 * Open-Meteo (weather), ExchangeRate-API open endpoint (currency), CoinGecko (crypto),
 * Free Dictionary API, Jikan / MyAnimeList (anime) and Open Library (books).
 *
 * [detect] is pure (unit-tested); [run] fetches and returns the data as [Source]s, which the prompt builder
 * hands to the model as numbered sources, so answers cite real, current numbers.
 */
object LiveTools {

    data class Plug(val id: String, val name: String, val by: String, val desc: String, val emoji: String, val example: String, val category: String)

    val plugs = listOf(
        Plug("weather", "Weather", "Open-Meteo", "Live weather and a 3-day forecast for any city in the world.", "🌦️", "Weather in Tokyo", "Live data"),
        Plug("currency", "Currency converter", "ExchangeRate-API", "Live exchange rates for 160 currencies, yen, shillings, dollars and more.", "💱", "100 USD to JPY", "Live data"),
        Plug("crypto", "Crypto prices", "CoinGecko", "Live Bitcoin, Ethereum, Solana and other coin prices with 24 h change.", "🪙", "Bitcoin price", "Live data"),
        Plug("dictionary", "Dictionary", "Free Dictionary API", "Definitions, examples, synonyms and pronunciation.", "📖", "Define serendipity", "Knowledge"),
        Plug("anime", "Anime", "Jikan · MyAnimeList", "Scores, episodes, status and synopsis of any anime.", "🎌", "Anime Solo Leveling", "Knowledge"),
        Plug("books", "Books", "Open Library", "Find books by title or author with first-publish years.", "📚", "Books by Haruki Murakami", "Knowledge")
    )

    sealed class Ask(val plug: String) {
        data class Weather(val place: String) : Ask("weather")
        data class Currency(val amount: Double, val from: String, val to: String) : Ask("currency")
        data class Crypto(val coin: String) : Ask("crypto")
        data class Define(val word: String) : Ask("dictionary")
        data class Anime(val title: String) : Ask("anime")
        data class Books(val query: String, val byAuthor: Boolean) : Ask("books")
    }

    // ------------------------------------------------------------------ detection (pure)

    private val currencyNames: Map<String, String> = mapOf(
        "usd" to "USD", "dollar" to "USD", "dollars" to "USD", "$" to "USD", "bucks" to "USD",
        "kes" to "KES", "ksh" to "KES", "kshs" to "KES", "shilling" to "KES", "shillings" to "KES",
        "jpy" to "JPY", "yen" to "JPY", "¥" to "JPY",
        "eur" to "EUR", "euro" to "EUR", "euros" to "EUR", "€" to "EUR",
        "gbp" to "GBP", "pound" to "GBP", "pounds" to "GBP", "£" to "GBP", "quid" to "GBP",
        "inr" to "INR", "rupee" to "INR", "rupees" to "INR",
        "cny" to "CNY", "yuan" to "CNY", "rmb" to "CNY",
        "krw" to "KRW", "won" to "KRW", "ngn" to "NGN", "naira" to "NGN",
        "zar" to "ZAR", "rand" to "ZAR", "aed" to "AED", "dirham" to "AED", "dirhams" to "AED",
        "sar" to "SAR", "riyal" to "SAR", "ugx" to "UGX", "tzs" to "TZS", "rwf" to "RWF", "etb" to "ETB",
        "cad" to "CAD", "aud" to "AUD", "nzd" to "NZD", "chf" to "CHF", "franc" to "CHF", "francs" to "CHF",
        "sek" to "SEK", "nok" to "NOK", "dkk" to "DKK", "pln" to "PLN", "try" to "TRY", "lira" to "TRY",
        "brl" to "BRL", "real" to "BRL", "reais" to "BRL", "mxn" to "MXN", "peso" to "MXN", "pesos" to "MXN",
        "rub" to "RUB", "ruble" to "RUB", "rubles" to "RUB", "hkd" to "HKD", "sgd" to "SGD", "thb" to "THB", "baht" to "THB",
        "php" to "PHP", "idr" to "IDR", "rupiah" to "IDR", "myr" to "MYR", "ringgit" to "MYR", "egp" to "EGP", "ghs" to "GHS", "cedi" to "GHS"
    )

    private val coins: Map<String, String> = mapOf(
        "bitcoin" to "bitcoin", "btc" to "bitcoin", "ethereum" to "ethereum", "eth" to "ethereum",
        "solana" to "solana", "dogecoin" to "dogecoin", "doge" to "dogecoin", "xrp" to "ripple", "ripple" to "ripple",
        "cardano" to "cardano", "bnb" to "binancecoin", "litecoin" to "litecoin", "ltc" to "litecoin",
        "toncoin" to "the-open-network", "tether" to "tether", "usdt" to "tether", "pepe" to "pepe", "shiba" to "shiba-inu"
    )

    private val weatherRx = Regex("\\b(weather|forecast|temperature|raining|rain|snowing|snow|humidity|humid|sunny|hot outside|cold outside)\\b", RegexOption.IGNORE_CASE)
    private val placeRx = Regex("\\b(?:in|at|for|around)\\s+([\\p{L}][\\p{L} .'-]{1,40})", RegexOption.IGNORE_CASE)
    private val timeTail = Regex("\\s+(today|tomorrow|tonight|now|right now|this week|this weekend|next week|currently|like|please|pls)\\b.*$", RegexOption.IGNORE_CASE)
    private val amountRx = Regex("([$€£¥]?)\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s*([a-z$€£¥]{1,9})?\\s+(?:to|in|into|=|->)\\s+([a-z$€£¥]{1,9})\\b", RegexOption.IGNORE_CASE)
    private val pairRx = Regex("\\b([a-z]{3,9})\\s+(?:to|vs|in|into|against)\\s+([a-z]{3,9})\\b", RegexOption.IGNORE_CASE)
    private val rateWords = Regex("\\b(rate|rates|exchange|convert|conversion|worth)\\b", RegexOption.IGNORE_CASE)
    private val priceWords = Regex("\\b(price|prices|worth|value|cost|how much|trading|market|chart|today)\\b", RegexOption.IGNORE_CASE)
    private val defineRx = Regex(
        "^(?:please\\s+)?(?:define|definition of|meaning of|what(?:'s| is) the meaning of|what does)\\s+[\"'“]?([\\p{L}][\\p{L}'-]{1,30}(?:\\s[\\p{L}'-]{1,20})?)[\"'”]?(?:\\s+mean)?\\s*[?.!]*$",
        RegexOption.IGNORE_CASE
    )
    private val animeA = Regex("\\banime\\s+(?:called\\s+|named\\s+|series\\s+)?[\"“]?([\\p{L}\\d][^?\"”!.,]{1,60})", RegexOption.IGNORE_CASE)
    private val animeB = Regex("\\b(?:about|is|watch|rate|review|of)\\s+(?:the\\s+)?([\\p{L}\\d][^?\"”!.,]{1,50}?)\\s+anime\\b", RegexOption.IGNORE_CASE)
    private val animeStop = Regex("^(recommend|recommendations|like|to |for |that |with |shows|series|movies|is |are |was |and |or |i |you |me |girl|boy|style|art|character|characters|fan|fans|good|best|top|new|old)", RegexOption.IGNORE_CASE)
    private val booksBy = Regex("\\bbooks?\\s+(?:by|from|written by)\\s+([\\p{L}][\\p{L} .'-]{1,50})", RegexOption.IGNORE_CASE)
    private val bookTitled = Regex("\\bbook\\s+(?:called|named|titled)\\s+[\"“]?([\\p{L}\\d][^?\"”!.]{1,60})", RegexOption.IGNORE_CASE)

    private fun cur(token: String?): String? = token?.lowercase(Locale.ROOT)?.trim()?.let { currencyNames[it] }

    private fun cleanPlace(raw: String): String = raw.replace(timeTail, "").trim().trimEnd('?', '.', '!', ',').trim()

    /** What live data the message asks for. Empty when it asks for none. */
    fun detect(text: String): List<Ask> {
        val t = text.trim()
        if (t.isEmpty() || t.length > 400) return emptyList()
        val out = mutableListOf<Ask>()

        if (weatherRx.containsMatchIn(t)) {
            val after = t.substring(weatherRx.find(t)!!.range.first)
            val m = placeRx.find(after) ?: placeRx.find(t)
            val place = m?.let { cleanPlace(it.groupValues[1]) }.orEmpty()
            if (place.length >= 2 && place.lowercase(Locale.ROOT) !in setOf("the", "my area", "here", "general")) out += Ask.Weather(place)
        }

        amountRx.find(t)?.let { m ->
            val amount = m.groupValues[2].replace(",", "").toDoubleOrNull()
            val from = cur(m.groupValues[3].ifBlank { m.groupValues[1] })
            val to = cur(m.groupValues[4])
            if (amount != null && from != null && to != null && from != to) out += Ask.Currency(amount, from, to)
        }
        if (out.none { it is Ask.Currency } && rateWords.containsMatchIn(t)) {
            pairRx.findAll(t).firstNotNullOfOrNull { m ->
                val a = cur(m.groupValues[1]); val b = cur(m.groupValues[2])
                if (a != null && b != null && a != b) Ask.Currency(1.0, a, b) else null
            }?.let { out += it }
        }

        if (priceWords.containsMatchIn(t)) {
            Regex("\\b[\\p{L}]+\\b").findAll(t.lowercase(Locale.ROOT)).map { it.value }
                .firstNotNullOfOrNull { coins[it] }?.let { out += Ask.Crypto(it) }
        }

        defineRx.find(t)?.let { out += Ask.Define(it.groupValues[1].trim().removeSuffix(" mean").trim()) }

        listOfNotNull(animeA.find(t)?.groupValues?.get(1), animeB.find(t)?.groupValues?.get(1))
            .map { it.trim() }
            .firstOrNull { it.length >= 2 && !animeStop.containsMatchIn(it) }
            ?.let { out += Ask.Anime(it.take(60)) }

        booksBy.find(t)?.let { out += Ask.Books(it.groupValues[1].trim().trimEnd('?', '.', '!'), byAuthor = true) }
            ?: bookTitled.find(t)?.let { out += Ask.Books(it.groupValues[1].trim(), byAuthor = false) }

        return out.distinctBy { it.plug }
    }

    // ------------------------------------------------------------------ fetching

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).header("User-Agent", "MAGIN-X/1.2 (Android; free plugins)").build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.onFailure { Log.d("MaginX", "live: ${it.message}") }.getOrNull()

    /** Runs every detected, enabled plugin in parallel (max ~12 s). */
    suspend fun run(text: String, enabled: (String) -> Boolean): List<Source> = withContext(Dispatchers.IO) {
        val asks = detect(text).filter { enabled(it.plug) }
        if (asks.isEmpty()) return@withContext emptyList()
        withTimeoutOrNull(13_000) {
            coroutineScope { asks.map { a -> async { runCatching { fetch(a) }.getOrNull() } }.awaitAll().filterNotNull() }
        } ?: emptyList()
    }

    private fun fetch(a: Ask): Source? = when (a) {
        is Ask.Weather -> weather(a.place)
        is Ask.Currency -> currency(a)
        is Ask.Crypto -> crypto(a.coin)
        is Ask.Define -> define(a.word)
        is Ask.Anime -> anime(a.title)
        is Ask.Books -> books(a)
    }

    private fun weatherText(code: Int): String = when (code) {
        0 -> "clear sky"; 1 -> "mainly clear"; 2 -> "partly cloudy"; 3 -> "overcast"
        45, 48 -> "fog"; 51, 53, 55 -> "drizzle"; 56, 57 -> "freezing drizzle"
        61 -> "light rain"; 63 -> "rain"; 65 -> "heavy rain"; 66, 67 -> "freezing rain"
        71 -> "light snow"; 73 -> "snow"; 75 -> "heavy snow"; 77 -> "snow grains"
        80, 81 -> "rain showers"; 82 -> "violent rain showers"; 85, 86 -> "snow showers"
        95 -> "thunderstorm"; 96, 99 -> "thunderstorm with hail"; else -> "code $code"
    }

    private fun weather(place: String): Source? {
        val geo = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name=${enc(place)}") ?: return null)
            .optJSONArray("results")?.optJSONObject(0) ?: return null
        val lat = geo.optDouble("latitude"); val lon = geo.optDouble("longitude")
        val name = listOf(geo.optString("name"), geo.optString("admin1"), geo.optString("country")).filter { it.isNotBlank() }.distinct().joinToString(", ")
        val o = JSONObject(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&timezone=auto&forecast_days=3" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,precipitation" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
            ) ?: return null
        )
        val c = o.optJSONObject("current") ?: return null
        val d = o.optJSONObject("daily")
        val text = buildString {
            append("Live weather for $name (local time ${c.optString("time").replace('T', ' ')}): ")
            append("${c.optDouble("temperature_2m")}°C, feels like ${c.optDouble("apparent_temperature")}°C, ")
            append("${weatherText(c.optInt("weather_code"))}, humidity ${c.optInt("relative_humidity_2m")}%, wind ${c.optDouble("wind_speed_10m")} km/h, ")
            append("precipitation ${c.optDouble("precipitation")} mm.")
            if (d != null) {
                val days = d.optJSONArray("time") ?: JSONArray()
                append(" Forecast:")
                for (i in 0 until minOf(3, days.length())) {
                    append(" ${days.optString(i)}: ${weatherText(d.optJSONArray("weather_code")?.optInt(i) ?: -1)}, ")
                    append("${d.optJSONArray("temperature_2m_min")?.optDouble(i)}–${d.optJSONArray("temperature_2m_max")?.optDouble(i)}°C, ")
                    append("rain chance ${d.optJSONArray("precipitation_probability_max")?.optInt(i)}%.")
                }
            }
        }
        return Source("Weather · $name (Open-Meteo)", "https://open-meteo.com/", text)
    }

    private fun currency(a: Ask.Currency): Source? {
        val o = JSONObject(get("https://open.er-api.com/v6/latest/${a.from}") ?: return null)
        if (o.optString("result") != "success") return null
        val rate = o.optJSONObject("rates")?.optDouble(a.to, Double.NaN) ?: return null
        if (rate.isNaN()) return null
        val total = a.amount * rate
        val text = "Live exchange rate (updated ${o.optString("time_last_update_utc")}): 1 ${a.from} = ${"%.4f".format(Locale.US, rate)} ${a.to}. " +
            "${"%,.2f".format(Locale.US, a.amount)} ${a.from} = ${"%,.2f".format(Locale.US, total)} ${a.to}. " +
            "Rates are mid-market; banks and M-Pesa/forex bureaus add a margin."
        return Source("Exchange rate ${a.from} → ${a.to} (ExchangeRate-API)", "https://www.exchangerate-api.com/", text)
    }

    private fun crypto(id: String): Source? {
        val o = JSONObject(
            get("https://api.coingecko.com/api/v3/simple/price?ids=$id&vs_currencies=usd,eur,jpy,kes&include_24hr_change=true&include_market_cap=true") ?: return null
        ).optJSONObject(id) ?: return null
        val text = "Live price of $id: $${"%,.4f".format(Locale.US, o.optDouble("usd"))} USD, €${"%,.2f".format(Locale.US, o.optDouble("eur"))}, " +
            "¥${"%,.0f".format(Locale.US, o.optDouble("jpy"))}, KSh ${"%,.2f".format(Locale.US, o.optDouble("kes"))}. " +
            "24 h change ${"%.2f".format(Locale.US, o.optDouble("usd_24h_change"))}%. Market cap $${"%,.0f".format(Locale.US, o.optDouble("usd_market_cap"))}. " +
            "Crypto is volatile; this is not financial advice."
        return Source("Crypto · $id (CoinGecko)", "https://www.coingecko.com/en/coins/$id", text)
    }

    private fun define(word: String): Source? {
        val arr = JSONArray(get("https://api.dictionaryapi.dev/api/v2/entries/en/${enc(word.lowercase(Locale.ROOT))}") ?: return null)
        val e = arr.optJSONObject(0) ?: return null
        val text = buildString {
            append("Dictionary entry for \"${e.optString("word")}\"")
            e.optString("phonetic").takeIf { it.isNotBlank() }?.let { append(" ($it)") }
            append(":")
            val meanings = e.optJSONArray("meanings") ?: JSONArray()
            for (i in 0 until minOf(3, meanings.length())) {
                val m = meanings.optJSONObject(i) ?: continue
                val defs = m.optJSONArray("definitions") ?: continue
                for (j in 0 until minOf(2, defs.length())) {
                    val d = defs.optJSONObject(j) ?: continue
                    append(" [${m.optString("partOfSpeech")}] ${d.optString("definition")}")
                    d.optString("example").takeIf { it.isNotBlank() }?.let { append(" Example: \"$it\".") }
                }
                val syn = m.optJSONArray("synonyms")
                if (syn != null && syn.length() > 0) append(" Synonyms: " + (0 until minOf(5, syn.length())).joinToString(", ") { syn.optString(it) } + ".")
            }
        }
        return Source("Dictionary · ${e.optString("word")}", "https://en.wiktionary.org/wiki/${enc(e.optString("word"))}", text)
    }

    private fun anime(title: String): Source? {
        val arr = JSONObject(get("https://api.jikan.moe/v4/anime?limit=2&sfw=true&q=${enc(title)}") ?: return null).optJSONArray("data") ?: return null
        if (arr.length() == 0) return null
        val text = buildString {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                append("${a.optString("title_english").ifBlank { a.optString("title") }} (${a.optString("title_japanese")}): ")
                append("${a.optString("type")}, ${a.optString("episodes").takeIf { it != "null" } ?: "?"} episodes, ${a.optString("status")}, ")
                append("score ${a.optString("score").takeIf { it != "null" } ?: "n/a"} by ${a.optInt("scored_by")} users, rank #${a.optString("rank")}, ")
                append("aired ${a.optJSONObject("aired")?.optString("string")}. ")
                val studios = a.optJSONArray("studios")
                if (studios != null && studios.length() > 0) append("Studio: ${studios.optJSONObject(0)?.optString("name")}. ")
                append("Synopsis: ${a.optString("synopsis").take(450)} ")
            }
        }
        val url = arr.optJSONObject(0)?.optString("url").orEmpty().ifBlank { "https://myanimelist.net/" }
        return Source("Anime · ${arr.optJSONObject(0)?.optString("title")} (MyAnimeList)", url, text.trim())
    }

    private fun books(a: Ask.Books): Source? {
        val q = if (a.byAuthor) "author=${enc(a.query)}" else "title=${enc(a.query)}"
        val docs = JSONObject(get("https://openlibrary.org/search.json?$q&limit=6&fields=title,author_name,first_publish_year,key") ?: return null)
            .optJSONArray("docs") ?: return null
        if (docs.length() == 0) return null
        val text = (0 until docs.length()).mapNotNull { docs.optJSONObject(it) }.joinToString("; ") { d ->
            "${d.optString("title")} by ${d.optJSONArray("author_name")?.optString(0) ?: "unknown"} (first published ${d.optString("first_publish_year").ifBlank { "?" }})"
        }
        return Source("Books · ${a.query} (Open Library)", "https://openlibrary.org/search?${q}", "Open Library results: $text.")
    }
}
