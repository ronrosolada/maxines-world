package com.maxinesworld.featureauth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.ChildProfileEntity
import com.maxinesworld.coredatabase.ParentAccountDao
import com.maxinesworld.coredatabase.ParentAccountEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = true,
    val hasPin: Boolean = false,
    val displayName: String = "",
    val pinInput: String = "",
    /** Second entry during first-run setup; the PIN is only stored when both entries match. */
    val pinConfirmInput: String = "",
    val setupConfirming: Boolean = false,
    val pinError: String? = null,
    val isAuthenticated: Boolean = false,
    val childProfiles: List<ChildProfileEntity> = emptyList(),
    val selectedChildId: String? = null,
    val showCreateProfile: Boolean = false,
    val newChildName: String = "",
    val childNameError: String? = null,
    val currentScreen: AuthScreen = AuthScreen.LOADING,
    /** Consecutive failed PIN attempts (survives process restarts). */
    val failedAttempts: Int = 0,
    /** Epoch millis until PIN entry unlocks; 0 when not locked. */
    val lockedUntilEpochMillis: Long = 0L,
    /** Live whole seconds remaining in the current lockout. */
    val lockRemainingSeconds: Int = 0,
)

enum class AuthScreen {
    LOADING, PIN_SETUP, PIN_LOGIN, CHILD_SELECT, CREATE_PROFILE
}

/**
 * Landing screen for a resolved account. A shipped default PIN or no credential at all wins:
 * the caregiver must choose one before any parent surface opens (M-AUTH1).
 */
internal fun initialScreen(requiresSetup: Boolean, hasChildren: Boolean): AuthScreen = when {
    requiresSetup -> AuthScreen.PIN_SETUP
    !hasChildren -> AuthScreen.CREATE_PROFILE
    else -> AuthScreen.PIN_LOGIN
}

@HiltViewModel
class ParentAuthViewModel @Inject constructor(
    private val authManager: ParentAuthManager,
    private val parentAccountDao: ParentAccountDao,
    private val childProfileDao: ChildProfileDao
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()
    private var lockCountdownJob: Job? = null

    init {
        viewModelScope.launch {
            var parent = parentAccountDao.getParent()
            if (parent == null) {
                val name = authManager.displayName.first()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { ParentAuthManager.DEFAULT_PARENT_NAME }
                parent = ParentAccountEntity(
                    id = "parent",
                    displayName = name,
                    pinHash = "", // DataStore is the single PIN source.
                )
                parentAccountDao.upsert(parent)
            }
            val parentName = parent.displayName
            val children = childProfileDao.getByParent(parent.id)
            val requiresSetup = authManager.requiresSetup()

            val lockedUntil = authManager.getLockedUntilEpochMillis()
            if (lockedUntil > System.currentTimeMillis()) {
                _state.update {
                    it.copy(
                        lockedUntilEpochMillis = lockedUntil,
                        lockRemainingSeconds = lockRemainingSeconds(lockedUntil, System.currentTimeMillis()),
                    )
                }
                startLockCountdown(lockedUntil)
            }

            _state.update {
                it.copy(
                    isLoading = false,
                    hasPin = !requiresSetup,
                    displayName = parentName,
                    childProfiles = children,
                    currentScreen = initialScreen(requiresSetup, children.isNotEmpty()),
                )
            }
            // Later display-name changes must not re-decide the screen or overwrite children:
            // onCreateChild appends to childProfiles, and a stale snapshot here would send the
            // caregiver back to PIN_LOGIN (M-AUTH1).
            authManager.displayName.collect { name ->
                _state.update { it.copy(displayName = name ?: parentName) }
            }
        }
    }

    fun onPinDigit(digit: String) {
        if (_state.value.lockRemainingSeconds > 0) return
        if (_state.value.currentScreen == AuthScreen.PIN_SETUP) {
            _state.update { state ->
                if (state.setupConfirming) {
                    state.copy(pinConfirmInput = (state.pinConfirmInput + digit).take(PinHasher.PIN_LENGTH), pinError = null)
                } else {
                    state.copy(pinInput = (state.pinInput + digit).take(PinHasher.PIN_LENGTH), pinError = null)
                }
            }
            maybeAdvanceSetup()
            return
        }
        _state.update {
            it.copy(pinInput = (it.pinInput + digit).take(PinHasher.PIN_LENGTH), pinError = null)
        }
        // Auto-verify only during PIN login, never during setup.
        if (_state.value.pinInput.length == PinHasher.PIN_LENGTH &&
            _state.value.currentScreen == AuthScreen.PIN_LOGIN
        ) {
            verifyPin()
        }
    }

    fun onPinDelete() {
        if (_state.value.lockRemainingSeconds > 0) return
        _state.update { state ->
            if (state.currentScreen == AuthScreen.PIN_SETUP && state.setupConfirming) {
                state.copy(pinConfirmInput = state.pinConfirmInput.dropLast(1), pinError = null)
            } else {
                state.copy(pinInput = state.pinInput.dropLast(1), pinError = null)
            }
        }
    }

    private fun maybeAdvanceSetup() {
        val state = _state.value
        when {
            !state.setupConfirming && state.pinInput.length == PinHasher.PIN_LENGTH ->
                _state.update { it.copy(setupConfirming = true, pinConfirmInput = "", pinError = null) }

            state.setupConfirming && state.pinConfirmInput.length == PinHasher.PIN_LENGTH ->
                onSetupPin()
        }
    }

    /** Abandons a mistyped first entry without leaving setup. */
    fun onRestartSetup() {
        _state.update {
            it.copy(pinInput = "", pinConfirmInput = "", setupConfirming = false, pinError = null)
        }
    }

    private var verificationInFlight = false

    private fun verifyPin() {
        if (verificationInFlight) return
        verificationInFlight = true
        viewModelScope.launch {
            try {
                if (authManager.requiresSetup()) {
                    _state.update {
                        it.copy(
                            hasPin = false,
                            pinInput = "",
                            pinError = null,
                            currentScreen = AuthScreen.PIN_SETUP,
                        )
                    }
                    return@launch
                }
                val input = _state.value.pinInput
                val now = System.currentTimeMillis()
                val lockedUntil = authManager.getLockedUntilEpochMillis()

                if (lockedUntil > now) {
                    // Lockout still active: reject even a correct PIN.
                    _state.update {
                        it.copy(
                            pinInput = "",
                            lockedUntilEpochMillis = lockedUntil,
                            lockRemainingSeconds = lockRemainingSeconds(lockedUntil, now),
                            pinError = "Too many attempts."
                        )
                    }
                    startLockCountdown(lockedUntil)
                    return@launch
                }

                // Count first: a cancelled or killed verification still consumed a guess.
                val attempts = authManager.recordAttemptBeforeVerification()
                if (authManager.verifyPin(input)) {
                    authManager.resetFailedAttempts()
                    _state.update { it.copy(failedAttempts = 0, lockedUntilEpochMillis = 0L) }
                    onAuthenticated()
                } else {
                    val newLockedUntil = authManager.applyLockoutForAttempt(attempts, now)
                    _state.update {
                        if (newLockedUntil > 0) {
                            it.copy(
                                pinInput = "",
                                failedAttempts = attempts,
                                lockedUntilEpochMillis = newLockedUntil,
                                lockRemainingSeconds = lockRemainingSeconds(newLockedUntil, now),
                                pinError = "Too many attempts."
                            )
                        } else {
                            val left = ParentAuthManager.MAX_ATTEMPTS_BEFORE_LOCK - attempts
                            it.copy(
                                pinInput = "",
                                failedAttempts = attempts,
                                pinError = "Incorrect PIN. $left attempt${if (left == 1) "" else "s"} left."
                            )
                        }
                    }
                    if (newLockedUntil > 0) startLockCountdown(newLockedUntil)
                }
            } finally {
                verificationInFlight = false
            }
        }
    }

    private fun startLockCountdown(lockedUntilEpochMillis: Long) {
        lockCountdownJob?.cancel()
        _state.update {
            it.copy(
                lockedUntilEpochMillis = lockedUntilEpochMillis,
                lockRemainingSeconds = lockRemainingSeconds(lockedUntilEpochMillis, System.currentTimeMillis()),
            )
        }
        lockCountdownJob = viewModelScope.launch {
            while (isActive) {
                val remaining = lockRemainingSeconds(
                    lockedUntilEpochMillis,
                    System.currentTimeMillis(),
                )
                if (remaining == 0) {
                    _state.update {
                        it.copy(
                            lockedUntilEpochMillis = 0L,
                            lockRemainingSeconds = 0,
                            pinError = null,
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        lockedUntilEpochMillis = lockedUntilEpochMillis,
                        lockRemainingSeconds = remaining,
                    )
                }
                delay(500)
            }
        }
    }

    override fun onCleared() {
        lockCountdownJob?.cancel()
        super.onCleared()
    }

    /**
     * Stores the first-run PIN once both entries match. This is the only path that creates a
     * credential: there is no default to fall back to and no recovery that grants access.
     */
    fun onSetupPin() {
        viewModelScope.launch {
            val state = _state.value
            if (!PinHasher.isAcceptablePin(state.pinInput)) {
                _state.update { it.copy(pinError = "PIN must be exactly ${PinHasher.PIN_LENGTH} digits") }
                return@launch
            }
            if (state.pinConfirmInput != state.pinInput) {
                _state.update {
                    it.copy(
                        pinConfirmInput = "",
                        pinError = "Those PINs don't match. Try again."
                    )
                }
                return@launch
            }
            // A stale setup screen must never overwrite an existing credential.
            if (authManager.hasPin()) {
                _state.update {
                    it.copy(
                        hasPin = true,
                        pinInput = "",
                        pinConfirmInput = "",
                        setupConfirming = false,
                        pinError = null,
                        currentScreen = AuthScreen.PIN_LOGIN,
                    )
                }
                return@launch
            }

            val name = state.displayName.trim().ifBlank { ParentAuthManager.DEFAULT_PARENT_NAME }
            authManager.setPin(state.pinInput, name)

            // Single-row invariant (audit F1, 2026-08-06): a fresh UUID here
            // could INSERT a second parent row while DataStore was temporarily
            // empty, leaving child data bound to the old row. Reuse the
            // existing row's id when present (REPLACE upserts it), otherwise
            // the constant "parent" id makes REPLACE a true single-row upsert.
            val existing = parentAccountDao.getParent()
            val parent = ParentAccountEntity(
                id = existing?.id ?: "parent",
                displayName = name,
                pinHash = "" // no longer stored in Room — DataStore is the single source
            )
            parentAccountDao.upsert(parent)
            val children = childProfileDao.getByParent(parent.id)
            _state.update {
                it.copy(
                    hasPin = true,
                    displayName = name,
                    pinInput = "",
                    pinConfirmInput = "",
                    setupConfirming = false,
                    pinError = null,
                    childProfiles = children,
                    currentScreen = if (children.isEmpty()) AuthScreen.CREATE_PROFILE else AuthScreen.CHILD_SELECT
                )
            }
        }
    }

    fun onAuthenticated() {
        viewModelScope.launch {
            val parent = parentAccountDao.getParent()
            val children = parent?.let { childProfileDao.getByParent(it.id) } ?: emptyList()
            _state.update {
                it.copy(
                    isAuthenticated = true,
                    childProfiles = children,
                    pinInput = "",
                    pinError = null,
                    currentScreen = if (children.isEmpty()) AuthScreen.CREATE_PROFILE
                    else AuthScreen.CHILD_SELECT
                )
            }
        }
    }

    fun onCreateChild(name: String) {
        viewModelScope.launch {
            // No silent "Maxine" fallback — an empty name is an error, not a
            // license to create a ghost profile named after the developer's
            // daughter. (Adversarial UX review #27.)
            if (name.isBlank()) {
                _state.update { it.copy(childNameError = "Please type your child's name first.") }
                return@launch
            }
            val parent = parentAccountDao.getParent() ?: return@launch
            val child = ChildProfileEntity(
                id = UUID.randomUUID().toString(),
                parentId = parent.id,
                name = name.trim()
            )
            childProfileDao.upsert(child)
            _state.update {
                it.copy(
                    childProfiles = it.childProfiles + child,
                    selectedChildId = child.id,
                    showCreateProfile = false,
                    newChildName = "",
                    childNameError = null,
                    currentScreen = AuthScreen.CHILD_SELECT
                )
            }
        }
    }

    fun onSelectChild(childId: String) {
        _state.update { it.copy(selectedChildId = childId) }
    }

    fun onUpdateName(name: String) {
        _state.update { it.copy(displayName = name) }
    }

    fun onUpdateNewChildName(name: String) {
        _state.update { it.copy(newChildName = name) }
    }

    fun onShowCreateProfile() {
        _state.update {
            it.copy(
                showCreateProfile = true,
                childNameError = null,
                currentScreen = AuthScreen.CREATE_PROFILE
            )
        }
    }

    fun onHideCreateProfile() {
        _state.update {
            it.copy(
                showCreateProfile = false,
                childNameError = null,
                newChildName = "",
                // Return to the picker when profiles exist; otherwise fall
                // back to the parent gate (fresh install has no picker yet).
                currentScreen = if (it.childProfiles.isNotEmpty()) AuthScreen.CHILD_SELECT
                else AuthScreen.PIN_LOGIN
            )
        }
    }
}

internal fun lockRemainingSeconds(lockedUntilEpochMillis: Long, nowEpochMillis: Long): Int =
    if (lockedUntilEpochMillis <= nowEpochMillis) {
        0
    } else {
        ((lockedUntilEpochMillis - nowEpochMillis) / 1_000L + 1L).toInt()
    }
