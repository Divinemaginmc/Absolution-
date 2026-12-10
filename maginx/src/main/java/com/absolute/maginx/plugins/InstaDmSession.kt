package com.absolute.maginx.plugins

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.RandomAccessFile
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** A revision is opaque and contains no credentials. Never log or serialize the snapshot itself. */
internal class InstaDmSessionSnapshot(val revision: String, val cookies: String?, val unreadable: Boolean = false)

internal interface InstaDmSessionAccess {
    fun snapshot(): InstaDmSessionSnapshot
    fun isCurrent(revision: String): Boolean
    fun replaceIfCurrent(revision: String, cookies: String): Boolean
}

/** No-backup encrypted session. All app processes coordinate short transactions with an OS file lock. */
internal class InstaDmSession(context: Context) : InstaDmSessionAccess {
    private val dir = context.applicationContext.noBackupFilesDir
    private val file = AtomicFile(File(dir, "instadm-session-v1"))
    private val lockFile = File(dir, "instadm-session.lock")

    private fun <T> locked(block: () -> T): T = synchronized(processLock) {
        RandomAccessFile(lockFile, "rw").use { handle -> handle.channel.lock().use { block() } }
    }

    override fun snapshot(): InstaDmSessionSnapshot = locked { readLocked() }
    override fun isCurrent(revision: String): Boolean = locked { readLocked().revision == revision }

    /** Used for explicit login and rotation. A stale login/read may not restore a deleted or replaced session. */
    override fun replaceIfCurrent(revision: String, cookies: String): Boolean = locked {
        require(InstaDmCookies.accountId(cookies) != null)
        if (readLocked().revision != revision) return@locked false
        writeLocked(cookies)
        true
    }

    /** Removes the saved cookies locally and changes the revision even when already signed out. */
    fun clear() = locked { writeLocked(null) }

    /** Invalidates in-flight login/read snapshots while retaining a valid session for later re-enabling. */
    fun invalidate() = locked {
        val current = readLocked()
        writeLocked(current.cookies)
    }

    private fun readLocked(): InstaDmSessionSnapshot {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return InstaDmSessionSnapshot("absent", null)
        val blob = try { file.readFully() } catch (_: Exception) { return InstaDmSessionSnapshot("unreadable", null, true) }
        val revision = MessageDigest.getInstance("SHA-256").digest(blob).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return try {
            require(blob.size > 30 && blob[0].toInt() == 1 && blob[1].toInt() == 12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, blob.copyOfRange(2, 14)))
            val plaintext = cipher.doFinal(blob.copyOfRange(14, blob.size)).toString(Charsets.UTF_8)
            val obj = JSONObject(plaintext)
            // Earlier versions stored the flat cookie object directly. Keep those sessions readable.
            val cookies = if (obj.optString("format") == "maginx-instadm-session-v2") {
                if (obj.isNull("cookies")) null else obj.getString("cookies")
            } else plaintext
            require(cookies == null || InstaDmCookies.accountId(cookies) != null)
            InstaDmSessionSnapshot(revision, cookies)
        } catch (_: Exception) { InstaDmSessionSnapshot(revision, null, true) }
    }

    private fun writeLocked(cookies: String?) {
        val plaintext = JSONObject().put("format", "maginx-instadm-session-v2")
            .put("nonce", UUID.randomUUID().toString()).put("cookies", cookies ?: JSONObject.NULL).toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        val iv = cipher.iv
        require(iv.size == 12)
        val blob = byteArrayOf(1, iv.size.toByte()) + iv + cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val stream = file.startWrite()
        try { stream.write(blob); file.finishWrite(stream) } catch (e: Exception) { file.failWrite(stream); throw e }
    }

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        check(create) { "Session key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "maginx.instadm.session.v1"
        val processLock = Any()
    }
}
