package com.maxinesworld.app

import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredatabase.GodModeManager
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.RewardBreakEntitlementEntity
import com.maxinesworld.coredatabase.RewardBreakPolicy
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.coredatabase.WallClockGuard
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * H1 at the composition boundary: once a game has started, the break expiring under it must
 * not remove the game's content — the round has to finish so its collectible can be reported.
 */
@RunWith(AndroidJUnit4::class)
class RewardBreakGuardExpiryTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var database: MaxinesDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent { MaxinesWorldTheme {} }
        }
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun anExpiredBreakKeepsTheStartedGameComposed() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val childId = "guard-child"
        val rewardBreakId = "guard-break-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()

        runBlockingInsert(
            RewardBreakEntitlementEntity(
                id = rewardBreakId,
                childId = childId,
                dailyQuestCompletionId = RewardBreakPolicy.dailyQuestCompletionId(childId, "2026-12-03"),
                durationMillis = 3_000L,
                remainingMillis = 2_000L,
                createdAtEpochMillis = now,
                startedAtEpochMillis = now,
                state = RewardBreakPolicy.ACTIVE,
            )
        )

        val viewModel = RewardBreakViewModel(
            rewardBreakDao = database.rewardBreakDao(),
            playgroundUnlockReceiptDao = database.playgroundUnlockReceiptDao(),
            miniGameResultDao = database.miniGameResultDao(),
            rewardDao = database.rewardDao(),
            inventoryDao = database.inventoryDao(),
            transactionRunner = RoomTransactionRunner(database),
            godModeManager = GodModeManager(context),
            wallClockGuard = WallClockGuard(context),
            savedStateHandle = SavedStateHandle(),
        )
        var returnsRequested = 0

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                MaxinesWorldTheme {
                    RewardBreakRouteGuard(
                        childId = childId,
                        rewardBreakId = rewardBreakId,
                        viewModel = viewModel,
                        onReturnToVillage = { returnsRequested++ },
                    ) { remainingMillis ->
                        Text("GAME $remainingMillis")
                    }
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.state.value is RewardBreakUiState.Ready
        }
        composeRule.onNodeWithText("GAME", substring = true).assertIsDisplayed()

        // Let the ticker consume the final second: the state flips to Unavailable.
        composeRule.waitUntil(timeoutMillis = 15_000) {
            viewModel.state.value is RewardBreakUiState.Unavailable
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("GAME", substring = true).assertIsDisplayed()
        assertEquals("expiry must not bounce the child out of the game", 0, returnsRequested)
        assertTrue(
            "content was re-shown at least once after expiry",
            viewModel.state.value is RewardBreakUiState.Unavailable,
        )
    }

    private fun runBlockingInsert(entitlement: RewardBreakEntitlementEntity) {
        kotlinx.coroutines.runBlocking { database.rewardBreakDao().insertIgnoring(entitlement) }
    }
}
