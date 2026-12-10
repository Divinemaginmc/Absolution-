package com.absolute.maginx.plugins

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Instagram session is never exposed to model tools or normal app backup. */
internal class InstaDmSession(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.noBackupFilesDir, "instadm-session-v1"))
    private val lock = Any()

    fun exists(): Boolean = file.baseFile.isFile

    fun read(): String? = synchronized(lock) {
        if (!exists()) return@synchronized null
        runCatching {
            val blob = file.readFully()
            require(blob.size > 30 && blob[0].toInt() == 1 && blob[1].toInt() == 12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(2, 14)))
            cipher.doFinal(blob.copyOfRange(14, blob.size)).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    fun save(cookies: String) = synchronized(lock) {
        require(cookies.isNotBlank() && cookies.length <= 65536)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        require(iv.size == 12)
        val blob = byteArrayOf(1, iv.size.toByte()) + iv + cipher.doFinal(cookies.toByteArray(Charsets.UTF_8))
        val stream = file.startWrite()
        try { stream.write(blob); file.finishWrite(stream) } catch (e: Exception) { file.failWrite(stream); throw e }
    }

    fun clear() = synchronized(lock) { file.delete() }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }

    private companion object { const val KEY_ALIAS = "maginx.instadm.session.v1" }
}
