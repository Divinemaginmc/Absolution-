package com.absolute.maginx.ai

import java.io.File
import java.security.MessageDigest

/** Stores a complete single-file website under the app's private files directory. */
object WebsiteFiles {
    private val htmlStart = Regex("(?i)<html(?:\\s|>)")
    private val htmlEnd = Regex("(?i)</html\\s*>")
    private val resourceTag = Regex("(?is)<(?:script|img|link|source|video|audio)\\b[^>]*>")
    private val resourceAttr = Regex("(?i)\\b(?:src|href)\\s*=\\s*[\"']([^\"']+)[\"']")

    /** Refuse partial responses and legacy multi-file projects rather than exporting a broken file. */
    fun html(files: Map<String, String>): String {
        require(files.size == 1 && files.keys.single().equals("index.html", ignoreCase = true)) {
            "This version is not a standalone index.html. Ask MAGIN X to make a single-file website first."
        }
        val html = files.values.single()
        require(html.length <= 2_000_000 && htmlStart.containsMatchIn(html) && htmlEnd.containsMatchIn(html)) {
            "The HTML is incomplete or too large. Retry the website build."
        }
        for (tag in resourceTag.findAll(html)) {
            val ref = resourceAttr.find(tag.value)?.groupValues?.get(1)?.trim() ?: continue
            require(ref.startsWith("https://", true) || ref.startsWith("http://", true) ||
                ref.startsWith("data:", true) || ref.startsWith("blob:", true) || ref.startsWith("#")) {
                "The HTML references a local asset ($ref). Ask MAGIN X to embed it in the HTML."
            }
        }
        return html
    }

    private fun key(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** Delete only private generated copies for this chat, not files the user exported elsewhere. */
    @Synchronized
    fun delete(root: File, threadId: String) { File(root, key(threadId)).deleteRecursively() }

    /** thread and message IDs are hashed so model/user-controlled names never become paths. */
    @Synchronized
    fun save(root: File, threadId: String, msgId: String, files: Map<String, String>): File {
        val body = html(files)
        val dir = File(File(root, key(threadId)), key(msgId))
        check(dir.isDirectory || dir.mkdirs()) { "Couldn't create website folder." }
        val target = File(dir, "index.html")
        // Background completion and the visible project card may save the same version at once.
        // Each write gets its own temporary file; the lock also serializes saves with private deletion.
        val tmp = File.createTempFile("index-", ".tmp", dir)
        try {
            tmp.writeText(body, Charsets.UTF_8)
            check(tmp.renameTo(target)) { "Couldn't save website file." }
        } finally { if (tmp.exists()) tmp.delete() }
        return target
    }
}
