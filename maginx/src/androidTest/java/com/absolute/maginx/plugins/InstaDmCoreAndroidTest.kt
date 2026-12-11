package com.absolute.maginx.plugins

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import javax.crypto.Cipher
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Dedicated core probe only: fake cookies, locally rejected input, emulator network disabled. */
@RunWith(AndroidJUnit4::class)
class InstaDmCoreAndroidTest {
    private fun fake(account: String, token: String) = """{"sessionid":"$token","csrftoken":"fake","ds_user_id":"$account"}"""
    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test fun encryptedRoundTripStaleLoginLogoutAndAccountSwitch() {
        val context = context()
        val a = InstaDmSession(context)
        val b = InstaDmSession(context)
        a.clear()
        try {
            val beforeLogin = a.snapshot()
            assertTrue(a.replaceIfCurrent(beforeLogin.revision, fake("1", "fake-cookie-value")))
            assertEquals(fake("1", "fake-cookie-value"), b.snapshot().cookies)
            val bytes = context.noBackupFilesDir.resolve("instadm-session-v1").readBytes()
            assertFalse(bytes.toString(Charsets.ISO_8859_1).contains("fake-cookie-value"))
            val old = a.snapshot()
            assertTrue(b.replaceIfCurrent(old.revision, fake("2", "new-account")))
            assertFalse(a.replaceIfCurrent(old.revision, fake("1", "late-rotation")))
            assertEquals(fake("2", "new-account"), b.snapshot().cookies)
            val pendingLogin = b.snapshot()
            a.clear()
            assertFalse(b.replaceIfCurrent(pendingLogin.revision, fake("1", "late-login")))
            assertNull(a.snapshot().cookies)
            val signedOut = a.snapshot()
            a.clear() // logout while already signed out must also invalidate old login attempts
            assertFalse(b.replaceIfCurrent(signedOut.revision, fake("1", "late-login")))
        } finally { a.clear() }
    }

    @Test fun switchingOffInvalidatesInFlightButRetainsSession() {
        val a = InstaDmSession(context()); val b = InstaDmSession(context())
        a.clear()
        try {
            assertTrue(a.replaceIfCurrent(a.snapshot().revision, fake("1", "original")))
            val beforeSwitch = b.snapshot()
            a.invalidate()
            assertEquals(fake("1", "original"), a.snapshot().cookies)
            assertFalse(b.replaceIfCurrent(beforeSwitch.revision, fake("1", "late")))
        } finally { a.clear() }
    }

    @Test fun concurrentStoresAllowOnlyOneStaleRevisionToWin() {
        val a = InstaDmSession(context()); val b = InstaDmSession(context())
        a.clear()
        try {
            assertTrue(a.replaceIfCurrent(a.snapshot().revision, fake("1", "initial")))
            val revision = a.snapshot().revision
            val gate = CountDownLatch(1); val done = CountDownLatch(2); val wins = AtomicInteger()
            val failures = AtomicInteger()
            listOf(a, b).forEachIndexed { index, store ->
                thread {
                    try {
                        gate.await()
                        if (store.replaceIfCurrent(revision, fake("1", "rotation$index"))) wins.incrementAndGet()
                    } catch (_: Exception) { failures.incrementAndGet() } finally { done.countDown() }
                }
            }
            gate.countDown()
            assertTrue(done.await(10, TimeUnit.SECONDS))
            assertEquals(0, failures.get()); assertEquals(1, wins.get())
        } finally { a.clear() }
    }

    @Test fun corruptSessionIsReportedAndCanBeDeletedOrReplaced() {
        val context = context(); val store = InstaDmSession(context)
        store.clear()
        try {
            context.noBackupFilesDir.resolve("instadm-session-v1").writeBytes(byteArrayOf(1, 2, 3))
            val damaged = store.snapshot()
            assertTrue(damaged.unreadable); assertNull(damaged.cookies)
            assertTrue(store.replaceIfCurrent(damaged.revision, fake("2", "fresh")))
            assertEquals(fake("2", "fresh"), store.snapshot().cookies)
        } finally { store.clear() }
    }

    @Test fun earlierFlatEncryptedSessionsRemainReadable() {
        val context = context(); val store = InstaDmSession(context)
        store.clear() // creates the same Android Keystore key as previous releases
        try {
            val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = (keystore.getEntry("maginx.instadm.session.v1", null) as KeyStore.SecretKeyEntry).secretKey
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key as SecretKey) }
            val bytes = byteArrayOf(1, cipher.iv.size.toByte()) + cipher.iv + cipher.doFinal(fake("1", "legacy").toByteArray())
            context.noBackupFilesDir.resolve("instadm-session-v1").writeBytes(bytes)
            assertEquals(fake("1", "legacy"), store.snapshot().cookies)
            assertTrue(store.replaceIfCurrent(store.snapshot().revision, fake("1", "updated")))
            assertEquals(fake("1", "updated"), store.snapshot().cookies)
        } finally { store.clear() }
    }

    @Test fun gomobileBindingIsPresentAndAdapterReachesLocalValidation() {
        val mobile = Class.forName("com.goldrift.instadm.core.mobile.Mobile")
        assertNotNull(mobile.getMethod("new_", String::class.java))
        val store = InstaDmSession(context()); store.clear()
        try {
            assertTrue(store.replaceIfCurrent(store.snapshot().revision, fake("1", "fake")))
            val core = InstaDmReflectionClient(fake("1", "fake"))
            try {
                assertEquals("1", InstaDmCookies.accountId(core.exportCookies()))
                // The real gomobile method must reject a missing thread before any network or send.
                val localFailure = runCatching { core.sendTextOnce("", "fake text") }.exceptionOrNull()
                assertNotNull(localFailure)
                assertTrue(generateSequence(localFailure) { it.cause }.any { it.message.orEmpty().contains("thread ID is required") })
            } finally { core.close() }
            // An empty thread ID is rejected upstream before a network request.
            val failure = runCatching { InstaDmCoreReader(store).thread("", 1) }.exceptionOrNull()
            assertNotNull(failure)
            assertTrue(generateSequence(failure) { it.cause }.any { it.message.orEmpty().contains("thread ID is required") })
        } finally { store.clear() }
    }
}
