package com.maxinesworld.app

import com.maxinesworld.coredatabase.GodModeManager
import com.maxinesworld.coredatabase.PlaygroundUnlockReceiptEntity
import com.maxinesworld.coredatabase.WallClockTrust
import com.maxinesworld.coredatabase.InventoryDao
import com.maxinesworld.coredatabase.MiniGameResultDao
import com.maxinesworld.coredatabase.PlaygroundUnlockReceiptDao
import com.maxinesworld.coredatabase.RewardBreakDao
import com.maxinesworld.coredatabase.RewardBreakEntitlementEntity
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.RoomTransactionRunner
import androidx.lifecycle.SavedStateHandle
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RewardBreakHostClockTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun installMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restoreMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun activeEntitlement(
        startedAtEpochMillis: Long?,
        remainingMillis: Long = 300_000L,
        createdAtEpochMillis: Long = System.currentTimeMillis() - 10 * 60 * 1000L,
    ) = RewardBreakEntitlementEntity(
        id = "break-1",
        childId = "child-1",
        dailyQuestCompletionId = "child-1:2026-12-04",
        durationMillis = 300_000L,
        remainingMillis = remainingMillis,
        createdAtEpochMillis = createdAtEpochMillis,
        startedAtEpochMillis = startedAtEpochMillis,
        state = "ACTIVE",
    )

    private fun viewModel(
        dao: RewardBreakDao,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): RewardBreakViewModel {
        val godMode = mockk<GodModeManager>()
        coEvery { godMode.isEnabledNow(any()) } returns false
        val wallClock = mockk<WallClockTrust>()
        coEvery { wallClock.isTrustedNow(any()) } returns true
        return RewardBreakViewModel(
            rewardBreakDao = dao,
            playgroundUnlockReceiptDao = mockk<PlaygroundUnlockReceiptDao>(relaxed = true),
            miniGameResultDao = mockk<MiniGameResultDao>(relaxed = true),
            rewardDao = mockk<RewardDao>(relaxed = true),
            inventoryDao = mockk<InventoryDao>(relaxed = true),
            transactionRunner = mockk<RoomTransactionRunner>(relaxed = true),
            godModeManager = godMode,
            wallClockGuard = wallClock,
            savedStateHandle = savedStateHandle,
        )
    }

    @Test
    fun `pausing the host freezes the remaining time`() = runTest(dispatcher.scheduler) {
        val now = System.currentTimeMillis()
        val dao = mockk<RewardBreakDao>()
        coEvery { dao.getById("break-1") } returns activeEntitlement(
            startedAtEpochMillis = now - 2 * 60 * 1000L,
        )
        coEvery { dao.pauseActive(any(), any(), any()) } returns 1

        val model = viewModel(dao)
        model.onHostPause("child-1", "break-1")
        runCurrent()

        val frozen = slot<Long>()
        coVerify { dao.pauseActive("break-1", "child-1", capture(frozen)) }
        // Two of the five minutes were already spent; wall time while paused
        // must not subtract from the other three.
        assertTrue(
            "expected about 180s frozen, got ${frozen.captured}",
            frozen.captured in 178_000L..181_000L,
        )
    }

    @Test
    fun `resuming reanchors the frozen remainder and republishes ready`() = runTest(dispatcher.scheduler) {
        val now = System.currentTimeMillis()
        val paused = activeEntitlement(startedAtEpochMillis = null, remainingMillis = 180_000L)
        val resumed = activeEntitlement(startedAtEpochMillis = now, remainingMillis = 180_000L)
        val dao = mockk<RewardBreakDao>()
        coEvery { dao.getById("break-1") } returnsMany listOf(paused, resumed)
        coEvery { dao.resumePaused(any(), any(), any()) } returns 1
        coEvery { dao.pauseActive(any(), any(), any()) } returns 1

        val model = viewModel(dao)
        model.onHostResume("child-1", "break-1")
        runCurrent()

        coVerify { dao.resumePaused("break-1", "child-1", any()) }
        val ready = model.state.value as RewardBreakUiState.Ready
        assertTrue(
            "expected about 180s left after resume, got ${ready.remainingMillis}",
            ready.remainingMillis in 178_000L..180_000L,
        )

        // Stop the ticker before the test scheduler drains infinite delays.
        coEvery { dao.getById("break-1") } returns resumed
        model.onHostPause("child-1", "break-1")
        runCurrent()
    }

    @Test
    fun `a started game survives a recreated view model`() {
        val handle = SavedStateHandle()
        val model = viewModel(mockk(relaxed = true), handle)
        assertFalse(model.contentStarted.value)

        model.markContentStarted()
        assertTrue(model.contentStarted.value)

        // Simulates an activity recreate: same saved state, new ViewModel.
        val recreated = viewModel(mockk(relaxed = true), handle)
        assertTrue(recreated.contentStarted.value)
    }

    @Test
    fun `a backwards clock refuses the playground day pass`() = runTest(dispatcher.scheduler) {
        val dao = mockk<RewardBreakDao>(relaxed = true)
        val receipts = mockk<PlaygroundUnlockReceiptDao>()
        coEvery { receipts.getByChildAndDay("child-1", any()) } returns PlaygroundUnlockReceiptEntity(
            id = "child-1:day",
            childId = "child-1",
            dayKey = System.currentTimeMillis().toString(),
            sourceQuestSetHash = "hash",
        )
        val clock = mockk<WallClockTrust>()
        coEvery { clock.isTrustedNow(any()) } returns false
        val godMode = mockk<GodModeManager>()
        coEvery { godMode.isEnabledNow(any()) } returns false

        val viewModel = RewardBreakViewModel(
            rewardBreakDao = dao,
            playgroundUnlockReceiptDao = receipts,
            miniGameResultDao = mockk<MiniGameResultDao>(relaxed = true),
            rewardDao = mockk<RewardDao>(relaxed = true),
            inventoryDao = mockk<InventoryDao>(relaxed = true),
            transactionRunner = mockk<RoomTransactionRunner>(relaxed = true),
            godModeManager = godMode,
            wallClockGuard = clock,
            savedStateHandle = SavedStateHandle(),
        )

        viewModel.load("child-1", "break-1")
        advanceUntilIdle()

        assertTrue(viewModel.state.value is RewardBreakUiState.Unavailable)
    }
}
