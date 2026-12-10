package com.absolute.maginx.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.MainActivity
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.plugins.Catalog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PluginUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun signInFeedbackStaysInsideThePanelAndLinkCanBeCopied() {
        var busy by mutableStateOf(false)
        var message by mutableStateOf<String?>(null)
        var hasLink by mutableStateOf(false)
        var copies = 0
        compose.setContent {
            MxTheme {
                PluginSignInPanel("InstantReply", busy, message, hasLink,
                    onSignIn = { busy = true }, onCopy = { copies++ })
            }
        }
        compose.onNodeWithText("Sign in").performClick()
        compose.onNodeWithText("Preparing sign-in", substring = true).assertIsDisplayed()
        compose.runOnIdle { busy = false; message = "Couldn't start sign-in: registration refused" }
        compose.onNodeWithText("registration refused", substring = true).assertIsDisplayed()
        compose.runOnIdle { hasLink = true }
        compose.onNodeWithText("Copy sign-in link").performClick()
        compose.runOnIdle { assertEquals(1, copies) }
    }

    @Test fun mobileTabsSearchAndPluginActionsRemainIndependent() {
        var tab by mutableIntStateOf(0)
        var text by mutableStateOf("")
        var back = 0; var opened = 0; var toggled = 0; var tried = 0
        compose.setContent {
            MxTheme {
                Column(Modifier.width(320.dp)) {
                    PluginHeader { back++ }
                    PluginTabs(tab) { tab = it }
                    PluginSearch(text, { text = it }, "Search installed plugins")
                    PluginListCard(Catalog.github, "Needs sign-in", onClick = { opened++ }, onTry = { tried++ }) {
                        Text("Example switch", Modifier.clickable { toggled++ })
                    }
                }
            }
        }
        compose.onNodeWithText("Installed").assertIsSelected()
        compose.onNodeWithText("Skills").performScrollTo().performClick()
        compose.onNodeWithText("Skills").assertIsSelected()
        compose.onNodeWithText("Codex").performScrollTo().performClick()
        compose.onNodeWithText("Codex").assertIsSelected()
        compose.onNodeWithContentDescription("Search installed plugins").performTextInput("find a plugin")
        compose.onNodeWithText("GitHub").assertIsDisplayed()
        compose.onNodeWithText("Example switch").performClick()
        compose.onNodeWithText("GitHub").performClick()
        compose.onNodeWithText("Try:", substring = true).performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle {
            assertEquals("find a plugin", text)
            assertEquals(4, tab)
            assertEquals(1, opened); assertEquals(1, toggled); assertEquals(1, tried); assertEquals(1, back)
        }
    }
}

@RunWith(AndroidJUnit4::class)
class PluginScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun actualPluginScreenKeepsAllSectionsReachable() {
        val vm = ViewModelProvider(compose.activity)[MxViewModel::class.java]
        compose.runOnUiThread {
            compose.activity.setContent { MxTheme { Box(Modifier.width(360.dp)) { PluginsScreen(vm, onBack = {}) } } }
        }
        compose.onNodeWithText("Make more possible.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Search installed plugins").assertIsDisplayed()
        compose.onNodeWithText("Skills").performScrollTo().performClick()
        compose.onNodeWithText("Make every answer yours.").assertIsDisplayed()
        compose.onNodeWithText("Add").performScrollTo().performClick()
        compose.onNodeWithText("Bring your own tools.").assertIsDisplayed()
        compose.onNodeWithText("Codex").performScrollTo().performClick()
        compose.onNodeWithText("Quick answers, ready to go.").assertIsDisplayed()
        compose.onNodeWithText("Discover").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Search plugins and the MCP Registry").assertIsDisplayed()
    }
}
