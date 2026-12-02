package com.maxinesworld.featureauth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live, in-memory caregiver authorization.
 *
 * A successful PIN verification starts a short session; leaving the app (or the parent flow)
 * revokes it. Nothing about the session is persisted, so a restored route or a recreated process
 * has no authorization and must unlock again. The session is deliberately *not* a credential:
 * it grants parent surfaces only while it is live, and every privileged action checks it at the
 * moment it runs.
 */
@Singleton
class ParentSession @Inject constructor() {

    companion object {
        /** Ten minutes of parent work before the caregiver must unlock again. */
        const val DEFAULT_TTL_MILLIS = 10 * 60 * 1_000L
    }

    private val _expiresAtEpochMillis = MutableStateFlow(0L)
    val expiresAtEpochMillis: StateFlow<Long> = _expiresAtEpochMillis.asStateFlow()

    fun begin(
        nowEpochMillis: Long = System.currentTimeMillis(),
        ttlMillis: Long = DEFAULT_TTL_MILLIS,
    ) {
        _expiresAtEpochMillis.value = nowEpochMillis + ttlMillis.coerceAtLeast(0L)
    }

    fun revoke() {
        _expiresAtEpochMillis.value = 0L
    }

    /** Live check — call this immediately before a privileged action, not only at entry. */
    fun isAuthorized(nowEpochMillis: Long = System.currentTimeMillis()): Boolean =
        _expiresAtEpochMillis.value > nowEpochMillis
}
