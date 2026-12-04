package com.maxinesworld.coredatabase

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.wallClockDataStore: DataStore<Preferences> by preferencesDataStore(name = "wall_clock_prefs")

/** T3.8: the reward-granting half of the wall-clock guard, injectable for tests. */
interface WallClockTrust {
    suspend fun isTrustedNow(nowEpochMillis: Long = System.currentTimeMillis()): Boolean
}

/**
 * T3.8: detects a wall clock that moved backwards by more than [MAX_REGRESSION_MILLIS].
 *
 * Nothing is ever deleted when this fires. Day passes and new reward breaks are
 * refused while the clock is untrusted, and the parent dashboard shows a notice.
 * The high-water mark only moves forward, so rolling the clock back and forth
 * cannot re-mint a daily reward.
 */
@Singleton
class WallClockGuard @Inject constructor(
    @ApplicationContext private val context: Context,
) : WallClockTrust {
    companion object {
        const val MAX_REGRESSION_MILLIS = 10 * 60 * 1000L

        private val LAST_SEEN = longPreferencesKey("last_seen_wall_clock_millis")
        private val ROLLBACK_AT = longPreferencesKey("clock_rollback_detected_at_millis")

        /** True when [now] is more than ten minutes earlier than [lastSeen]. */
        fun isRegression(nowEpochMillis: Long, lastSeenEpochMillis: Long?): Boolean =
            lastSeenEpochMillis != null && nowEpochMillis < lastSeenEpochMillis - MAX_REGRESSION_MILLIS
    }

    /** True while a clock rollback has been seen and not yet corrected. */
    fun rollbackDetected(): Flow<Boolean> =
        context.wallClockDataStore.data.map { preferences -> (preferences[ROLLBACK_AT] ?: 0L) > 0L }

    fun lastSeen(): Flow<Long?> =
        context.wallClockDataStore.data.map { preferences -> preferences[LAST_SEEN] }

    /** Whether rewards may be granted at [now]. A first launch is trusted. */
    override suspend fun isTrustedNow(nowEpochMillis: Long): Boolean =
        !isRegression(nowEpochMillis, context.wallClockDataStore.data.first()[LAST_SEEN])

    /**
     * Records an app-foreground observation. Returns true when the clock moved
     * backwards. The high-water mark never decreases; a rollback notice is
     * cleared once the clock catches up again.
     */
    suspend fun recordForeground(nowEpochMillis: Long = System.currentTimeMillis()): Boolean {
        var regressed = false
        context.wallClockDataStore.edit { preferences ->
            val lastSeen = preferences[LAST_SEEN]
            regressed = isRegression(nowEpochMillis, lastSeen)
            if (regressed) {
                if (preferences[ROLLBACK_AT] == null) preferences[ROLLBACK_AT] = nowEpochMillis
            } else if (lastSeen != null && nowEpochMillis >= lastSeen) {
                preferences.remove(ROLLBACK_AT)
            }
            val highWater = maxOf(lastSeen ?: nowEpochMillis, nowEpochMillis)
            preferences[LAST_SEEN] = highWater
        }
        return regressed
    }
}
