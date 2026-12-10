package com.absolute.maginx.plugins

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Run only in the dedicated AAR probe. Fake cookies and locally rejected input; no network call. */
@RunWith(AndroidJUnit4::class)
class InstaDmCoreAndroidTest {
    @Test fun encryptedFakeSessionRoundTripAndDelete() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = InstaDmSession(context)
        store.clear()
        val fake = "{\"sessionid\":\"fake-cookie-value\",\"csrftoken\":\"fake\",\"ds_user_id\":\"1\"}"
        try {
            store.save(fake)
            assertEquals(fake, InstaDmSession(context).read())
            val bytes = context.noBackupFilesDir.resolve("instadm-session-v1").readBytes()
            assertFalse(bytes.toString(Charsets.ISO_8859_1).contains("fake-cookie-value"))
        } finally { store.clear() }
        assertNull(store.read())
    }

    @Test fun gomobileBindingIsPresentAndAdapterReachesLocalValidation() {
        val mobile = Class.forName("com.goldrift.instadm.core.mobile.Mobile")
        assertNotNull(mobile.getMethod("new_", String::class.java))
        // An empty thread ID is rejected inside the upstream core before it starts any network request.
        val reader = InstaDmCoreReader { "sessionid=fake; csrftoken=fake; ds_user_id=1" }
        val failure = runCatching { reader.thread("", 1) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(generateSequence(failure) { it.cause }.any { it.message.orEmpty().contains("thread ID is required") })
    }
}
