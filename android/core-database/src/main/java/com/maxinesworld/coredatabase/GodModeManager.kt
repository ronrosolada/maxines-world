package com.maxinesworld.coredatabase

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.godModeDataStore: DataStore<Preferences> by preferencesDataStore(name = "god_mode_prefs")

/**
 * Snapshot of a child's preview window. [remainingMinutes] is rounded up so a
 * banner never claims "0 min" while the preview is still usable.
 */
data class GodModeState(
    val isActive: Boolean = false,
    val remainingMinutes: Int = 0,
) {
    companion object {
        val Off = GodModeState()
    }
}

/** Pure policy used by storage and by tests. */
internal fun godModeStateAt(enabledUntilEpochMillis: Long?, nowEpochMillis: Long): GodModeState {
    if (enabledUntilEpochMillis == null || enabledUntilEpochMillis <= nowEpochMillis) return GodModeState.Off
    val remainingMillis = enabledUntilEpochMillis - nowEpochMillis
    val minutes = ((remainingMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    return GodModeState(isActive = true, remainingMinutes = minutes)
}

/**
 * Parent-controlled preview switch for the gamified reward surfaces.
 *
 * God mode is intentionally a projection, not a reward grant: it never inserts
 * lesson completions, badges, inventory rows, currency, or reward entitlements.
 * It also expires: enabling it opens a fixed [PREVIEW_DURATION_MILLIS] window so
 * a forgotten toggle cannot leave the app permanently fake-unlocked.
 * The UI that changes it lives behind the authenticated Parent Dashboard.
 */
@Singleton
class GodModeManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        const val GOD_MODE_REWARD_BREAK_ID = "god-mode-playground"
        const val PREVIEW_DURATION_MILLIS = 30 * 60 * 1000L

        private fun untilKeyFor(childId: String) = longPreferencesKey("enabled_until_$childId")

        /** Legacy boolean key, read only so an upgrade cannot resurrect a stale preview. */
        private fun legacyKeyFor(childId: String) = booleanPreferencesKey("enabled_$childId")
    }

    /** Live preview snapshot for ONE child — scoped so it never leaks across profiles. */
    fun previewState(childId: String): Flow<GodModeState> =
        context.godModeDataStore.data.map { preferences ->
            godModeStateAt(
                enabledUntilEpochMillis = preferences[untilKeyFor(childId)],
                nowEpochMillis = System.currentTimeMillis(),
            )
        }

    /** God-mode preview state for ONE child — scoped so it never leaks across profiles. */
    fun isEnabled(childId: String): Flow<Boolean> = previewState(childId).map { it.isActive }

    suspend fun isEnabledNow(childId: String): Boolean = stateNow(childId).isActive

    /** Testable snapshot: pass [nowEpochMillis] to evaluate the window at another instant. */
    suspend fun stateNow(
        childId: String,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): GodModeState {
        val preferences = context.godModeDataStore.data.first()
        return godModeStateAt(preferences[untilKeyFor(childId)], nowEpochMillis)
    }

    suspend fun setEnabled(childId: String, enabled: Boolean) {
        context.godModeDataStore.edit { preferences ->
            preferences.remove(legacyKeyFor(childId))
            if (enabled) {
                preferences[untilKeyFor(childId)] =
                    System.currentTimeMillis() + PREVIEW_DURATION_MILLIS
            } else {
                preferences.remove(untilKeyFor(childId))
            }
        }
    }
}
