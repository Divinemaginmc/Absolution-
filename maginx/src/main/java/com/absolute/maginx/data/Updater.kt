package com.absolute.maginx.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
 * downloads the published APK (one or more parts, joined in order), verifies SHA-256, and commits an
 * Android [PackageInstaller.Session] (with Android 12+ `USER_ACTION_NOT_REQUIRED` seamless self-update
 * support, launching Android's confirmation prompt automatically when required).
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

    /**
     * Installs [apk] via Android's [PackageInstaller.Session] (Android 12+ self-update stream),
     * falling back to `ACTION_VIEW` FileProvider only if session creation fails.
     */
    fun install(ctx: Context, apk: File): Boolean {
        val appCtx = ctx.applicationContext
        val sessionOk = runCatching {
            val pi = appCtx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(appCtx.packageName)
                if (apk.length() > 0L) setSize(apk.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = pi.createSession(params)
            pi.openSession(sessionId).use { session ->
                session.openWrite("maginx-update.apk", 0, apk.length()).use { out ->
                    apk.inputStream().buffered().use { inp -> inp.copyTo(out, 64 * 1024) }
                    session.fsync(out)
                }
                val callback = Intent(appCtx, UpdateReceiver::class.java).setPackage(appCtx.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(appCtx, sessionId, callback, flags)
                session.commit(pending.intentSender)
            }
            true
        }.getOrDefault(false)
        if (sessionOk) return true
        return installFallbackView(appCtx, apk)
    }

    private fun installFallbackView(ctx: Context, apk: File): Boolean = runCatching {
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

/** Receives [PackageInstaller] session callbacks, launching confirmation UI when Android requires user approval. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
                }
                if (confirm != null) {
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "MAGIN X updated.", Toast.LENGTH_SHORT).show()
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                Toast.makeText(
                    context,
                    "MAGIN X now uses official release signing — uninstall the old debug copy once, then install the new APK.",
                    Toast.LENGTH_LONG
                ).show()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { /* user cancelled */ }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                if (status != PackageInstaller.STATUS_SUCCESS && msg.isNotBlank()) {
                    Toast.makeText(context, "Update couldn't finish: $msg", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
