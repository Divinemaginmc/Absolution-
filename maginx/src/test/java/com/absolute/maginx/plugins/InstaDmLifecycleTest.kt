package com.absolute.maginx.plugins

import org.junit.Assert.*
import org.junit.Test

/** Deterministic offline tests. No account or Instagram service is involved. */
class InstaDmLifecycleTest {
    private fun cookies(account: String, token: String) = """{"sessionid":"$token","csrftoken":"fake","ds_user_id":"$account"}"""
    private class Store(initial: String?) : InstaDmSessionAccess {
        var value = initial
        var revision = 0
        override fun snapshot() = InstaDmSessionSnapshot(revision.toString(), value)
        override fun isCurrent(revision: String) = this.revision.toString() == revision
        override fun replaceIfCurrent(revision: String, cookies: String): Boolean {
            if (!isCurrent(revision)) return false
            value = cookies; this.revision++; return true
        }
        fun change(cookies: String?) { value = cookies; revision++ }
    }
    private class Client(var output: String, val during: () -> Unit = {}) : InstaDmCoreClient {
        var requests = 0
        var closes = 0
        override fun request(method: String, vararg args: Any): String { requests++; during(); return "{\"threads\":[]}" }
        override fun exportCookies() = output
        override fun close() { closes++ }
    }

    @Test fun sameAccountRotationPersistsAndCloses() {
        val store = Store(cookies("1", "old"))
        val fake = Client(cookies("1", "rotated"))
        val reader = InstaDmCoreReader(store) { fake }
        assertEquals("{\"threads\":[]}", reader.mailbox(1))
        assertEquals(cookies("1", "rotated"), store.value)
        assertEquals(1, fake.requests); assertEquals(1, fake.closes)
    }
    @Test fun rotatedWrongAccountOrIncompleteCookiesAreNeverSaved() {
        for (rotated in listOf(cookies("2", "other"), "{\"sessionid\":\"broken\"}")) {
            val original = cookies("1", "old")
            val store = Store(original)
            val fake = Client(rotated)
            assertEquals("{\"threads\":[]}", InstaDmCoreReader(store) { fake }.mailbox(1))
            assertEquals(original, store.value)
        }
    }
    @Test fun lateReadCannotUndoLogoutOrAccountChangeOrReturnOldData() {
        for (replacement in listOf(null, cookies("2", "new-account"))) {
            val store = Store(cookies("1", "old"))
            val fake = Client(cookies("1", "rotated")) { store.change(replacement) }
            val result = InstaDmServer { InstaDmCoreReader(store) { fake } }.call("list_threads", emptyMap())
            assertTrue(result.isError)
            assertEquals(replacement, store.value)
            assertEquals(1, fake.requests); assertEquals(1, fake.closes)
        }
    }
    @Test fun expiredOrChallengeFailureIsRedactedAndNeverRetried() {
        val store = Store(cookies("1", "old"))
        var attempts = 0
        var closed = 0
        val reader = InstaDmCoreReader(store) { object : InstaDmCoreClient {
            override fun request(method: String, vararg args: Any): String { attempts++; throw IllegalStateException("secret-cookie challenge") }
            override fun exportCookies(): String = error("must not export on failure")
            override fun close() { closed++ }
        } }
        val result = InstaDmServer { reader }.call("list_threads", emptyMap())
        assertTrue(result.isError); assertFalse(result.text.contains("secret-cookie"))
        assertTrue(result.text.contains("may have expired"))
        assertEquals(1, attempts); assertEquals(1, closed)
        assertEquals(cookies("1", "old"), store.value)
    }
    @Test fun missingSessionNeverOpensClient() {
        var calls = 0
        val reader = InstaDmCoreReader(Store(null)) { calls++; error("not reached") }
        assertTrue(InstaDmServer { reader }.call("list_threads", emptyMap()).isError)
        assertEquals(0, calls)
    }
}
