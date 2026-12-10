package com.absolute.maginx.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.termux.TermuxConsole
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TerminalControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowToolbarKeepsActionsReachableAndLarge() {
        val calls = mutableListOf<String>()
        compose.setContent {
            MxTheme {
                Column(Modifier.width(320.dp)) {
                    TerminalTitleBar(false, { calls.add("bridge") }, { calls.add("chat") })
                    TerminalToolbar(TermuxConsole.TAB_CONSOLE, false, true,
                        { calls.add("terminal") }, { calls.add("search") }, { calls.add("plugins") },
                        { calls.add("themes") }, { calls.add("phone") }, { calls.add("graphs") }, { calls.add("new") })
                }
            }
        }
        compose.onNodeWithText("MAGIN X Terminal").assertIsDisplayed()
        compose.onNodeWithContentDescription("Termux bridge offline; open bridge settings").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Return to chat").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        listOf("Terminal", "Search tools & guides", "Plugins & AI CLIs", "Themes, font & cursor", "Phone link", "CPU & RAM HUD", "New shell session").forEach {
            compose.onNodeWithContentDescription(it).performScrollTo().assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        }
        compose.runOnIdle { assertEquals(listOf("bridge", "chat", "terminal", "search", "plugins", "themes", "phone", "graphs", "new"), calls) }
    }

    @Test fun selectingAndClosingSessionsAreSeparateActions() {
        val calls = mutableListOf<String>()
        compose.setContent {
            MxTheme { Column(Modifier.width(320.dp)) {
                TerminalSessionBar(listOf(1, 2, 3, 4), 2, { calls.add("select:$it") }, { calls.add("close:$it") })
            } }
        }
        compose.onNodeWithContentDescription("Select session 1").assertWidthIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Close session 3").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Select session 4").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("select:0", "close:2", "select:3"), calls) }
    }

    @Test fun extraKeysAndPasteRemainReachable() {
        val calls = mutableListOf<String>()
        compose.setContent {
            MxTheme { Column(Modifier.width(320.dp)) {
                TermuxExtraKeysBar(false, false, false, { calls.add("ctrl") }, { calls.add("alt") },
                    { calls.add("fn") }, { calls.add("paste") }, { calls.add(it) })
            } }
        }
        compose.onNodeWithText("CTRL").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Paste").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("⌫").performScrollTo().assertWidthIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(listOf("ctrl", "paste", "BKSP"), calls) }
    }
}
