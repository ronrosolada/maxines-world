package com.maxinesworld.featureprogress

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.IOException
import java.util.concurrent.TimeUnit

class ProgressSyncWorker(
    appContext: Context,
    params: WorkerParameters,
    private val syncRepository: ProgressSyncRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Daily-use builds never sync: queued legacy work and any future request
        // must be inert, not merely less frequent.
        if (!SyncPolicy.syncEnabled) return Result.success(workDataOf(KEY_SKIPPED to true))

        val childId = inputData.getString(KEY_CHILD_ID) ?: return Result.failure()
        val lastTimestamp = inputData.getLong(KEY_LAST_TIMESTAMP, 0L)

        return when (val result = syncRepository.sync(childId, lastTimestamp)) {
            is SyncResult.Success -> {
                val output = workDataOf(
                    "pushed" to result.pushedCount,
                    "pulled" to result.pulledCount
                )
                Result.success(output)
            }
            is SyncResult.Error -> {
                when (result.cause) {
                    is IOException -> Result.retry()
                    else -> Result.failure(workDataOf("error" to result.message))
                }
            }
        }
    }

    companion object {
        const val WORK_NAME_PERIODIC = "maxines_progress_periodic_sync"
        const val TAG_PERIODIC = "maxines_progress_sync"
        const val KEY_CHILD_ID = "child_id"
        const val KEY_LAST_TIMESTAMP = "last_timestamp"
        const val KEY_SKIPPED = "skipped"

        /** Unique-work name for one child. WorkManager cannot enumerate names by prefix. */
        fun periodicWorkName(childId: String): String = "$WORK_NAME_PERIODIC:$childId"

        /**
         * Cancels legacy periodic sync for every stored child. Names are built from the
         * persisted child ids because legacy requests carry no tag; requests queued from
         * older builds are untagged, so a tag-based sweep would miss them.
         */
        fun cancelLegacySyncWork(
            childIds: Collection<String>,
            workManager: WorkManager,
        ) {
            childIds.forEach { workManager.cancelUniqueWork(periodicWorkName(it)) }
        }

        /** Startup entry point; keeps WorkManager on this module's classpath. */
        fun cancelLegacySyncWork(context: Context, childIds: Collection<String>) {
            cancelLegacySyncWork(childIds, WorkManager.getInstance(context))
        }

        fun schedulePeriodicSync(context: Context, childId: String) {
            val syncRequest = periodicRequestOrNull(childId) ?: return

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                periodicWorkName(childId),
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
            )
        }

        /** Null while sync is disabled, so scheduling cannot even enqueue inert work. */
        @VisibleForTesting
        internal fun periodicRequestOrNull(childId: String): PeriodicWorkRequest? {
            if (!SyncPolicy.syncEnabled) return null

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            return PeriodicWorkRequestBuilder<ProgressSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_CHILD_ID to childId))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(TAG_PERIODIC)
                .build()
        }
    }
}
