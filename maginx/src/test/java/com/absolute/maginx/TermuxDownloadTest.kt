package com.absolute.maginx

import com.absolute.maginx.linux.TermuxDownload
import org.junit.Assert.*
import org.junit.Test

class TermuxDownloadTest {
    private fun item(name: String, url: String) = """{"name":"$name","browser_download_url":"$url"}"""
    private val base = "https://github.com/termux/termux-app/releases/download/v0.118.3/"
    private fun apk(abi: String) = "termux-app_v0.118.3+github-debug_${abi}.apk"
    private fun json(vararg items: String) = """{"assets":[${items.joinToString(",")}]}"""

    @Test fun matchesPreferredAbiThenUniversal() {
        val a = apk("arm64-v8a")
        val u = apk("universal")
        val json = json(item(u, base + u), item(a, base + a))
        assertEquals(TermuxDownload.Target(base + a, false), TermuxDownload.choose(json, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(TermuxDownload.Target(base + u, false), TermuxDownload.choose(json, listOf("x86_64")))
    }

    @Test fun missingBadOrBlockedApiFallsBackToOfficialReleasePage() {
        val page = TermuxDownload.Target(TermuxDownload.RELEASES_PAGE, true)
        assertEquals(page, TermuxDownload.choose(null, listOf("arm64-v8a")))
        assertEquals(page, TermuxDownload.choose("{not json", listOf("arm64-v8a")))
        assertEquals(page, TermuxDownload.choose(json(), listOf("arm64-v8a")))
        assertEquals(page, TermuxDownload.choose(json(item(apk("arm64-v8a"), "https://evil.example/termux.apk")), listOf("arm64-v8a")))
        assertEquals(page, TermuxDownload.choose(json(item(apk("arm64-v8a"), "https://github.com/other/repo/releases/download/v1/app.apk")), listOf("arm64-v8a")))
    }

    @Test fun doesNotMistakeX86ForX86_64() {
        val x86 = apk("x86")
        val page = TermuxDownload.Target(TermuxDownload.RELEASES_PAGE, true)
        assertEquals(page, TermuxDownload.choose(json(item(x86, base + x86)), listOf("x86_64")))
    }
}
