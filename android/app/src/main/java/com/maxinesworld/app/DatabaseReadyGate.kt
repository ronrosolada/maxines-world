package com.maxinesworld.app

import kotlinx.coroutines.CompletableDeferred

/**
 * Set once the startup corruption check has finished. Database providers wait on
 * this gate so no Room open can race the guard.
 */
internal object DatabaseReadyGate {
    private val ready = CompletableDeferred<Unit>()

    val isReady: Boolean get() = ready.isCompleted

    suspend fun await() = ready.await()

    fun complete() {
        ready.complete(Unit)
    }
}
