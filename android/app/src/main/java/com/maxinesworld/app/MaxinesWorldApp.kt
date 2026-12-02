package com.maxinesworld.app

import android.app.Application
import androidx.work.WorkManager
import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.ParentAccountDao
import com.maxinesworld.featureprogress.ProgressSyncWorker
import com.maxinesworld.featureprogress.SyncPolicy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MaxinesWorldApp : Application() {

    @Inject lateinit var parentAccountDao: ParentAccountDao
    @Inject lateinit var childProfileDao: ChildProfileDao

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        cancelLegacySyncWork()
    }

    /**
     * Legacy builds could have queued a periodic progress sync per child. Sync is off in
     * daily-use builds, so those requests are cancelled by their exact unique-work names —
     * they predate tags, and WorkManager cannot enumerate unique names by prefix.
     */
    private fun cancelLegacySyncWork() {
        if (SyncPolicy.syncEnabled) return
        scope.launch {
            val parent = parentAccountDao.getParent() ?: return@launch
            val childIds = childProfileDao.getByParent(parent.id).map { it.id }
            if (childIds.isEmpty()) return@launch
            ProgressSyncWorker.cancelLegacySyncWork(childIds, WorkManager.getInstance(this@MaxinesWorldApp))
        }
    }
}
