package com.absolute.maginx.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

object Media {

    private val seq = AtomicInteger(0)

    private fun uniqueTag(): String = "${System.currentTimeMillis()}_${seq.incrementAndGet() and 0xFFF}"

    private fun rotateForExif(bmp: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.preScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.preScale(-1f, 1f) }
            else -> return bmp
        }
        return runCatching {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
                if (it !== bmp) bmp.recycle()
            }
        }.getOrDefault(bmp)
    }

    /** Copies a picked or captured photo, EXIF-rotated and scaled to <= [maxSide] px, as JPEG into [outDir]. */
    fun importPhoto(ctx: Context, uri: Uri, outDir: File, maxSide: Int = 1280): File? = runCatching {
        val orientation = ctx.contentResolver.openInputStream(uri)?.use {
            runCatching { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
                .getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val upright = rotateForExif(decoded, orientation)
        saveBitmap(upright, outDir, maxSide)
    }.getOrNull()

    fun saveBitmap(src: Bitmap, outDir: File, maxSide: Int = 1280): File? = runCatching {
        outDir.mkdirs()
        val scale = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        val f = File(outDir, "ph_${uniqueTag()}.jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        if (bmp !== src) bmp.recycle()
        f
    }.getOrNull()

    /** Small base64 JPEG for vision models. */
    fun base64Jpeg(path: String, maxSide: Int = 1024): String? = runCatching {
        val src = BitmapFactory.decodeFile(path) ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos)
        if (bmp !== src) bmp.recycle()
        src.recycle()
        Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    fun displayName(ctx: Context, uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "file_${uniqueTag()}"

    /** Copies any picked document into the Library folder. */
    fun importFile(ctx: Context, uri: Uri, outDir: File): File? = runCatching {
        outDir.mkdirs()
        val rawName = displayName(ctx, uri).replace(Regex("[^A-Za-z0-9._ -]"), "_")
        var f = File(outDir, rawName)
        if (f.exists()) {
            val base = rawName.substringBeforeLast('.', rawName)
            val ext = rawName.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
            f = File(outDir, "${base}_${seq.incrementAndGet()}$ext")
        }
        ctx.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(f).use { input.copyTo(it) } } ?: return null
        f
    }.getOrNull()

    private val textExt = listOf("txt", "md", "csv", "json", "kt", "java", "js", "ts", "py", "html", "css", "xml", "log", "yaml", "yml")

    /** Text content of a text-like file (capped), or null for binaries. */
    fun readText(file: File, cap: Int = 24_000): String? {
        if (file.extension.lowercase() !in textExt) return null
        return runCatching { file.readText().take(cap) }.getOrNull()
    }

    fun isImage(path: String): Boolean = path.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") }

    fun imageMime(file: File): String = when (file.extension.lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }

    /** Saves into Pictures/MAGIN X. Returns true on success (Android 10+). */
    fun saveToGallery(ctx: Context, file: File): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < 29 || !file.exists()) return false
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, imageMime(file))
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MAGIN X")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        val out = ctx.contentResolver.openOutputStream(uri) ?: return false
        out.use { stream -> file.inputStream().use { it.copyTo(stream) } }
        true
    }.getOrDefault(false)

    fun share(ctx: Context, file: File, mime: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun shareText(ctx: Context, text: String) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
