package com.maxinesworld.app

import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.GodModeManager
import com.maxinesworld.coredatabase.WallClockGuard
import com.maxinesworld.coredatabase.PlaygroundUnlockReceiptEntity
import com.maxinesworld.coredatabase.RewardBreakEntitlementEntity
import com.maxinesworld.coredatabase.RewardBreakPolicy
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.engineminigame.MiniGameResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class RewardBreakViewModelTest {
    private lateinit var database: MaxinesDatabase
    private lateinit var viewModel: RewardBreakViewModel
    private lateinit var godModeManager: GodModeManager
    private lateinit var wallClockGuard: WallClockGuard

    @Before
    fun setUp() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        godModeManager = GodModeManager(context)
        wallClockGuard = WallClockGuard(context)
        godModeManager.setEnabled("child-1", false)
        viewModel = RewardBreakViewModel(
            rewardBreakDao = database.rewardBreakDao(),
            playgroundUnlockReceiptDao = database.playgroundUnlockReceiptDao(),
            miniGameResultDao = database.miniGameResultDao(),
            rewardDao = database.rewardDao(),
            inventoryDao = database.inventoryDao(),
            transactionRunner = RoomTransactionRunner(database),
            godModeManager = godModeManager,
            wallClockGuard = wallClockGuard,
            savedStateHandle = SavedStateHandle(),
        )
        val now = System.currentTimeMillis()
        database.rewardBreakDao().insertIgnoring(
            RewardBreakEntitlementEntity(
                id = "break-1",
                childId = "child-1",
                dailyQuestCompletionId = "child-1:2026-08-09",
                durationMillis = RewardBreakPolicy.DEFAULT_DURATION_MILLIS,
                remainingMillis = RewardBreakPolicy.DEFAULT_DURATION_MILLIS,
                createdAtEpochMillis = now - 100,
                startedAtEpochMillis = now - 50,
                state = RewardBreakPolicy.ACTIVE,
            )
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun miniGameTokensAndCollectibleArePersistedOnce() = runBlocking {
        val now = System.currentTimeMillis()
        val result = MiniGameResult(
            sessionId = "session-1",
            rewardBreakId = "break-1",
            gameId = "kitten-match",
            childId = "child-1",
            startedAtEpochMillis = now - 25,
            endedAtEpochMillis = now,
            roundsCompleted = 3,
            correctOrders = 8,
            pawTokensEarned = 4,
            collectibleId = "milo-blue-paw",
        )

        assertTrue(viewModel.saveResult(result))
        assertTrue(viewModel.saveResult(result))
        // Mini-games are a reward break, not a currency source: no spendable COIN
        // is minted from in-game tokens. The collectible + idempotency still hold.
        assertEquals(0, database.rewardDao().getTotalByType("child-1", "COIN") ?: 0)
        assertTrue(database.inventoryDao().owns("child-1", "milo-blue-paw"))
        assertTrue(database.miniGameResultDao().getByIdempotencyKey(result.idempotencyKey) != null)
    }

    @Test
    fun playgroundDayPassActivatesTheDailyQuestEntitlementWrittenForTheDay() = runBlocking {
        seedPlaygroundDay()

        viewModel.load("child-1", writerBreakId())
        val state = awaitReady()

        assertEquals(writerBreakId(), state.entitlementId)
        assertTrue(state.started)
        assertEquals(RewardBreakPolicy.DEFAULT_DURATION_MILLIS, state.remainingMillis)
    }

    @Test
    fun playgroundDayPassReportsUnavailableWhenTheNavIdDoesNotMatchTheDaysEntitlement() = runBlocking {
        // Regression for C1: the old nav id collided on the UNIQUE
        // dailyQuestCompletionId, so the insert was dropped and getById was null.
        seedPlaygroundDay()

        viewModel.load("child-1", GodModeManager.GOD_MODE_REWARD_BREAK_ID)

        val state = awaitUnavailable()
        assertEquals("This reward break is not available.", state.message)
    }


    @Test
    fun playgroundDayPassCapsAtThreeSessionsPerDay() = runBlocking {
        seedPlaygroundDay()

        repeat(RewardBreakPolicy.MAX_DAY_PASS_SESSIONS) {
            viewModel.load("child-1", writerBreakId())
            awaitReady()
            // Exhaust the 5-minute window the way the timer would; exiting early
            // intentionally keeps the same session alive.
            database.rewardBreakDao().updateRemaining(
                writerBreakId(),
                "child-1",
                0L,
                RewardBreakPolicy.CONSUMED,
            )
        }

        database.rewardBreakDao().getById(writerBreakId())!!.let { entitlement ->
            assertEquals(3, entitlement.dayPassSessions)
        }

        viewModel.load("child-1", writerBreakId())
        val state = awaitUnavailable()
        assertEquals("Tapos na ang laro ngayon — balik bukas!", state.message)
    }

    @Test
    fun aRunningDayPassSessionResumesWithoutSpendingAnotherOne() = runBlocking {
        seedPlaygroundDay()

        viewModel.load("child-1", writerBreakId())
        val first = awaitReady()
        // Re-entering while the same window is still live must not consume a second session.
        viewModel.load("child-1", writerBreakId())
        val second = awaitReady()

        assertTrue(second.remainingMillis <= first.remainingMillis)
        assertEquals(1, database.rewardBreakDao().getById(writerBreakId())!!.dayPassSessions)
    }

    @Test
    fun resultEndingJustAfterTheTimerStillSavesTheCollectible() = runBlocking {
        val start = System.currentTimeMillis() - 400_000
        seedConsumedBreak(start)

        val saved = viewModel.saveResult(
            result(start + 1_000, start + 301_500),
        )

        assertTrue(saved)
        assertEquals(
            "cat-cafe-apron-teal",
            database.inventoryDao().getAllByChild("child-1").single().itemId,
        )
    }

    @Test
    fun resultEndingBeyondTheGraceWindowIsRejected() = runBlocking {
        val start = System.currentTimeMillis() - 1_000_000
        seedConsumedBreak(start)

        val saved = viewModel.saveResult(
            result(start + 1_000, start + 300_000 + 2 * 60 * 1000L + 1),
        )

        assertFalse(saved)
    }

    private suspend fun seedConsumedBreak(startedAt: Long) {
        database.rewardBreakDao().insertIgnoring(
            RewardBreakPolicy.newEntitlement(
                id = "reward-break:child-1:2026-12-03",
                childId = "child-1",
                dailyQuestCompletionId = "child-1:2026-12-03",
                nowEpochMillis = startedAt,
            ).copy(
                state = RewardBreakPolicy.CONSUMED,
                startedAtEpochMillis = startedAt,
                remainingMillis = 0,
            )
        )
    }

    private fun result(startedAt: Long, endedAt: Long) = MiniGameResult(
        rewardBreakId = "reward-break:child-1:2026-12-03",
        gameId = "cat-cafe",
        childId = "child-1",
        startedAtEpochMillis = startedAt,
        endedAtEpochMillis = endedAt,
        roundsCompleted = 1,
        correctOrders = 1,
        pawTokensEarned = 0,
        collectibleId = "cat-cafe-apron-teal",
    )

    private fun writerBreakId(): String =
        "reward-break:child-1:${LocalDate.now(ZoneId.systemDefault())}"

    private suspend fun seedPlaygroundDay() {
        val dayKey = LocalDate.now(ZoneId.systemDefault()).toString()
        database.rewardBreakDao().insertIgnoring(
            RewardBreakPolicy.newEntitlement(
                id = writerBreakId(),
                childId = "child-1",
                dailyQuestCompletionId = RewardBreakPolicy.dailyQuestCompletionId("child-1", dayKey),
                nowEpochMillis = System.currentTimeMillis(),
            )
        )
        database.playgroundUnlockReceiptDao().insertIgnoring(
            PlaygroundUnlockReceiptEntity(
                id = "child-1_$dayKey",
                childId = "child-1",
                dayKey = dayKey,
                sourceQuestSetHash = "test-quest-set",
            )
        )
    }

    private suspend fun awaitReady(): RewardBreakUiState.Ready {
        repeat(100) {
            val state = viewModel.state.value
            if (state is RewardBreakUiState.Ready) return state
            delay(50)
        }
        error("never became Ready: ${'$'}{viewModel.state.value}")
    }

    private suspend fun awaitUnavailable(): RewardBreakUiState.Unavailable {
        repeat(100) {
            val state = viewModel.state.value
            if (state is RewardBreakUiState.Unavailable) return state
            delay(50)
        }
        error("never became Unavailable: ${'$'}{viewModel.state.value}")
    }

    @Test
    fun godModeOpensPlaygroundWithoutCreatingOrConsumingAnEntitlement() = runBlocking {
        godModeManager.setEnabled("child-god", true)

        val remaining = viewModel.begin("child-god", "missing-break")

        assertEquals(RewardBreakPolicy.DEFAULT_DURATION_MILLIS, remaining)
        val state = viewModel.state.value as RewardBreakUiState.Ready
        assertTrue(state.started)
        assertEquals(0, database.rewardBreakDao().getById("missing-break")?.remainingMillis ?: 0)
    }
}
