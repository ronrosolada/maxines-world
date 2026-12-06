package com.maxinesworld.featureauth

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.verticalScroll
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.isWide
import com.maxinesworld.coredesignsystem.windowProfileForWidth
import com.maxinesworld.coredesignsystem.theme.*

/**
 * Test hooks only: stable identifiers for the instrumented layout tests.
 * They carry no behaviour and no semantics; drawing is unchanged.
 */
internal object AuthScreenTestTags {
    const val CreateChildCard = "auth_create_child_card"
    const val CreateChildIconTile = "auth_create_child_icon_tile"
}

@Composable
fun ParentAuthScreen(
    onChildSelected: (String) -> Unit,
    viewModel: ParentAuthViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    BackHandler(enabled = state.currentScreen == AuthScreen.PIN_SETUP || state.currentScreen == AuthScreen.CREATE_PROFILE) {
        if (state.currentScreen == AuthScreen.CREATE_PROFILE && state.childProfiles.isNotEmpty()) {
            viewModel.onHideCreateProfile()
        } else {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    val playroomBackdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(playroomBackdrop)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        when (state.currentScreen) {
            AuthScreen.LOADING -> LoadingScreen()
            AuthScreen.PIN_SETUP -> PinSetupScreen(state, viewModel)
            AuthScreen.PIN_LOGIN -> PinLoginScreen(state, viewModel)
            AuthScreen.CHILD_SELECT -> ChildSelectScreen(state, viewModel, onChildSelected)
            AuthScreen.CREATE_PROFILE -> CreateChildScreen(state, viewModel)
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        PlayLoadingPanel()
    }
}

@Composable
internal fun PinSetupScreen(state: AuthUiState, viewModel: ParentAuthViewModel) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    PinSetupContent(
        state = state,
        onUpdateName = viewModel::onUpdateName,
        onPinDigit = viewModel::onPinDigit,
        onPinDelete = viewModel::onPinDelete,
        onRestartSetup = viewModel::onRestartSetup,
        onPinPadInteraction = {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PinSetupContent(
    state: AuthUiState,
    onUpdateName: (String) -> Unit,
    onPinDigit: (String) -> Unit,
    onPinDelete: () -> Unit,
    onRestartSetup: () -> Unit,
    onPinPadInteraction: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val scrollState = rememberScrollState()
    val deleteRequester = remember { BringIntoViewRequester() }

    // When the name field opens the keyboard, Compose keeps focus on that field
    // and the scroll position near the top. The keypad's last row is then under
    // the IME. Bring the bottom control into the reduced viewport so the 0 key,
    // Delete, and the fixed Set PIN action remain reachable together.
    LaunchedEffect(imeVisible) {
        if (imeVisible) deleteRequester.bringIntoView()
    }

    // Apply IME insets to the whole screen, not only the footer. When the
    // name field opens the software keyboard, the scrollable content and the
    // action footer must share the reduced viewport; padding only the footer
    // can push that footer below the IME on large tablet layouts.
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroCard(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (imeVisible) Arrangement.Top else Arrangement.Center,
            ) {
                IconTile(
                    background = PlayroomColors.TealTile,
                    tint = VillageTeal,
                    icon = Icons.Default.Fingerprint,
                    contentDescription = null,
                    size = 48.dp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Welcome to Maxine's World!",
                    style = PlayType.CardTitle,
                    color = Ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Set up a PIN to keep the parent area secure.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))

                if (!state.setupConfirming) {
                    OutlinedTextField(
                        value = state.displayName,
                        onValueChange = onUpdateName,
                        label = { Text("Parent or guardian name (optional)", style = PlayType.BodyS) },
                        leadingIcon = { Icon(Icons.Default.Person, "Name") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                        }),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                Text(
                    if (state.setupConfirming) "Re-enter your PIN" else "Choose a 6-digit PIN",
                    style = PlayType.Label,
                    color = Ink,
                )
                Spacer(Modifier.height(8.dp))
                PinDots(
                    length = if (state.setupConfirming) state.pinConfirmInput.length
                    else state.pinInput.length
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.setupConfirming) "${state.pinConfirmInput.length} of 6 digits re-entered"
                    else "${state.pinInput.length} of 6 digits",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                )
                Spacer(Modifier.height(10.dp))

                PinPad(
                    onInteraction = onPinPadInteraction,
                ) { digit -> onPinDigit(digit) }
                Spacer(Modifier.height(12.dp))

                // Delete/backspace — a mis-tapped digit must be correctable without
                // restarting the app (adversarial UX review #31).
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlaySecondaryButton(
                        text = "Delete",
                        onClick = onPinDelete,
                        enabled = if (state.setupConfirming) state.pinConfirmInput.isNotEmpty()
                        else state.pinInput.isNotEmpty(),
                        modifier = Modifier.bringIntoViewRequester(deleteRequester),
                    )
                    if (state.setupConfirming) {
                        PlaySecondaryButton(
                            text = "Start over",
                            onClick = onRestartSetup,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.pinError?.let {
                Text(it, color = ReviewText, style = PlayType.LabelS)
                Spacer(Modifier.height(8.dp))
            }

            // No recovery challenge and no default PIN: the PIN is created here, by the
            // caregiver, and cannot be bypassed from inside the app.
            Text(
                "If you forget this PIN, the only reset is clearing this app's data in Android settings.",
                style = PlayType.BodyS,
                color = Ink,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PinLoginScreen(state: AuthUiState, viewModel: ParentAuthViewModel) {
    val locked = state.lockRemainingSeconds > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        HeroCard(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            contentPadding = PaddingValues(28.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconTile(
                    background = PlayroomColors.TealTile,
                    tint = VillageTeal,
                    icon = Icons.Default.Lock,
                    contentDescription = "Parent access",
                    size = 56.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Parent Access",
                    style = PlayType.CardTitle,
                    color = Ink,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Enter your PIN to continue",
                    style = PlayType.Body,
                    color = PlayroomColors.Muted,
                )
                Spacer(Modifier.height(24.dp))

                PinDots(length = state.pinInput.length)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${state.pinInput.length} of 6 digits",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                )
                Spacer(Modifier.height(20.dp))

                PinPad(enabled = !locked) { digit -> viewModel.onPinDigit(digit) }
                Spacer(Modifier.height(12.dp))

                // Delete button
                PlaySecondaryButton(
                    text = "Delete",
                    onClick = viewModel::onPinDelete,
                    enabled = !locked && state.pinInput.isNotEmpty(),
                )

                if (locked) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Cream,
                        border = androidx.compose.foundation.BorderStroke(2.dp, SunshineGold),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                "Kusang magbubukas pagkatapos ng ${state.lockRemainingSeconds} segundo.",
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

                Spacer(Modifier.height(16.dp))

                // No recovery challenge and no default PIN: nothing in the app can hand the parent
                // area back to someone who does not know this PIN.
                Text(
                    "Forgotten PIN? Clearing this app's data in Android settings is the only reset.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ChildSelectScreen(
    state: AuthUiState,
    viewModel: ParentAuthViewModel,
    onChildSelected: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Who's learning today?",
                style = PlayType.Display,
                color = Ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            state.childProfiles.forEach { child ->
                WhiteCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clickable(role = Role.Button) { onChildSelected(child.id) },
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(
                            background = PlayroomColors.TealTile,
                            tint = VillageTeal,
                            icon = Icons.Default.Person,
                            contentDescription = null,
                            size = 56.dp,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(child.name, style = PlayType.CardTitleS, color = Ink)
                            Text(
                                "Grade ${child.grade}",
                                style = PlayType.BodyS,
                                color = PlayroomColors.Muted,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            PlaySecondaryButton(
                text = "+ Add another child",
                onClick = viewModel::onShowCreateProfile,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CreateChildScreen(state: AuthUiState, viewModel: ParentAuthViewModel) {
    CreateChildContent(
        state = state,
        onUpdateNewChildName = viewModel::onUpdateNewChildName,
        onCreateChild = { viewModel.onCreateChild(state.newChildName) },
    )
}

/**
 * Stateless create-child form, so layout tests can render it without a ViewModel
 * (same split as [PinSetupScreen]/[PinSetupContent]).
 */
@Composable
internal fun CreateChildContent(
    state: AuthUiState,
    onUpdateNewChildName: (String) -> Unit,
    onCreateChild: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isWide = windowProfileForWidth(LocalConfiguration.current.screenWidthDp.dp).isWide
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        HeroCard(
            modifier = Modifier
                .widthIn(max = if (isWide) 640.dp else 520.dp)
                .fillMaxWidth()
                .testTag(AuthScreenTestTags.CreateChildCard),
            contentPadding = PaddingValues(28.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconTile(
                    background = PlayroomColors.TealTile,
                    tint = VillageTeal,
                    icon = Icons.Default.Person,
                    contentDescription = null,
                    modifier = Modifier.testTag(AuthScreenTestTags.CreateChildIconTile),
                    size = 56.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Create Child Profile",
                    style = PlayType.CardTitle,
                    color = Ink,
                )
                Spacer(Modifier.height(24.dp))

                OutlinedTextField(
                    value = state.newChildName,
                    onValueChange = onUpdateNewChildName,
                    label = { Text("Child's name (required)", style = PlayType.BodyS) },
                    placeholder = { Text("Type your child's name", style = PlayType.Body) },
                    isError = state.childNameError != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    state.childNameError ?: "Your child's name — then we can begin!",
                    color = if (state.childNameError != null) ReviewText else PlayroomColors.Muted,
                    style = PlayType.BodyS,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(24.dp))

                PlayPrimaryButton(
                    text = "Start Learning!",
                    onClick = onCreateChild,
                    enabled = state.newChildName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun PinDots(length: Int, maxLength: Int = 6) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics {
            contentDescription = "$length of $maxLength digits entered"
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        repeat(maxLength) { index ->
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (index < length) VillageTeal
                        else PlayroomColors.Track
                    )
                    .then(
                        if (index >= length) {
                            Modifier.border(1.dp, VillageTeal.copy(alpha = 0.4f), CircleShape)
                        } else {
                            Modifier
                        }
                    )
            )
        }
    }
}

@Composable
fun PinPad(
    enabled: Boolean = true,
    onInteraction: () -> Unit = {},
    buttonSize: Dp = 72.dp,
    onDigit: (String) -> Unit,
) {
    val digits = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "")
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        digits.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { digit ->
                    if (digit.isEmpty()) {
                        Spacer(Modifier.size(buttonSize))
                    } else {
                        Box(
                            Modifier
                                .size(buttonSize)
                                .clip(CircleShape)
                                .background(PlayroomColors.TealTint)
                                .clickable(enabled = enabled, role = Role.Button) {
                                    onInteraction()
                                    onDigit(digit)
                                }
                                .semantics {
                                    contentDescription = "Digit $digit"
                                    role = Role.Button
                                    if (!enabled) disabled()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                digit,
                                style = PlayType.CardTitle.copy(fontSize = 28.sp),
                                color = VillageTeal,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
