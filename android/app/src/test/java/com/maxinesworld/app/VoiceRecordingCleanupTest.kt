package com.maxinesworld.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VoiceRecordingCleanupTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun deletesOnlyStaleVoiceClips() {
        val now = 10_000_000L
        val cache = temp.newFolder("cache")
        val stale = File(cache, "voice-1.m4a").apply { writeText("old"); setLastModified(now - 3_600_001L) }
        val fresh = File(cache, "voice-2.m4a").apply { writeText("new"); setLastModified(now - 1_000L) }
        val other = File(cache, "lesson.bin").apply { writeText("keep"); setLastModified(0L) }

        assertEquals(1, VoiceRecordingCleanup.deleteOlderThan(cache, now))

        assertFalse(stale.exists())
        assertTrue(fresh.exists())
        assertTrue(other.exists())
    }
}
