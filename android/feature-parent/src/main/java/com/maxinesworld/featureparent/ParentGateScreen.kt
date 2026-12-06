package com.maxinesworld.featureparent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxinesworld.coredesignsystem.windowProfileFor
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import com.maxinesworld.featureauth.PinDots
import com.maxinesworld.featureauth.PinPad
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import javax.inject.Inject
import androidx.lifecycle.compose.collectAsStateWithLifecycle

data class ParentGateState(
    val pinInput: String = "",
    val pinError: String? = null,
    val isAuthenticated: Boolean = false,
    val attempts: Int = 0,
    /** Epoch millis until PIN entry unlocks; 0 when not locked. */
    val lockedUntilEpochMillis: Long = 0L,
    /** Live whole seconds remaining in the current lockout. */
    val lockRemainingSeconds: Int = 0,
    /**
     * One-shot success signal. [System.nanoTime] on every verified PIN, reset to 0
     * by [ParentGateViewModel.consumeSuccess] once the caller has acted on it, so
     * a recomposition or a restored state cannot deliver the same success twice.
     */
    val successToken: Long = 0L,
)

@HiltViewModel
class ParentGateViewModel @Inject constructor(
    private val authManager: ParentAuthManager,
    private val parentSession: ParentSession
) : androidx.lifecycle.ViewModel() {

    private val _state = MutableStateFlow(ParentGateState())
    val state: StateFlow<ParentGateState> = _state.asStateFlow()
    private var lockCountdownJob: Job? = null

    /**
     * Whether a verified PIN should also open the parent dashboard session.
     * The journal export gate sets this to false: its PIN authorises one export,
     * never the parent area.
     */
    var startsParentSession: Boolean = true

    init {
        viewModelScope.launch {
            val lockedUntil = authManager.getLockedUntilEpochMillis()
            if (lockedUntil > System.currentTimeMillis()) {
                startLockCountdown(lockedUntil)
            }
        }
    }

    fun onPinDigit(digit: String) {
        if (isLockedNow() || _state.value.lockRemainingSeconds > 0) return
        _state.update {
            val newInput = (it.pinInput + digit).take(6)
            it.copy(pinInput = newInput, pinError = null)
        }
        if (_state.value.pinInput.length == 6) verifyPin()
    }

    fun onPinDelete() {
        if (isLockedNow() || _state.value.lockRemainingSeconds > 0) return
        _state.update { it.copy(pinInput = it.pinInput.dropLast(1), pinError = null) }
    }

    private fun isLockedNow(): Boolean {
        val lockedUntil = _state.value.lockedUntilEpochMillis
        return lockedUntil > System.currentTimeMillis()
    }

    private var verificationInFlight = false

    private fun verifyPin() {
        if (verificationInFlight) return
        verificationInFlight = true
        viewModelScope.launch {
            try {
                val input = _state.value.pinInput
                val now = System.currentTimeMillis()

                // A fresh or migrated install has no caregiver PIN yet: the gate cannot open.
                if (authManager.requiresSetup()) {
                    _state.update {
                        it.copy(pinInput = "", pinError = "Set up a parent PIN in the app first.")
                    }
                    return@launch
                }

                // Persisted lockout from a previous session must still apply.
                val persistedLockedUntil = authManager.getLockedUntilEpochMillis()
                if (persistedLockedUntil > now) {
                    _state.update {
                        it.copy(
                            pinInput = "",
                            lockedUntilEpochMillis = persistedLockedUntil,
                            lockRemainingSeconds = parentGateRemainingSeconds(persistedLockedUntil, now),
                            pinError = "Too many attempts."
                        )
                    }
                    startLockCountdown(persistedLockedUntil)
                    return@launch
                }

                // Count first: a cancelled or killed verification still consumed a guess.
                val attempts = authManager.recordAttemptBeforeVerification()
                if (authManager.verifyPin(input)) {
                    authManager.resetFailedAttempts()
                    if (startsParentSession) parentSession.begin()
                    _state.update {
                        it.copy(
                            isAuthenticated = true,
                            successToken = System.nanoTime(),
                            pinInput = "",
                            pinError = null,
                            lockedUntilEpochMillis = 0L,
                            lockRemainingSeconds = 0,
                        )
                    }
                } else {
                    val newLockedUntil = authManager.applyLockoutForAttempt(attempts, now)
                    _state.update {
                        if (newLockedUntil > 0) {
                            it.copy(
                                pinInput = "",
                                attempts = attempts,
                                lockedUntilEpochMillis = newLockedUntil,
                                lockRemainingSeconds = parentGateRemainingSeconds(newLockedUntil, now),
                                pinError = "Too many attempts."
                            )
                        } else {
                            val left = ParentAuthManager.MAX_ATTEMPTS_BEFORE_LOCK - attempts
                            it.copy(
                                pinInput = "",
                                attempts = attempts,
                                lockedUntilEpochMillis = 0L,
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

    /** Called by the screen after acting on [ParentGateState.successToken]. */
    fun consumeSuccess() {
        _state.update { it.copy(successToken = 0L) }
    }

    private fun startLockCountdown(lockedUntilEpochMillis: Long) {
        lockCountdownJob?.cancel()
        _state.update {
            it.copy(
                lockedUntilEpochMillis = lockedUntilEpochMillis,
                lockRemainingSeconds = parentGateRemainingSeconds(
                    lockedUntilEpochMillis,
                    System.currentTimeMillis(),
                ),
            )
        }
        lockCountdownJob = viewModelScope.launch {
            while (isActive) {
                val remaining = parentGateRemainingSeconds(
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
}

internal fun parentGateRemainingSeconds(lockedUntilEpochMillis: Long, nowEpochMillis: Long): Int =
    if (lockedUntilEpochMillis <= nowEpochMillis) {
        0
    } else {
        ((lockedUntilEpochMillis - nowEpochMillis) / 1_000L + 1L).toInt()
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentGateScreen(
    onAuthenticated: () -> Unit,
    onBack: () -> Unit,
    /** True for the parent-area gates; false when the PIN only authorises one action. */
    startsParentSession: Boolean = true,
    viewModel: ParentGateViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locked = state.lockRemainingSeconds > 0

    LaunchedEffect(startsParentSession) {
        viewModel.startsParentSession = startsParentSession
    }
    LaunchedEffect(state.successToken) {
        if (state.successToken != 0L) {
            // Consume before invoking: a throwing or navigating callback must not
            // leave the token armed for the next composition.
            viewModel.consumeSuccess()
            onAuthenticated()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // L04: a wide window, or a short one at least 600 dp across, gets the two-column card.
    val window = windowProfileFor(maxWidth, maxHeight)
    val splitCard = window.isWide || (window.width >= 600.dp && window.isCompactHeight)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Cream)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 24.dp),
    ) {
        PlayTopBar(
            title = "Parent Access",
            eyebrow = "Caregiver",
            onBack = onBack,
            backContentDescription = "Back",
            backBackground = White,
        )
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (splitCard) {
                // L04: two columns so all ten digits, Delete and the banner fit a landscape window.
                HeroCard(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ParentPinIcon(size = 48.dp)
                                ParentPinTitle()
                            }
                            Spacer(Modifier.height(10.dp))
                            PinDots(length = state.pinInput.length)
                            ParentGateStatus(state = state, locked = locked)
                            Spacer(Modifier.height(10.dp))
                            ParentPinResetNote()
                        }
                        // Delete sits beside the keypad, level with 0: a fifth row would not
                        // fit a 411 dp window.
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            PinPad(enabled = !locked, buttonSize = 56.dp) { digit -> viewModel.onPinDigit(digit) }
                            PlaySecondaryButton(
                                text = "Delete",
                                onClick = viewModel::onPinDelete,
                                enabled = !locked && state.pinInput.isNotEmpty(),
                                // PinPad ends every row with an 8 dp gap.
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                }
            } else {
                HeroCard(
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ParentPinIcon(size = 56.dp)
                        Spacer(Modifier.height(12.dp))
                        ParentPinTitle()
                        Spacer(Modifier.height(12.dp))

                        PinDots(length = state.pinInput.length)
                        Spacer(Modifier.height(10.dp))

                        PinPad(enabled = !locked, buttonSize = 60.dp) { digit -> viewModel.onPinDigit(digit) }
                        Spacer(Modifier.height(8.dp))

                        PlaySecondaryButton(
                            text = "Delete",
                            onClick = viewModel::onPinDelete,
                            enabled = !locked && state.pinInput.isNotEmpty(),
                        )

                        ParentGateStatus(state = state, locked = locked)

                        Spacer(Modifier.height(10.dp))

                        ParentPinResetNote()
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ParentPinIcon(size: Dp) {
    IconTile(
        background = PlayroomColors.TealTile,
        tint = VillageTeal,
        icon = Icons.Default.Lock,
        contentDescription = "Parent PIN",
        size = size,
    )
}

@Composable
private fun ParentPinTitle() {
    Text(
        "Enter Parent PIN",
        style = PlayType.CardTitle,
        color = Ink,
        textAlign = TextAlign.Center,
    )
}

/** Lockout banner, or the last PIN error; leads with its own spacer when shown. */
@Composable
private fun ParentGateStatus(state: ParentGateState, locked: Boolean) {
    if (locked) {
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Cream,
            border = androidx.compose.foundation.BorderStroke(2.dp, SunshineGold),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Please take a short pause (${state.lockRemainingSeconds}s)",
                    style = PlayType.Label,
                    color = Ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Too many attempts. Keypad will unlock automatically in ${state.lockRemainingSeconds} seconds.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Masyadong maraming pagsubok. Kusang magbubukas ang keypad pagkatapos ng ${state.lockRemainingSeconds} segundo.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    } else state.pinError?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, color = ReviewText, style = PlayType.LabelS)
    }
}

@Composable
private fun ParentPinResetNote() {
    // No recovery challenge and no default PIN: clearing the app's data in
    // Android settings is the only reset.
    Text(
        "Forgotten PIN? Clearing this app's data in Android settings is the only reset.",
        style = PlayType.BodyS,
        color = PlayroomColors.Muted,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}
