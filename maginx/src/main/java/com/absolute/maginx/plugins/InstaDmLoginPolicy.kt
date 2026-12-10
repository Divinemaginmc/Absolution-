package com.absolute.maginx.plugins

import java.net.URI
import org.json.JSONObject

/** Strict top-level navigation/capture policy; never expose cookie values in errors. */
internal object InstaDmLoginPolicy {
    private val blocked = listOf("/accounts/login", "/accounts/emailsignup", "/emailsignup", "/challenge", "/checkpoint", "/consent", "/privacy/consent", "/accounts/suspended")
    fun allowed(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme.equals("https", true) && uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            (host == "instagram.com" || host.endsWith(".instagram.com"))
    }
    fun ready(url: String): Boolean {
        if (!allowed(url)) return false
        val path = runCatching { URI(url).path.orEmpty().lowercase() }.getOrDefault("")
        return blocked.none { path == it || path.startsWith("$it/") }
    }
    fun cookiesJson(header: String?): String? {
        if (header.isNullOrBlank() || header.length > 65536) return null
        val cookies = linkedMapOf<String, String>()
        header.split(';').forEach { part ->
            val split = part.indexOf('=')
            if (split > 0) {
                val name = part.substring(0, split).trim()
                val value = part.substring(split + 1).trim()
                if (name.matches(Regex("[A-Za-z0-9_]+")) && value.isNotBlank() && value.none { Character.isISOControl(it) }) cookies[name] = value
            }
        }
        if (listOf("sessionid", "csrftoken", "ds_user_id").any { cookies[it].isNullOrBlank() }) return null
        return JSONObject(cookies as Map<*, *>).toString()
    }
}
