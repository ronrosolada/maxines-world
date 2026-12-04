package com.maxinesworld.coredatabase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GodModeStatePolicyTest {
    private val t = 1_000_000_000_000L

    @Test
    fun `a fresh 30-minute window is active`() {
        val state = godModeStateAt(t + GodModeManager.PREVIEW_DURATION_MILLIS, t)

        assertTrue(state.isActive)
        assertEquals(30, state.remainingMinutes)
    }

    @Test
    fun `expiry is exclusive at the deadline`() {
        assertTrue(godModeStateAt(t + 1, t).isActive)
        assertFalse(godModeStateAt(t, t).isActive)
        assertFalse(godModeStateAt(t - 1, t).isActive)
    }

    @Test
    fun `thirty one minutes later the preview is off`() {
        val state = godModeStateAt(t + GodModeManager.PREVIEW_DURATION_MILLIS, t + 31 * 60 * 1000L)

        assertFalse(state.isActive)
        assertEquals(0, state.remainingMinutes)
    }

    @Test
    fun `remaining minutes round up so the banner never shows zero while active`() {
        assertEquals(1, godModeStateAt(t + 1, t).remainingMinutes)
        assertEquals(2, godModeStateAt(t + 61_000L, t).remainingMinutes)
    }

    @Test
    fun `no stored deadline means off`() {
        assertFalse(godModeStateAt(null, t).isActive)
    }
}
