package com.maxinesworld.app

import com.maxinesworld.coredatabase.GodModeManager
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reward-break id used when a child opens the Playground from the home screen (C1).
 *
 * God mode keeps the global playground id because it never creates an
 * entitlement. Every other child must reuse the id `DailyQuestRewardWriter`
 * wrote for the day (`reward-break:<child>:<day>`); passing a different id makes
 * `RewardBreakViewModel.ensurePlaygroundSession` insert a second row with the
 * same UNIQUE `dailyQuestCompletionId`, which `insertIgnoring` drops.
 */
internal fun playgroundRewardBreakId(
    childId: String,
    godMode: Boolean,
    today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
): String = if (godMode) {
    GodModeManager.GOD_MODE_REWARD_BREAK_ID
} else {
    "reward-break:$childId:$today"
}
