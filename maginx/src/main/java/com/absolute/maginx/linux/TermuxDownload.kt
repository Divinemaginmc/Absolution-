package com.absolute.maginx.linux

import com.absolute.maginx.plugins.PJson
import com.absolute.maginx.plugins.asObj
import com.absolute.maginx.plugins.list
import com.absolute.maginx.plugins.str
import java.net.URI

/** Browser-only Termux download selection. The API is optional; the official release page is the fallback. */
internal object TermuxDownload {
    const val RELEASES_PAGE = "https://github.com/termux/termux-app/releases/latest"
    private const val RELEASE_PATH = "/termux/termux-app/releases/download/"

    data class Target(val url: String, val isReleasePage: Boolean)

    fun choose(body: String?, supportedAbis: List<String>): Target {
        val assets = PJson.obj(body).list("assets").mapNotNull { it.asObj() }
        fun matching(abi: String) = assets.firstNotNullOfOrNull { asset ->
            val name = asset.str("name").orEmpty()
            val url = asset.str("browser_download_url").orEmpty()
            if (name.endsWith("_${abi}.apk") && officialApk(url)) url else null
        }
        val apk = supportedAbis.firstNotNullOfOrNull(::matching) ?: matching("universal")
        return if (apk == null) Target(RELEASES_PAGE, true) else Target(apk, false)
    }

    private fun officialApk(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme == "https" && uri.host == "github.com" && uri.userInfo == null && uri.port == -1 &&
            uri.rawQuery == null && uri.rawFragment == null && uri.path.startsWith(RELEASE_PATH) &&
            uri.path.endsWith(".apk") && !uri.path.split('/').contains("..")
    }.getOrDefault(false)
}
