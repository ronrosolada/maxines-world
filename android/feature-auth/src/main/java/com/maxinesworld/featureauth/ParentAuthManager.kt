package com.maxinesworld.featureauth

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

internal val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(name = "auth_prefs")

/**
 * Single-owner parent credential.
 *
 * There is no enrolment of additional caregivers and no in-app recovery: the caregiver sets a
 * 6-digit PIN on first run, and the only reset is clearing the app's data from Android settings.
 * A build that still carries the old shipped PIN is treated as unconfigured.
 */
@Singleton
class ParentAuthManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        @VisibleForTesting
        internal val KEY_PIN_HASH = stringPreferencesKey("parent_pin_hash")

        @VisibleForTesting
        internal val KEY_PIN_SALT = stringPreferencesKey("parent_pin_salt")

        @VisibleForTesting
        internal val KEY_DISPLAY_NAME = stringPreferencesKey("parent_display_name")

        @VisibleForTesting
        internal val KEY_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")

        @VisibleForTesting
        internal val KEY_LOCKED_UNTIL = longPreferencesKey("pin_locked_until_epoch_millis")

        @VisibleForTesting
        internal val KEY_LOCK_DURATION = longPreferencesKey("pin_lock_duration_millis")

        @VisibleForTesting
        internal val KEY_LOCK_ANCHOR = longPreferencesKey("pin_lock_anchor_elapsed_realtime")

        const val DEFAULT_PARENT_NAME = "Parent"

        /** Brute-force policy: lock after 5 consecutive failures, escalate. */
        const val MAX_ATTEMPTS_BEFORE_LOCK = LockoutPolicy.MAX_ATTEMPTS_BEFORE_LOCK
        const val BASE_LOCKOUT_MILLIS = LockoutPolicy.BASE_LOCKOUT_MILLIS
        const val MAX_LOCKOUT_MILLIS = LockoutPolicy.MAX_LOCKOUT_MILLIS
    }

    private val attemptMutex = Mutex()

    val displayName: Flow<String?> = context.authDataStore.data.map { it[KEY_DISPLAY_NAME] }

    /** True only when a caregiver-chosen PIN exists; the old shared PIN does not count. */
    suspend fun hasPin(): Boolean {
        val prefs = context.authDataStore.data.first()
        val stored = prefs[KEY_PIN_HASH] ?: return false
        val salt = prefs[KEY_PIN_SALT] ?: return false
        return !PinHasher.isSharedLegacyPin(stored, salt)
    }

    suspend fun requiresSetup(): Boolean = !hasPin()

    /**
     * Stores a caregiver-chosen PIN. Also clears any lockout, because choosing a credential is
     * itself proof of caregiver presence.
     */
    suspend fun setPin(pin: String, displayName: String) {
        require(PinHasher.isAcceptablePin(pin)) { "PIN must be ${PinHasher.PIN_LENGTH} digits" }
        val salt = context.authDataStore.data.first()[KEY_PIN_SALT] ?: PinHasher.createSalt()
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt) }
        context.authDataStore.edit { prefs ->
            prefs[KEY_PIN_SALT] = salt
            prefs[KEY_PIN_HASH] = hash
            prefs[KEY_DISPLAY_NAME] = displayName
            prefs.remove(KEY_FAILED_ATTEMPTS)
            prefs.remove(KEY_LOCKED_UNTIL)
            prefs.remove(KEY_LOCK_DURATION)
            prefs.remove(KEY_LOCK_ANCHOR)
        }
    }

    /**
     * Verifies [input]. Returns false when no caregiver PIN exists yet, so the shipped default can
     * never authenticate. A legacy (v1) hash is upgraded to v2 after the first successful match.
     */
    suspend fun verifyPin(input: String): Boolean {
        if (!PinHasher.isAcceptablePin(input)) return false
        val prefs = context.authDataStore.data.first()
        val stored = prefs[KEY_PIN_HASH] ?: return false
        val salt = prefs[KEY_PIN_SALT] ?: return false
        if (PinHasher.isSharedLegacyPin(stored, salt)) return false

        val matches = withContext(Dispatchers.Default) { PinHasher.verify(input, stored, salt) }
        if (matches && PinHasher.isLegacyHash(stored)) {
            val upgraded = withContext(Dispatchers.Default) { PinHasher.hash(input, salt) }
            context.authDataStore.edit { current ->
                // Only replace the exact credential that was verified.
                if (current[KEY_PIN_HASH] == stored) current[KEY_PIN_HASH] = upgraded
            }
        }
        return matches
    }

    /** Consecutive failed PIN attempts, persisted across process restarts. */
    suspend fun getFailedAttempts(): Int =
        context.authDataStore.data.first()[KEY_FAILED_ATTEMPTS] ?: 0

    /**
     * Epoch millis until which PIN entry is locked, 0 when not locked. Derived from the monotonic
     * anchor, so a wall-clock change cannot unlock early.
     */
    suspend fun getLockedUntilEpochMillis(): Long {
        val remaining = getLockRemainingMillis()
        return if (remaining <= 0L) 0L else System.currentTimeMillis() + remaining
    }

    suspend fun getLockRemainingMillis(): Long {
        val prefs = context.authDataStore.data.first()
        val until = prefs[KEY_LOCKED_UNTIL] ?: return 0L
        if (until <= 0L) return 0L
        val anchor = prefs[KEY_LOCK_ANCHOR] ?: 0L
        val duration = prefs[KEY_LOCK_DURATION] ?: 0L
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val remaining = LockoutPolicy.remainingMillis(
            anchorElapsedRealtime = anchor,
            durationMillis = duration,
            untilWallClock = until,
            nowWallClock = nowWall,
            nowElapsedRealtime = nowElapsed,
        )
        // The monotonic clock restarted, so the old anchor is meaningless. Re-anchor the
        // remaining lock to this boot; otherwise every read would look like a reboot and a
        // later ordinary read could compute an early expiry against the stale anchor.
        if (anchor > 0L && nowElapsed < anchor && remaining > 0L) {
            context.authDataStore.edit { edit ->
                if (edit[KEY_LOCK_ANCHOR] == anchor) {
                    edit[KEY_LOCK_ANCHOR] = nowElapsed
                    edit[KEY_LOCK_DURATION] = remaining
                    edit[KEY_LOCKED_UNTIL] = nowWall + remaining
                }
            }
        }
        return remaining
    }

    /**
     * Counts an attempt before the PIN is verified, so cancelling or killing the process during
     * PBKDF2 cannot leave a guess uncounted. Serialized with the other attempt writes.
     */
    suspend fun recordAttemptBeforeVerification(): Int = attemptMutex.withLock {
        val attempts = LockoutPolicy.nextAttempts(context.authDataStore.data.first()[KEY_FAILED_ATTEMPTS] ?: 0)
        context.authDataStore.edit { edit -> edit[KEY_FAILED_ATTEMPTS] = attempts }
        attempts
    }

    /**
     * Applies the lockout for an attempt already counted by [recordAttemptBeforeVerification].
     * Returns the epoch millis deadline, or 0 while still unlocked.
     */
    suspend fun applyLockoutForAttempt(
        attempts: Int,
        now: Long = System.currentTimeMillis(),
    ): Long = attemptMutex.withLock {
        val duration = LockoutPolicy.lockoutMillisFor(attempts)
        if (duration <= 0L) return@withLock 0L
        val lockedUntil = now + duration
        val anchor = SystemClock.elapsedRealtime()
        context.authDataStore.edit { edit ->
            edit[KEY_LOCKED_UNTIL] = lockedUntil
            edit[KEY_LOCK_DURATION] = duration
            edit[KEY_LOCK_ANCHOR] = anchor
        }
        System.currentTimeMillis() + getLockRemainingMillis()
    }

    /**
     * Records one failed attempt and applies the lockout policy. Serialized so two gates failing
     * concurrently cannot both read the same counter value. Returns the new lockout deadline
     * (epoch millis), or 0 if still unlocked.
     */
    suspend fun recordFailedAttempt(now: Long = System.currentTimeMillis()): Long = attemptMutex.withLock {
        val prefs = context.authDataStore.data.first()
        val attempts = LockoutPolicy.nextAttempts(prefs[KEY_FAILED_ATTEMPTS] ?: 0)
        val duration = LockoutPolicy.lockoutMillisFor(attempts)
        val lockedUntil = if (duration > 0L) now + duration else 0L
        val anchor = if (duration > 0L) SystemClock.elapsedRealtime() else 0L

        context.authDataStore.edit { edit ->
            edit[KEY_FAILED_ATTEMPTS] = attempts
            if (duration > 0L) {
                edit[KEY_LOCKED_UNTIL] = lockedUntil
                edit[KEY_LOCK_DURATION] = duration
                edit[KEY_LOCK_ANCHOR] = anchor
            }
        }

        if (duration <= 0L) 0L else System.currentTimeMillis() + getLockRemainingMillis()
    }

    /** Clears the failure counter and any active lockout (successful login). */
    suspend fun resetFailedAttempts() {
        context.authDataStore.edit { prefs ->
            prefs.remove(KEY_FAILED_ATTEMPTS)
            prefs.remove(KEY_LOCKED_UNTIL)
            prefs.remove(KEY_LOCK_DURATION)
            prefs.remove(KEY_LOCK_ANCHOR)
        }
    }

    /** Wipes every credential and counter. Used by instrumented tests and settings reset. */
    suspend fun clearAll() {
        context.authDataStore.edit { it.clear() }
    }
}
