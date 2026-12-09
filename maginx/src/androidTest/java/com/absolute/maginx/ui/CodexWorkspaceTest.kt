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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.MainActivity
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.data.MxAccount
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CodexHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactHeaderCallsRealActionsAndShowsLiveStatus() {
        var agent = 0; var termux = 0; var status = 0
        compose.setContent {
            MxTheme {
                Box(Modifier.width(320.dp)) {
                    CodexHeader(false, true, "Reading files…", "MCP 2 enabled", {}, { status++ }, {},
                        { termux++ }, { agent++ })
                }
            }
        }
        compose.onNodeWithText("Reading files…").assertIsDisplayed()
        compose.onNodeWithContentDescription("Toggle agent mode").performClick()
        compose.onNodeWithContentDescription("Open full Termux").performClick()
        compose.onNodeWithContentDescription("Open connection status").performClick()
        compose.runOnIdle { assertEquals(1, agent); assertEquals(1, termux); assertEquals(1, status) }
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
        assertTrue("User should be inset on the right", user.left > assistant.left)
        assertTrue("Assistant should occupy the full conversation width", (assistant.right - assistant.left) > (user.right - user.left))
        assertTrue("User content stays near the right edge", assistant.right - user.right <= 16.dp)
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

    @Test fun compactHomePlusSettingsAndPreservedTerminal() {
        // UI navigation is exercised with an in-memory account fixture, never a real session or backend.
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[MxViewModel::class.java].account = MxAccount("test@example.invalid", "Test", "")
        }
        compose.waitUntil(20_000) { runCatching { compose.onNodeWithContentDescription("Open full Termux").fetchSemanticsNode() }.isSuccess }
        compose.onNodeWithContentDescription("New chat").performClick()
        compose.onNodeWithText("What are we building?").assertIsDisplayed()
        saveScreenshot("maginx-codex-home.png")
        compose.onNodeWithContentDescription("Add").performClick()
        compose.onNodeWithText("Photos").assertIsDisplayed()
        compose.onNodeWithText("Create image").performScrollTo().assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("Open full Termux").performClick()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription("Plugins & AI CLIs").fetchSemanticsNode() }.isSuccess }
        compose.onNodeWithContentDescription("Terminal").assertIsDisplayed()
        compose.onNodeWithContentDescription("Themes, font & cursor").assertIsDisplayed()
        compose.onNodeWithContentDescription("Return to chat").performClick()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription("Open menu").fetchSemanticsNode() }.isSuccess }
        compose.onNodeWithContentDescription("Open menu").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Appearance").performScrollTo().performClick()
        compose.onNodeWithText("Light").performClick()
        compose.waitUntil(5_000) { !Mx.isDark }
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithText("Dark").performClick()
        compose.waitUntil(5_000) { Mx.isDark }
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithText("System").performClick()
        compose.onNodeWithText("UI references").performScrollTo().performClick()
        compose.onNodeWithText("Chosen Codex chat").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
class SignInGateTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun gateAppliesToExistingGuestsAndReturnsAfterSessionEnds() {
        val vm = ViewModelProvider(compose.activity)[MxViewModel::class.java]
        compose.runOnUiThread { vm.welcomeDone = true; vm.account = null }
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Sign in to continue").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Continue with Google").assertIsDisplayed()
        compose.onNodeWithText("Use a MAGIN X account").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Skip").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithContentDescription("Open full Termux").fetchSemanticsNodes().isEmpty())
        if (vm.cloudReady) {
            compose.onNodeWithText("Use a MAGIN X account").performClick()
            compose.onNodeWithText("Sign in to MAGIN X").assertIsDisplayed()
            compose.onNodeWithText("Sign in").performClick()
            compose.onNodeWithText("Enter a valid email.").assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("Sign in to continue").assertIsDisplayed()
        }
        // Simulate the verified auth callback without any network credentials.
        compose.runOnUiThread { vm.account = MxAccount("test@example.invalid", "Test", "") }
        compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("Open full Termux").fetchSemanticsNodes().isNotEmpty() }
        // Signing out or a server-confirmed expiry returns the user to the gate, even if welcome is complete.
        compose.runOnUiThread { vm.account = null }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Sign in to continue").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodesWithContentDescription("Open full Termux").fetchSemanticsNodes().isEmpty())
    }
}

@RunWith(AndroidJUnit4::class)
class SignInGateContentTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bothMethodsAreOfferedAndErrorsDoNotUnlock() {
        var google = 0; var email = 0
        val busy = mutableStateOf(false)
        val configured = mutableStateOf(true)
        val error = mutableStateOf<String?>(null)
        compose.setContent { MxTheme { SignInGateContent(configured.value, busy.value, error.value, { google++ }, { email++ }) } }
        compose.onNodeWithText("Continue with Google").performClick()
        compose.onNodeWithText("Use a MAGIN X account").performClick()
        compose.runOnIdle { assertEquals(1, google); assertEquals(1, email); error.value = "Sign-in cancelled. Try again." }
        compose.onNodeWithText("Sign-in cancelled. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Sign in to continue").assertIsDisplayed()
        compose.runOnIdle { configured.value = false }
        compose.onNodeWithText("Account sign-in isn't configured in this build. Your local chats have not been deleted.").assertIsDisplayed()
    }
}
