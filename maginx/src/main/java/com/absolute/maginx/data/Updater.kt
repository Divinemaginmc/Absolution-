package com.absolute.maginx.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * In-app update (Owner Console → Announcements → "This is a MAGIN X update"):
 * downloads the published APK (one or more parts, joined in order), checks its SHA-256 against the release, then
 * opens Android's package installer. Android always asks the user to confirm; the app can never install silently.
 * Same signing key on every CI build, so the update installs over the current app and keeps all data.
 */
object Updater {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun dir(ctx: Context) = File(ctx.filesDir, "updates").apply { mkdirs() }

    /** The verified APK for [u] if it was already downloaded. */
    fun ready(ctx: Context, u: Cloud.Update): File? =
        File(dir(ctx), "maginx-${u.build}.apk").takeIf { it.exists() && it.length() > 0 && sha256(it) == u.sha256 }

    /** Downloads and verifies; [progress] gets 0..1. Returns the APK or throws with a user-readable message. */
    suspend fun download(ctx: Context, u: Cloud.Update, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        ready(ctx, u)?.let { return@withContext it }
        // Old downloads are useless once a newer build exists.
        dir(ctx).listFiles()?.forEach { it.delete() }
        val tmp = File(dir(ctx), "maginx-${u.build}.part")
        val total = u.parts.sumOf { it.second }.takeIf { it > 0 } ?: u.size.coerceAtLeast(1)
        var got = 0L
        val md = MessageDigest.getInstance("SHA-256")
        try {
            tmp.outputStream().buffered().use { out ->
                for ((url, _) in u.parts) {
                    http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                        if (!r.isSuccessful) throw IllegalStateException("Download failed (HTTP ${r.code}). Try again in a moment.")
                        val body = r.body ?: throw IllegalStateException("Empty download. Try again.")
                        body.byteStream().use { inp ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = inp.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n); md.update(buf, 0, n); got += n
                                progress((got.toFloat() / total).coerceIn(0f, 0.99f))
                            }
                        }
                    }
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (hex != u.sha256) throw IllegalStateException("The download was damaged (fingerprint mismatch). Try again.")
            val apk = File(dir(ctx), "maginx-${u.build}.apk")
            if (!tmp.renameTo(apk)) throw IllegalStateException("Couldn't save the update. Free some space and try again.")
            progress(1f)
            apk
        } catch (e: Exception) {
            tmp.delete()
            if (e is IllegalStateException || e is kotlinx.coroutines.CancellationException) throw e
            throw IllegalStateException("Download interrupted. Check your internet and try again.")
        }
    }

    /** Android 8+: the user must allow MAGIN X to install apps once. */
    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    /** Opens the "Install unknown apps" switch for MAGIN X. */
    fun openInstallPermission(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Hands the verified APK to Android's package installer (the user taps Update there). */
    fun install(ctx: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        true
    }.getOrDefault(false)

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered().use { inp ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
