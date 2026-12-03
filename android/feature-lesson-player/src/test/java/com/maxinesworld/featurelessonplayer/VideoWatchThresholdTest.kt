package com.maxinesworld.featurelessonplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoWatchThresholdTest {
    @Test
    fun `a scrub to the end does not count as watched`() {
        assertFalse(countsAsWatched(playedMs = 2_000, durationMs = 300_000))
    }

    @Test
    fun `eighty percent real playback does count`() {
        assertTrue(countsAsWatched(playedMs = 240_000, durationMs = 300_000))
    }

    @Test
    fun `just under the threshold still does not count`() {
        assertFalse(countsAsWatched(playedMs = 239_999, durationMs = 300_000))
    }

    @Test
    fun `an unknown duration never completes`() {
        assertFalse(countsAsWatched(playedMs = 500_000, durationMs = 0))
    }
}
