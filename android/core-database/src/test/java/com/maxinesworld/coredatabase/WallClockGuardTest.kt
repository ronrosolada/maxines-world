package com.maxinesworld.coredatabase

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** T3.8: only a backwards jump larger than the tolerance counts as a rollback. */
class WallClockGuardTest {
    private val base = 1_800_000_000_000L

    @Test
    fun `normal forward time is trusted`() {
        assertFalse(WallClockGuard.isRegression(base + 60_000L, base))
    }

    @Test
    fun `small corrections within the tolerance are trusted`() {
        assertFalse(WallClockGuard.isRegression(base - 10 * 60 * 1000L, base))
        assertFalse(WallClockGuard.isRegression(base - 9 * 60 * 1000L, base))
    }

    @Test
    fun `a jump past the tolerance is a regression`() {
        assertTrue(WallClockGuard.isRegression(base - 10 * 60 * 1000L - 1L, base))
        assertTrue(WallClockGuard.isRegression(base - 24 * 60 * 60 * 1000L, base))
    }

    @Test
    fun `a first launch has no high water mark and is trusted`() {
        assertFalse(WallClockGuard.isRegression(base, null))
    }
}
