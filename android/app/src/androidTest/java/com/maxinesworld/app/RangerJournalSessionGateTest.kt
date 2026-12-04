package com.maxinesworld.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.maxinesworld.featurerangerjournal.RangerJournalScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * A child may open journal export, but the share flow waits for the caregiver
 * PIN gate: without a live session the screen asks its caller to unlock, and
 * only the callback that follows a correct PIN enters selection mode.
 */
class RangerJournalSessionGateTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun childExportRequestWaitsForTheCaregiverGate() {
        var gateRequests = 0
        var pendingAuthorization: (() -> Unit)? = null
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RangerJournalScreen(
                    childId = "child_maxine",
                    onBack = {},
                    onTakePhoto = {},
                    isExportAuthorized = { false },
                    onRequestExportAuthorization = { action ->
                        gateRequests++
                        pendingAuthorization = action
                    },
                )
            }
        }

        composeRule.onNodeWithText("Share journal").assertIsDisplayed().performClick()

        assertEquals(1, gateRequests)
        composeRule.onNodeWithText("Select the photos to share").assertDoesNotExist()

        composeRule.runOnUiThread { pendingAuthorization?.invoke() }
        composeRule.onNodeWithText("Select the photos to share").assertIsDisplayed()
    }

    @Test
    fun liveSessionEntersSelectionWithoutAGate() {
        var gateRequests = 0
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RangerJournalScreen(
                    childId = "child_maxine",
                    onBack = {},
                    onTakePhoto = {},
                    isExportAuthorized = { true },
                    onRequestExportAuthorization = { gateRequests++ },
                )
            }
        }

        composeRule.onNodeWithText("Share journal").performClick()

        assertEquals(0, gateRequests)
        composeRule.onNodeWithText("Select the photos to share").assertIsDisplayed()
    }
}
