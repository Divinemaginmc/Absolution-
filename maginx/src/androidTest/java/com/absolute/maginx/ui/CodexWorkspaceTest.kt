package com.absolute.maginx.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CodexHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actionsAreRealCallbacksAndPanelCanCollapse() {
        var agent = 0; var projects = 0; var attach = 0; var help = 0
        val expanded = mutableStateOf(true)
        compose.setContent {
            MxTheme {
                Box(Modifier.width(320.dp)) {
                    CodexHeader(null, false, expanded.value, {}, {}, {}, {}, { expanded.value = !expanded.value },
                        { agent++ }, { projects++ }, { attach++ }, { help++ })
                }
            }
        }
        compose.onNodeWithText("AGENT").performClick()
        compose.onNodeWithText("PROJECTS").performClick()
        compose.onNodeWithText("ATTACH").performClick()
        compose.onNodeWithText("/help").performClick()
        compose.runOnIdle { assertEquals(1, agent); assertEquals(1, projects); assertEquals(1, attach); assertEquals(1, help) }
        compose.onNodeWithText("AI CODING WORKSPACE").performClick()
        compose.onNodeWithText("AGENT").assertDoesNotExist()
        compose.onNodeWithText("AI CODING WORKSPACE").performClick()
        compose.onNodeWithText("AGENT").assertIsDisplayed()
    }

    @Test fun messagesUseTheRequestedOppositeSides() {
        compose.setContent {
            MxTheme {
                Column(Modifier.width(320.dp)) {
                    CodexMessageLane(true) { Text("user text") }
                    CodexMessageLane(false) { Text("assistant text") }
                }
            }
        }
        val user = compose.onNodeWithTag("user-message-lane").getUnclippedBoundsInRoot()
        val assistant = compose.onNodeWithTag("assistant-message-lane").getUnclippedBoundsInRoot()
        assertTrue("User should be to the left of the assistant", user.left < assistant.left)
        assertTrue("Assistant should be farther right", assistant.right > user.right)
    }
}

@RunWith(AndroidJUnit4::class)
class CodexAppNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun saveScreenshot(name: String) {
        val bitmap = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        val dir = compose.activity.getExternalFilesDir(null) ?: error("No external files directory")
        File(dir, name).outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun homeHelpSettingsReferencesAndPreservedTerminal() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("AI CODING WORKSPACE").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithText("Skip").performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("AI CODING WORKSPACE").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("New chat").performClick()
        compose.onNodeWithText("What are we building?").assertIsDisplayed()
        saveScreenshot("maginx-codex-home.png")
        compose.onNodeWithText("/help").performClick()
        compose.onNodeWithContentDescription("Send").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("/help").fetchSemanticsNodes().isNotEmpty() &&
            runCatching { compose.onNodeWithTag("assistant-message-lane").fetchSemanticsNode() }.isSuccess }
        compose.onNodeWithTag("assistant-message-lane").assertIsDisplayed()
        saveScreenshot("maginx-codex-chat.png")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("UI references").performScrollTo().performClick()
        compose.onNodeWithText("Chosen Codex chat").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Termux workspace").performScrollTo().performClick()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription("Plugins & AI CLIs").fetchSemanticsNode() }.isSuccess }
        compose.onNodeWithContentDescription("Terminal").assertIsDisplayed()
        compose.onNodeWithContentDescription("Plugins & AI CLIs").assertIsDisplayed()
        compose.onNodeWithContentDescription("Themes, font & cursor").assertIsDisplayed()
    }
}
