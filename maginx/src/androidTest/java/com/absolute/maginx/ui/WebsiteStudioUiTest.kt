package com.absolute.maginx.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.data.ChatMsg
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WebsiteStudioUiTest {
    @get:Rule val compose = createComposeRule()
    private fun msg(id: String, role: String, text: String, pending: Boolean = false, error: Boolean = false) =
        ChatMsg(id = id, role = role, text = text, time = 1L, pending = pending, error = error)

    @Test fun pendingCompletionAndSameSizeEditsRefreshProject() {
        val page = "```html\n<!-- index.html -->\n<html><body>Page</body></html>\n```"
        val user = msg("u", "user", "Build a portfolio website for minecraft")
        var messages by mutableStateOf(listOf(user, msg("a", "assistant", page, pending = true)))
        compose.setContent {
            val project = rememberStudioProject(messages, "default")
            Text("Versions: ${project?.versions?.size ?: -1}")
        }
        compose.onNodeWithText("Versions: 0").assertIsDisplayed()
        // Reproduce completion AFTER streaming stopped: list size stays the same.
        compose.runOnIdle { messages = listOf(user, msg("a", "assistant", page)) }
        compose.onNodeWithText("Versions: 1").assertIsDisplayed()
        compose.runOnIdle { messages = listOf(user, msg("a", "assistant", page, error = true)) }
        compose.onNodeWithText("Versions: 0").assertIsDisplayed()
        compose.runOnIdle { messages = listOf(user, msg("a", "assistant", page)) }
        compose.onNodeWithText("Versions: 1").assertIsDisplayed()
    }

    @Test fun interruptedResponseIsVisibleOnRequestWithoutClaimingSaved() {
        val partial = "Here is your site:\n```html\n<!-- index.html -->\n<html><body>INCOMPLETE"
        compose.setContent { MxTheme { StudioMissingFile(partial) } }
        compose.onNodeWithText("No project file is available from this reply. If you expected a website, tap Retry or ask for a complete index.html.").assertIsDisplayed()
        compose.onNodeWithText("Show original response").performClick()
        compose.onNodeWithText("This is the original response, not a verified or saved website.").assertIsDisplayed()
        compose.onNodeWithText(partial).assertIsDisplayed()
        compose.onNodeWithText("Hide original response").performClick()
        compose.onNodeWithText(partial).assertDoesNotExist()
    }
}
