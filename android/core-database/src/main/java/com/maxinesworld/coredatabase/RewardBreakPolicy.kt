package com.maxinesworld.coredatabase

/**
 * Pure reward-break rules shared by entitlement creation and route/session code.
 *
 * Entitlements are created once for a child/day, start only when the child
 * chooses a game, and become unusable after consumption or expiry.
 */
object RewardBreakPolicy {
    const val DEFAULT_DURATION_MILLIS: Long = 5 * 60 * 1000L

    /**
     * T3.7: a day pass buys at most three 5-minute sessions. The count lives on
     * the per-day entitlement row and is claimed atomically, so rapid taps or a
     * process kill between screens cannot exceed the limit.
     */
    const val MAX_DAY_PASS_SESSIONS: Int = 3

    const val CREATED = "CREATED"
    const val ACTIVE = "ACTIVE"
    const val CONSUMED = "CONSUMED"

    fun dailyQuestCompletionId(childId: String, dayKey: String): String =
        "$childId:$dayKey"

    fun newEntitlement(
        id: String,
        childId: String,
        dailyQuestCompletionId: String,
        nowEpochMillis: Long,
        durationMillis: Long = DEFAULT_DURATION_MILLIS,
    ): RewardBreakEntitlementEntity = RewardBreakEntitlementEntity(
        id = id,
        childId = childId,
        dailyQuestCompletionId = dailyQuestCompletionId,
        durationMillis = durationMillis,
        remainingMillis = durationMillis,
        createdAtEpochMillis = nowEpochMillis,
        state = CREATED,
    )

    fun remainingAt(
        entitlement: RewardBreakEntitlementEntity,
        nowEpochMillis: Long,
    ): Long {
        if (entitlement.state == CONSUMED) return 0L
        if (entitlement.state != ACTIVE) return entitlement.remainingMillis.coerceAtLeast(0L)

        val startedAt = entitlement.startedAtEpochMillis ?: return entitlement.remainingMillis.coerceAtLeast(0L)
        val elapsed = (nowEpochMillis - startedAt).coerceAtLeast(0L)
        return (entitlement.remainingMillis - elapsed).coerceAtLeast(0L)
    }

    fun canStart(entitlement: RewardBreakEntitlementEntity): Boolean =
        entitlement.state == CREATED && entitlement.remainingMillis > 0L

    fun canUse(
        entitlement: RewardBreakEntitlementEntity,
        nowEpochMillis: Long,
    ): Boolean = when (entitlement.state) {
        CREATED -> entitlement.remainingMillis > 0L
        ACTIVE -> remainingAt(entitlement, nowEpochMillis) > 0L
        else -> false
    }

    /**
     * Validates a game result against the persisted active session.
     *
     * The result must start after the entitlement was created (a paused host
     * moves `startedAtEpochMillis` forward on resume, so anchoring on that
     * would reject rounds that began before a pause) and must end while the
     * break is still usable. The game callback is app-internal today, but
     * keeping the temporal checks here prevents stale or malformed results
     * from being recorded if another route or future integration supplies one.
     */
    fun isValidResultWindow(
        entitlement: RewardBreakEntitlementEntity,
        resultStartedAtEpochMillis: Long,
        resultEndedAtEpochMillis: Long,
        nowEpochMillis: Long,
    ): Boolean {
        return entitlement.state == ACTIVE &&
            resultStartedAtEpochMillis >= entitlement.createdAtEpochMillis &&
            resultEndedAtEpochMillis >= resultStartedAtEpochMillis &&
            resultEndedAtEpochMillis <= nowEpochMillis &&
            canUse(entitlement, resultEndedAtEpochMillis)
    }
}
