package com.maxinesworld.featureauth

import org.junit.Assert.assertEquals
import org.junit.Test

class LockoutPolicyTest {

    @Test
    fun `attempt counter saturates instead of overflowing`() {
        assertEquals(1, LockoutPolicy.nextAttempts(0))
        assertEquals(50, LockoutPolicy.nextAttempts(49))
        assertEquals(50, LockoutPolicy.nextAttempts(50))
        assertEquals(50, LockoutPolicy.nextAttempts(Int.MAX_VALUE))
    }

    @Test
    fun `lockout starts at five failures and escalates to the cap`() {
        assertEquals(0L, LockoutPolicy.lockoutMillisFor(0))
        assertEquals(0L, LockoutPolicy.lockoutMillisFor(4))
        assertEquals(30_000L, LockoutPolicy.lockoutMillisFor(5))
        assertEquals(60_000L, LockoutPolicy.lockoutMillisFor(10))
        assertEquals(120_000L, LockoutPolicy.lockoutMillisFor(15))
        assertEquals(300_000L, LockoutPolicy.lockoutMillisFor(45))
        assertEquals(300_000L, LockoutPolicy.lockoutMillisFor(50))
    }

    @Test
    fun `within a boot the monotonic clock is authoritative`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 10_000L,
            durationMillis = 30_000L,
            untilWallClock = 1_030_000L,
            nowWallClock = 1_000_000L,
            nowElapsedRealtime = 15_000L,
        )
        assertEquals(25_000L, remaining)
    }

    @Test
    fun `a reboot re-arms the full lockout even when the wall clock says it expired`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 100_000L,
            durationMillis = 60_000L,
            untilWallClock = 1_060_000L,
            nowWallClock = 9_999_999L, // wall clock far past the old deadline
            nowElapsedRealtime = 5_000L, // monotonic restarted with the reboot
        )
        assertEquals(60_000L, remaining)
    }

    @Test
    fun `a reboot keeps at least the stored duration when the wall clock moves backward`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 100_000L,
            durationMillis = 30_000L,
            untilWallClock = 1_030_000L,
            nowWallClock = 1_000_000L,
            nowElapsedRealtime = 2_000L,
        )
        assertEquals(30_000L, remaining)
    }

    @Test
    fun `moving the wall clock back cannot shorten a lockout`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 10_000L,
            durationMillis = 60_000L,
            untilWallClock = 2_000_000L,
            nowWallClock = 1_000_000L, // clock jumped back an hour
            nowElapsedRealtime = 40_000L,
        )
        assertEquals(30_000L, remaining)
    }

    @Test
    fun `moving the wall clock forward cannot shorten a lockout either`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 10_000L,
            durationMillis = 60_000L,
            untilWallClock = 1_060_000L,
            nowWallClock = 9_999_999L, // clock jumped far ahead
            nowElapsedRealtime = 20_000L,
        )
        assertEquals(50_000L, remaining)
    }

    @Test
    fun `after a reboot the wall clock is used but bounded by one duration`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 500_000L, // previous uptime anchor
            durationMillis = 30_000L,
            untilWallClock = 1_030_000L,
            nowWallClock = 1_000_000L,
            nowElapsedRealtime = 2_000L, // reboot: monotonic clock restarted
        )
        assertEquals(30_000L, remaining)
    }

    @Test
    fun `a forward clock jump after reboot cannot unlock early and stays bounded`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 500_000L,
            durationMillis = 30_000L,
            untilWallClock = 1_000_000L,
            nowWallClock = 9_000_000L,
            nowElapsedRealtime = 1_000L,
        )
        // Re-armed for one duration, never the full wall-clock gap.
        assertEquals(30_000L, remaining)
    }

    @Test
    fun `legacy records without a monotonic anchor fall back to the wall clock`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 0L,
            durationMillis = 0L,
            untilWallClock = 1_030_000L,
            nowWallClock = 1_000_000L,
            nowElapsedRealtime = 5_000L,
        )
        assertEquals(30_000L, remaining)
    }

    @Test
    fun `expired lockouts report zero`() {
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = 10_000L,
            durationMillis = 30_000L,
            untilWallClock = 1_030_000L,
            nowWallClock = 1_060_000L,
            nowElapsedRealtime = 60_000L,
        )
        assertEquals(0L, remaining)
    }
}
