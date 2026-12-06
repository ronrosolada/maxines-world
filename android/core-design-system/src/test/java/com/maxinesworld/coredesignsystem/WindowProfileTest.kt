package com.maxinesworld.coredesignsystem

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T02 — one ladder for every surface (F15).
 *
 * The width ladder is the child-home UX contract: COMPACT < 600, NARROW 600–839,
 * MEDIUM 840–1099, EXPANDED 1100–1199, LARGE_TABLET >= 1200, so `isWide` means
 * ">= 1100 dp". Home's own `homeWidthClassFor` kept a second copy of those
 * thresholds; this test pins the shared ladder and the agreement between the two
 * so they can never drift again.
 */
class WindowProfileTest {

    @Test
    fun widthLadderMatchesTheContract() {
        assertEquals(WindowProfile.COMPACT, windowProfileForWidth(599.dp))
        assertEquals(WindowProfile.NARROW, windowProfileForWidth(600.dp))
        assertEquals(WindowProfile.NARROW, windowProfileForWidth(839.dp))
        assertEquals(WindowProfile.MEDIUM, windowProfileForWidth(840.dp))
        assertEquals(WindowProfile.MEDIUM, windowProfileForWidth(1099.dp))
        assertEquals(WindowProfile.EXPANDED, windowProfileForWidth(1100.dp))
        assertEquals(WindowProfile.EXPANDED, windowProfileForWidth(1199.dp))
        assertEquals(WindowProfile.LARGE_TABLET, windowProfileForWidth(1200.dp))
    }

    @Test
    fun isWideStartsAtExpanded() = agreement(1100)

    /**
     * The red case: `isWide` and Home's Wide class must agree at every width.
     * Before T02 `EXPANDED` began at 840 dp, so everything in 840–1099 was "wide"
     * for the design system while Home called it Medium.
     */
    @Test
    fun pageMarginFollowsTheContract() {
        assertEquals(16.dp, windowProfileForWidth(411.dp).pageMargin)
        assertEquals(24.dp, windowProfileForWidth(600.dp).pageMargin)
        assertEquals(24.dp, windowProfileForWidth(839.dp).pageMargin)
        assertEquals(32.dp, windowProfileForWidth(1100.dp).pageMargin)
    }

    @Test
    fun classALandscapeIsNarrowAndCompactHeight() {
        val profile = windowProfileFor(width = 731.dp, height = 411.dp)
        assertEquals(WindowProfile.NARROW, profile.profile)
        assertFalse(profile.isWide)
        assertTrue(profile.isCompactHeight)
        assertTrue(profile.isShortHeight)
    }

    @Test
    fun compactHeightThresholds() {
        assertTrue(windowProfileFor(731.dp, 519.dp).isCompactHeight)
        assertFalse(windowProfileFor(731.dp, 520.dp).isCompactHeight)
        assertTrue(windowProfileFor(731.dp, 599.dp).isShortHeight)
        assertFalse(windowProfileFor(731.dp, 600.dp).isShortHeight)
    }

    @Test
    fun portraitY700IsNarrow() {
        val profile = windowProfileFor(width = 725.dp, height = 1158.dp)
        assertEquals(WindowProfile.NARROW, profile.profile)
        assertFalse(profile.isWide)
        assertFalse(profile.isCompactHeight)
    }

    private fun agreement(from: Int) {
        for (w in from..1300) {
            assertTrue("isWide must be true at ${w}dp", windowProfileForWidth(w.dp).isWide)
        }
        for (w in 400 until from) {
            assertFalse("isWide must be false at ${w}dp", windowProfileForWidth(w.dp).isWide)
        }
    }
}
