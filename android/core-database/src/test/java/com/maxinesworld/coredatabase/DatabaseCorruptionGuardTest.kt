package com.maxinesworld.coredatabase

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseCorruptionGuardTest {

    @Test
    fun requiresRoomForTheOriginalAndTheCopy() {
        assertFalse(DatabaseCorruptionGuard.hasSpaceForQuarantine(dbSize = 100, usableSpace = 199))
        assertTrue(DatabaseCorruptionGuard.hasSpaceForQuarantine(dbSize = 100, usableSpace = 200))
    }
}
