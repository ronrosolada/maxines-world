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
            // Always release the gate, even if the check itself throws: Room
            // providers block on it, and the app must still start.
            val outcome = try {
                DatabaseCorruptionGuard.checkAndQuarantine(this@MaxinesWorldApp)
            } catch (_: Exception) {
                DatabaseCorruptionGuard.Outcome.UNKNOWN_ERROR
            }
            DatabaseReadyGate.complete(outcome)
        }
    }

    private fun cleanupStaleVoiceRecordings() {
        scope.launch {
            VoiceRecordingCleanup.deleteOlderThan(cacheDir)
        }
    }
}
