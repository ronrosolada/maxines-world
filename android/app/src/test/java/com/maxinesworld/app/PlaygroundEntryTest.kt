package com.maxinesworld.app

import com.maxinesworld.coredatabase.GodModeManager
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PlaygroundEntryTest {
    private val day = LocalDate.of(2026, 12, 3)

    @Test
    fun `non god mode reuses the id the daily quest writer created`() {
        assertEquals(
            "reward-break:child-1:2026-12-03",
            playgroundRewardBreakId("child-1", godMode = false, today = day),
        )
    }

    @Test
    fun `god mode keeps the global playground id`() {
        assertEquals(
            GodModeManager.GOD_MODE_REWARD_BREAK_ID,
            playgroundRewardBreakId("child-1", godMode = true, today = day),
        )
    }
}
