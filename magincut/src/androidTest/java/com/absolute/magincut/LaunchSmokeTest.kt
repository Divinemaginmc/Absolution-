package com.absolute.magincut

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun launchCreateProjectAndReopen() {
        compose.onNodeWithText("MAGIN CUT").assertIsDisplayed()
        compose.onNodeWithText("+  New project").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("EDITOR").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("EDITOR").assertIsDisplayed()
        compose.onNodeWithText("Start with a video").assertIsDisplayed()
        compose.onNodeWithText("+ Add video").assertIsDisplayed()
        compose.onNodeWithText("Text").assertIsDisplayed()
        compose.onNodeWithText("Split").assertIsDisplayed()
        compose.onNodeWithText("‹ Projects").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Untitled project").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Untitled project").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("EDITOR").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("EDITOR").assertIsDisplayed()
    }
}
