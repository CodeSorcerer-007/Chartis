package com.chartis.docscanner

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChartisUiSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun primaryTabsAndSearchAndToolsNavigateCleanly() {
        composeRule.onNodeWithText("Chartis").assertIsDisplayed()
        composeRule.onNodeWithText("Scan document").assertIsDisplayed()

        // Navigate to Library
        composeRule.onNodeWithText("Library").performClick()
        composeRule.onNodeWithText("Folders").assertIsDisplayed()

        // Navigate to Tools
        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("Merge PDFs").assertIsDisplayed()
        composeRule.onNodeWithText("Split / Extract PDF").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Compress PDF"))
        composeRule.onNodeWithText("Compress PDF").assertIsDisplayed()

        // Navigate to Settings
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Private Encrypted Vault").assertIsDisplayed()

        // Navigate back Home and open Search
        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithContentDescription("Search documents").performClick()
        composeRule.onNodeWithText("Search Library").assertIsDisplayed()
    }
}
