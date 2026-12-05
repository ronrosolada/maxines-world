package com.maxinesworld.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.maxinesworld.coremodel.QuickBitItem
import com.maxinesworld.featurelessonplayer.QuickBitItemUi
import com.maxinesworld.featurelessonplayer.QuickBitsScreen
import com.maxinesworld.featurelessonplayer.QuickBitsUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * T4.6 + DESIGN.md §6.1 exception: the child-facing Quick Bits screen exposes no bulk
 * download/clear actions, and its top-bar offline pill is informational only — derived from real
 * item counts and `isDownloaded`, never byte counts, and never clickable.
 */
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

        assertNoBulkAffordances()
        assertInformationalOfflinePill("0 of 0 saved offline")
    }

    @Test
    fun offlinePillReflectsZeroSomeAndAllSavedCountsAndIsNotClickable() {
        val zeroSavedItems = listOf(
            sampleQuickBit("qb-1", "Animal Senses", "animals", isDownloaded = false),
            sampleQuickBit("qb-2", "Ocean Giants", "animals", isDownloaded = false),
            sampleQuickBit("qb-3", "Deep Space Nebula", "space", isDownloaded = false),
        )
        val someSavedItems = listOf(
            sampleQuickBit("qb-1", "Animal Senses", "animals", isDownloaded = true),
            sampleQuickBit("qb-2", "Ocean Giants", "animals", isDownloaded = true),
            sampleQuickBit(
                id = "qb-3",
                title = "Deep Space Nebula",
                category = "space",
                isDownloaded = false,
                isDownloading = true,
            ),
            sampleQuickBit("qb-4", "Fun Fractions", "math", isDownloaded = false),
        )
        val allSavedItems = listOf(
            sampleQuickBit("qb-1", "Animal Senses", "animals", isDownloaded = true),
            sampleQuickBit("qb-2", "Ocean Giants", "animals", isDownloaded = true),
            sampleQuickBit("qb-3", "Deep Space Nebula", "space", isDownloaded = true),
        )

        var uiState by mutableStateOf(
            QuickBitsUiState(
                isLoading = false,
                items = zeroSavedItems,
                downloadedStorageBytes = 5_242_880L,
                totalStorageBytes = 15_728_640L,
            ),
        )

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                QuickBitsScreen(
                    state = uiState,
                    onBack = {},
                    onRefresh = {},
                    onSelectCategory = {},
                    onPlayVideo = {},
                    onStopPlaying = {},
                    onDownloadSingle = {},
                )
            }
        }

        // 0 saved (never displays byte counts or fabricated totals)
        assertInformationalOfflinePill("0 of 3 saved offline")
        composeRule.onNodeWithText("3 of 3 saved offline").assertDoesNotExist()
        assertNoBulkAffordances()

        // Some saved (in-progress downloads are not counted as saved)
        composeRule.runOnIdle {
            uiState = uiState.copy(
                items = someSavedItems,
                downloadedStorageBytes = 10_485_760L,
                totalStorageBytes = 20_971_520L,
            )
        }
        assertInformationalOfflinePill("2 of 4 saved offline")
        composeRule.onNodeWithText("3 of 4 saved offline").assertDoesNotExist()
        composeRule.onNodeWithText("4 of 4 saved offline").assertDoesNotExist()
        assertNoBulkAffordances()

        // All saved
        composeRule.runOnIdle {
            uiState = uiState.copy(
                items = allSavedItems,
                downloadedStorageBytes = 15_728_640L,
                totalStorageBytes = 15_728_640L,
            )
        }
        assertInformationalOfflinePill("3 of 3 saved offline")
        assertNoBulkAffordances()
    }

    @Test
    fun singleItemDownloadUpdatesInformationalOfflinePillCount() {
        var downloadedId: String? = null
        var uiState by mutableStateOf(
            QuickBitsUiState(
                isLoading = false,
                items = listOf(
                    sampleQuickBit("qb-1", "Animal Senses", "animals", isDownloaded = false),
                    sampleQuickBit("qb-2", "Ocean Giants", "animals", isDownloaded = true),
                    sampleQuickBit("qb-3", "Deep Space Nebula", "space", isDownloaded = false),
                ),
            ),
        )

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                QuickBitsScreen(
                    state = uiState,
                    onBack = {},
                    onRefresh = {},
                    onSelectCategory = {},
                    onPlayVideo = {},
                    onStopPlaying = {},
                    onDownloadSingle = { target ->
                        downloadedId = target.item.id
                        uiState = uiState.copy(
                            items = uiState.items.map { itemUi ->
                                if (itemUi.item.id == target.item.id) {
                                    itemUi.copy(isDownloaded = true, isDownloading = false)
                                } else {
                                    itemUi
                                }
                            },
                        )
                    },
                )
            }
        }

        assertInformationalOfflinePill("1 of 3 saved offline")

        composeRule.onNodeWithContentDescription("Download this video").performClick()

        composeRule.waitForIdle()
        assertEquals("qb-1", downloadedId)
        assertInformationalOfflinePill("2 of 3 saved offline")
        assertNoBulkAffordances()
    }

    private fun assertInformationalOfflinePill(expectedText: String) {
        composeRule.onNodeWithText(expectedText)
            .assertIsDisplayed()
            .assert(hasNoClickAction())
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
    }

    private fun assertNoBulkAffordances() {
        composeRule.onNodeWithText("Download All").assertDoesNotExist()
        composeRule.onNodeWithText("Offline Videos Manager").assertDoesNotExist()
        composeRule.onNodeWithText("Save all for offline", substring = true, ignoreCase = true)
            .assertDoesNotExist()
        composeRule.onNodeWithText("Clear all", substring = true, ignoreCase = true)
            .assertDoesNotExist()
        composeRule.onNodeWithText("Delete all", substring = true, ignoreCase = true)
            .assertDoesNotExist()
    }

    private fun sampleQuickBit(
        id: String,
        title: String,
        category: String,
        isDownloaded: Boolean,
        isDownloading: Boolean = false,
    ): QuickBitItemUi = QuickBitItemUi(
        item = QuickBitItem(
            id = id,
            title = title,
            channel = "SciShow Kids",
            category = category,
            durationSeconds = 180,
            sizeBytes = 5_242_880L,
            videoUrl = "",
        ),
        isDownloaded = isDownloaded,
        isDownloading = isDownloading,
    )
}
