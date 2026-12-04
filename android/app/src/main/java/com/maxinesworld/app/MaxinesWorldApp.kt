package com.maxinesworld.app

import android.app.Application
import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.DatabaseCorruptionGuard
import com.maxinesworld.coredatabase.ParentAccountDao
import com.maxinesworld.featureprogress.ProgressSyncWorker
import com.maxinesworld.featureprogress.SyncPolicy
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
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
            cancelLegacySyncWorkInternal()
        }
    }

    private fun cleanupStaleVoiceRecordings() {
        scope.launch {
            VoiceRecordingCleanup.deleteOlderThan(cacheDir)
        }
    }

    /**
     * Legacy builds could have queued a periodic progress sync per child. Sync is off in
     * daily-use builds, so those requests are cancelled by their exact unique-work names —
     * they predate tags, and WorkManager cannot enumerate unique names by prefix.
     *
     * DAOs come from an entry point rather than field injection: Hilt's compiler cannot
     * read the Kotlin 2.1 metadata of a members-injected Application class.
     */
    private suspend fun cancelLegacySyncWorkInternal() {
        if (SyncPolicy.syncEnabled) return
        val entryPoint = EntryPointAccessors.fromApplication(
            this@MaxinesWorldApp,
            SyncStartupEntryPoint::class.java,
        )
        val parent = entryPoint.parentAccountDao().getParent() ?: return
        val childIds = entryPoint.childProfileDao().getByParent(parent.id).map { it.id }
        if (childIds.isEmpty()) return
        ProgressSyncWorker.cancelLegacySyncWork(this@MaxinesWorldApp, childIds)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface SyncStartupEntryPoint {
    fun parentAccountDao(): ParentAccountDao
    fun childProfileDao(): ChildProfileDao
}
