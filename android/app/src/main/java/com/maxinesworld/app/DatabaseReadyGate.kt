package com.maxinesworld.app

import com.maxinesworld.coredatabase.DatabaseCorruptionGuard
import kotlinx.coroutines.CompletableDeferred

/**
 * Set once the startup corruption check has finished. Database providers wait on
 * this gate so no Room open can race the guard.
 */
internal object DatabaseReadyGate {
    private val ready = CompletableDeferred<DatabaseCorruptionGuard.Outcome>()

    val isReady: Boolean get() = ready.isCompleted

    suspend fun await(): DatabaseCorruptionGuard.Outcome = ready.await()

    fun complete(outcome: DatabaseCorruptionGuard.Outcome) {
        ready.complete(outcome)
    }

    /** The guard's outcome once known; null while the check is still running. */
    val outcome: DatabaseCorruptionGuard.Outcome?
        get() = if (ready.isCompleted) ready.getCompleted() else null

    /** True when a confirmed corruption must keep the child UI closed. */
    val recoveryRequired: Boolean
        get() = outcome == DatabaseCorruptionGuard.Outcome.RECOVERY_REQUIRED
}