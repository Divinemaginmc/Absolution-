package com.absolute.maginx.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.IOException

/** A SAF grant to precisely the same primary Downloads directory used by Termux. */
internal object VideoFiles {
    private const val AUTHORITY = "com.android.externalstorage.documents"
    private const val DIR = "primary:Download/MAGIN-X-Creative"
    private val extensions = setOf("mp4", "mov", "mkv", "webm")
    private const val LIMIT = 1_000_000_000L
    data class Clip(val name: String, val uri: Uri)

    fun isCreativeFolder(tree: Uri): Boolean = try {
        tree.authority == AUTHORITY && DocumentsContract.getTreeDocumentId(tree) == DIR
    } catch (_: Exception) { false }

    fun clips(resolver: ContentResolver, tree: Uri): List<Clip> {
        require(isCreativeFolder(tree)) { "Select Downloads/MAGIN-X-Creative on internal storage." }
        val root = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val result = ArrayList<Clip>()
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (name.substringAfterLast('.', "").lowercase() in extensions)
                    result += Clip(name, DocumentsContract.buildDocumentUriUsingTree(tree, id))
            }
        } ?: throw IOException("Couldn't read the Creative folder. Select it again.")
        return result.sortedBy { it.name.lowercase() }
    }

    fun import(resolver: ContentResolver, tree: Uri, source: Uri): Clip {
        require(isCreativeFolder(tree)) { "Select Downloads/MAGIN-X-Creative on internal storage." }
        var sourceName: String? = null
        var size: Long? = null
        resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                if (!c.isNull(0)) sourceName = c.getString(0)
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        val original = sourceName ?: throw IOException("The file provider did not supply a filename.")
        val ext = original.substringAfterLast('.', "").lowercase()
        require(ext in extensions) { "Choose an MP4, MOV, MKV or WebM file." }
        require(size == null || size!! <= LIMIT) { "Video exceeds the 1 GB limit." }
        val stem = original.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(80).ifBlank { "video" }
        // Unique new document; never open the selected source for writing or overwrite an existing clip.
        val name = "${stem}_${java.util.UUID.randomUUID().toString().take(8)}.$ext"
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val dest = DocumentsContract.createDocument(resolver, parent, when (ext) {
            "mp4" -> "video/mp4"; "mov" -> "video/quicktime"; "webm" -> "video/webm"; else -> "video/x-matroska"
        }, name) ?: throw IOException("Couldn't create a copy in the Creative folder.")
        try {
            resolver.openInputStream(source)?.use { input ->
                (resolver.openOutputStream(dest, "w") ?: throw IOException("Couldn't write the copy.")).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > LIMIT) throw IOException("Video exceeds the 1 GB limit.")
                        output.write(buffer, 0, n)
                    }
                    if (total == 0L) throw IOException("The selected video is empty.")
                }
            } ?: throw IOException("Couldn't read the selected video.")
            val actual = clips(resolver, tree).firstOrNull { it.uri == dest }
                ?: throw IOException("The copied video could not be found in the Creative folder.")
            return actual
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, dest) }
            throw e
        }
    }
}
