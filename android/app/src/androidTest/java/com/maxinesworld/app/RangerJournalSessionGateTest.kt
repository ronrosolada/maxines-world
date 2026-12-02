package com.maxinesworld.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import com.maxinesworld.featurerangerjournal.RangerJournalScreen
import org.junit.Rule
import org.junit.Test

/**
 * The journal's share affordance must not exist for a child: it is rendered only
 * when the caller passes a live caregiver session, and the nav graph passes one
 * only while [com.maxinesworld.featureauth.ParentSession] is authorized.
 */
class RangerJournalSessionGateTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun childWithoutSessionSeesNoShareAffordance() {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RangerJournalScreen(
                    childId = "child_maxine",
                    onBack = {},
                    onTakePhoto = {},
                    exportAvailable = false,
                )
            }
        }

        composeRule.onNodeWithText("Ranger Journal").assertIsDisplayed()
        composeRule.onAllNodesWithText("Share journal").assertCountEquals(0)
    }

    @Test
    fun liveSessionRestoresTheShareAffordance() {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RangerJournalScreen(
                    childId = "child_maxine",
                    onBack = {},
                    onTakePhoto = {},
                    exportAvailable = true,
                    isExportAuthorized = { true },
                )
            }
        }

        composeRule.onNodeWithText("Share journal").assertIsDisplayed()
    }
}
