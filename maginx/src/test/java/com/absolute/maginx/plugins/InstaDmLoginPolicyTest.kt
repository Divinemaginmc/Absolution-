package com.absolute.maginx.plugins

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class InstaDmLoginPolicyTest {
    @Test fun rejectsUntrustedNavigationAndIncompleteLogin() {
        assertTrue(InstaDmLoginPolicy.allowed("https://www.instagram.com/accounts/login/"))
        listOf("http://instagram.com/", "https://instagram.com.evil.test/", "https://instagram.com@evil.test/", "file:///instagram.com", "https://instagram.com:444/").forEach { assertFalse(it, InstaDmLoginPolicy.allowed(it)) }
        listOf("https://instagram.com/accounts/login/", "https://instagram.com/challenge/abc", "https://instagram.com/checkpoint/", "https://instagram.com/consent/").forEach { assertFalse(it, InstaDmLoginPolicy.ready(it)) }
        assertTrue(InstaDmLoginPolicy.ready("https://www.instagram.com/direct/inbox/"))
    }
    @Test fun requiresAllFakeCookiesAndPreservesEquals() {
        assertNull(InstaDmLoginPolicy.cookiesJson("sessionid=fake; csrftoken=fake"))
        val json = JSONObject(InstaDmLoginPolicy.cookiesJson("sessionid=fake=one; csrftoken=fake; ds_user_id=1" )!!)
        assertEquals("fake=one", json.getString("sessionid"))
        assertEquals("1", json.getString("ds_user_id"))
    }
}
