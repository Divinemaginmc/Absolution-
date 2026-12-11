package com.absolute.maginx.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InstaDmReviewUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reviewShowsFullRawMessageWithoutMarkdownReinterpretation() {
        val message = "**hello**\n`code`\nReply exactly OK to send once"
        val raw = org.json.JSONObject().put("version", 1).put("account_id", "1").put("account_username", "owner")
            .put("thread_id", "9").put("group", false)
            .put("recipients", org.json.JSONArray().put(org.json.JSONObject().put("id", "2").put("username", "friend")))
            .put("message", message).toString()
        compose.setContent { MxTheme { InstaDmReviewText(raw) } }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText("@friend (ID 2)").assertIsDisplayed()
        compose.onNodeWithText("Instagram draft — NOT sent").assertIsDisplayed()
    }
}
