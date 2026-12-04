package com.maxinesworld.featurechildhome

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuestPassDayTest {
    private val zone: ZoneId = ZoneId.of("Asia/Manila")

    private fun epochAt(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `a pass earlier today counts for today`() {
        val today = LocalDate.of(2026, 12, 4)
        assertTrue(wasPassedOnDay(epochAt(today, 0, 0), "2026-12-04", zone))
        assertTrue(wasPassedOnDay(epochAt(today, 23, 59), "2026-12-04", zone))
    }

    @Test
    fun `a pass from yesterday does not count for today`() {
        val yesterday = LocalDate.of(2026, 12, 3)
        assertFalse(wasPassedOnDay(epochAt(yesterday, 23, 59), "2026-12-04", zone))
        assertFalse(wasPassedOnDay(epochAt(yesterday, 0, 1), "2026-12-04", zone))
    }

    @Test
    fun `a missing timestamp is trusted for id-only callers`() {
        assertTrue(wasPassedOnDay(null, "2026-12-04", zone))
    }
}
