package com.maxinesworld.app

import java.io.File

/** Startup cleanup for voice clips left behind by a crash or process death. */
internal object VoiceRecordingCleanup {

    const val MAX_AGE_MILLIS = 60 * 60 * 1000L
    private const val PREFIX = "voice-"
    private const val SUFFIX = ".m4a"

    /** Deletes `voice-*.m4a` files older than [maxAgeMillis]; returns how many were removed. */
    fun deleteOlderThan(
        cacheDir: File,
        now: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = MAX_AGE_MILLIS,
    ): Int {
        val cutoff = now - maxAgeMillis
        val stale = cacheDir.listFiles { file ->
            file.isFile &&
                file.name.startsWith(PREFIX) &&
                file.name.endsWith(SUFFIX) &&
                file.lastModified() < cutoff
        } ?: return 0
        return stale.count { it.delete() }
    }
}
