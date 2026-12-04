package com.maxinesworld.featureauth

/**
 * Pure lockout arithmetic so the timing rules can be tested without Android clocks.
 *
 * Policy: lock after every [MAX_ATTEMPTS_BEFORE_LOCK] consecutive failures, doubling from
 * [BASE_LOCKOUT_MILLIS] and capped at [MAX_LOCKOUT_MILLIS]. The attempt counter saturates at
 * [MAX_TRACKED_ATTEMPTS] so a long fuzzing session cannot overflow it or inflate the lock.
 */
object LockoutPolicy {

    const val MAX_ATTEMPTS_BEFORE_LOCK = 5
    const val BASE_LOCKOUT_MILLIS = 30_000L
    const val MAX_LOCKOUT_MILLIS = 300_000L
    const val MAX_TRACKED_ATTEMPTS = 50

    fun nextAttempts(current: Int): Int =
        if (current >= MAX_TRACKED_ATTEMPTS) MAX_TRACKED_ATTEMPTS else (current + 1).coerceAtLeast(1)

    /** 0 while under the threshold; 30s, 60s, 120s, 240s, then 300s for every further block. */
    fun lockoutMillisFor(attempts: Int): Long {
        if (attempts < MAX_ATTEMPTS_BEFORE_LOCK) return 0L
        val level = (attempts / MAX_ATTEMPTS_BEFORE_LOCK).coerceAtMost(5)
        return (BASE_LOCKOUT_MILLIS shl (level - 1)).coerceAtMost(MAX_LOCKOUT_MILLIS)
    }

    /**
     * Remaining lock time.
     *
     * Within a boot the monotonic clock is authoritative, so moving the wall clock neither
     * shortens nor extends a lockout. After a reboot — detected by the monotonic clock running
     * *behind* the stored anchor — the lock is re-armed for its full stored duration against the
     * new boot. The wall clock is not trusted here: a forward jump past the old deadline must not
     * turn an active lock into an instant unlock.
     */
    fun remainingMillis(
        anchorElapsedRealtime: Long,
        durationMillis: Long,
        untilWallClock: Long,
        nowWallClock: Long,
        nowElapsedRealtime: Long,
    ): Long {
        val boundedDuration = durationMillis.coerceIn(0L, MAX_LOCKOUT_MILLIS)
        if (anchorElapsedRealtime <= 0L) {
            // Legacy record without a monotonic anchor: wall clock only, bounded.
            return (untilWallClock - nowWallClock).coerceIn(0L, MAX_LOCKOUT_MILLIS)
        }
        return if (nowElapsedRealtime < anchorElapsedRealtime) {
            boundedDuration
        } else {
            (anchorElapsedRealtime + boundedDuration - nowElapsedRealtime).coerceAtLeast(0L)
        }
    }
}
