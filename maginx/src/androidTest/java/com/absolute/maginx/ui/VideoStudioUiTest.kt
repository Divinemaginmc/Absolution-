package com.absolute.maginx.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoStudioUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun previewControlRespondsToTap() {
        var clicked = false
        compose.setContent { MxTheme { StudioButton("Preview selection", Icons.Outlined.PlayArrow) { clicked = true } } }
        compose.onNodeWithText("Preview selection").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(clicked) }
    }
    @Test fun disabledPreviewCannotBeStarted() {
        compose.setContent { MxTheme { StudioButton("Preview selection", Icons.Outlined.PlayArrow, enabled = false) {} } }
        compose.onNodeWithText("Preview selection").assertIsNotEnabled()
    }
}
