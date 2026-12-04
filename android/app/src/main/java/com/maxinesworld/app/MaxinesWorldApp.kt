package com.maxinesworld.app

import android.app.Application
import com.maxinesworld.coredatabase.DatabaseCorruptionGuard
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class MaxinesWorldApp : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        cleanupStaleVoiceRecordings()
        scope.launch {
            try {
                DatabaseCorruptionGuard.checkAndQuarantine(this@MaxinesWorldApp)
            } finally {
                // Room providers wait for this gate; always release it, even on failure.
                DatabaseReadyGate.complete()
            }
        }
    }

    private fun cleanupStaleVoiceRecordings() {
        scope.launch {
            VoiceRecordingCleanup.deleteOlderThan(cacheDir)
        }
    }
}
