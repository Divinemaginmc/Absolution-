package com.absolute.maginx

import com.absolute.maginx.data.RemoteConfig
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CodexV2Test {
    private fun parsed(scope: String, always: Boolean = false) = RemoteConfig.parse(JSONObject("""
      {"skills":[{"id":"cars","name":"Cars","instruction":"Show the appropriate image beneath each car heading.",
        "triggers":["cars"],"codex_version":2,"codex_scope":"$scope","codex_website_always":$always}]}
    """)).skills.single()

    @Test fun codexScopeRespectsChatWebsiteAndFollowUps() {
        val website = parsed("website", true)
        assertFalse(website.defaultOn)
        assertFalse(website.applies("default", "cars"))
        assertTrue(website.applies("coder", "change the heading", websiteBuild = true))
        assertFalse(website.allowedIn(false))
        val chat = parsed("chat", true)
        assertTrue(chat.applies("default", "cars"))
        assertFalse(chat.applies("default", "cars", websiteBuild = true))
        val both = parsed("both")
        assertTrue(both.applies("default", "cars"))
        assertTrue(both.applies("coder", "cars", websiteBuild = true))
        assertFalse(both.applies("coder", "change the heading", websiteBuild = true))
        assertFalse(parsed("unknown", true).applies("default", "cars", websiteBuild = true))
    }

    @Test fun codexAllowsLongerInstructionsWithoutChangingLegacyLimits() {
        val text = "x".repeat(3000)
        val v2 = JSONObject().put("id", "long_v2").put("name", "Long").put("instruction", text).put("codex_version", 2).put("codex_scope", "both")
        val legacy = JSONObject().put("id", "long_legacy").put("name", "Legacy").put("instruction", text)
        val o = JSONObject().put("skills", org.json.JSONArray().put(v2).put(legacy))
        val skills = RemoteConfig.parse(o).skills
        assertEquals(3000, skills[0].instruction.length)
        assertEquals(2000, skills[1].instruction.length)
    }

    @Test fun ordinarySkillRemainsBackwardCompatible() {
        val skill = RemoteConfig.parse(JSONObject("""{"skills":[{"id":"legacy","name":"Legacy","instruction":"Use these instructions for matching requests.","triggers":["cars"]}]}""")).skills.single()
        assertTrue(skill.defaultOn)
        assertTrue(skill.applies("default", "cars"))
        assertTrue(skill.applies("coder", "cars", websiteBuild = true))
    }
}
