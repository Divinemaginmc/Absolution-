package com.absolute.maginx.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.ai.Personas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkspaceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun suggestionPrefillsPromptWithoutSending() {
        var prompt = ""
        compose.setContent { MxTheme { WorkspaceWelcome(Personas.byId("default"), "", { prompt = it }) } }
        compose.onNodeWithText("Let's build").assertIsDisplayed()
        compose.onNodeWithText("Plan a feature").performClick()
        compose.runOnIdle { assertEquals("Help me plan a feature before making changes.", prompt) }
    }

    @Test fun websiteTemplatePrefillsWithoutSending() {
        var prompt = ""
        compose.setContent { MxTheme { WebsiteTemplates(onPick = { prompt = it }) } }
        compose.onNodeWithText("Portfolio website").performClick()
        compose.runOnIdle { assertEquals("Build a portfolio website for ", prompt) }
    }

    @Test fun settingsEntryInvokesTerminalNavigation() {
        var opened = false
        compose.setContent { MxTheme { TermuxSettingsEntry { opened = true } } }
        compose.onNodeWithText("MAGIN X Terminal").performClick()
        compose.runOnIdle { assertTrue(opened) }
    }
}
