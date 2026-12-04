package com.maxinesworld.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.maxinesworld.featurelessonplayer.QuickBitsScreen
import com.maxinesworld.featurelessonplayer.QuickBitsUiState
import org.junit.Rule
import org.junit.Test

/** T4.6: the child-facing Quick Bits screen exposes no bulk download/clear actions. */
class QuickBitsBulkActionsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bulkDownloadAndClearAreAbsent() {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                QuickBitsScreen(
                    state = QuickBitsUiState(isLoading = false),
                    onBack = {},
                    onRefresh = {},
                    onSelectCategory = {},
                    onPlayVideo = {},
                    onStopPlaying = {},
                    onDownloadSingle = {},
                )
            }
        }

        composeRule.onNodeWithText("Download All").assertDoesNotExist()
        composeRule.onNodeWithText("Offline Videos Manager").assertDoesNotExist()
    }
}
