package com.maxinesworld.app

import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.test.core.app.ApplicationProvider
import com.maxinesworld.app.di.StartupCheckEntryPoint
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import com.maxinesworld.featureparent.ParentGateScreen
import com.maxinesworld.featurerangerjournal.RangerJournalScreen
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/**
 * WP5 — the journal export PIN is an action token, not a parent login.
 *
 * Selection needs no PIN; the final Share asks the caregiver; a correct PIN
 * authorises exactly one export without opening the parent session, and a
 * freshly re-keyed gate never reuses an old success.
 */
class RangerJournalSessionGateTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val entryPoint by lazy {
        EntryPointAccessors.fromApplication(
            ApplicationProvider.getApplicationContext(),
            StartupCheckEntryPoint::class.java,
        )
    }

    @Test
    fun childExportSelectionNeedsNoPin() {
        var gateRequests = 0
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RangerJournalScreen(
                    childId = "child_maxine",
                    onBack = {},
                    onTakePhoto = {},
                    isExportAuthorized = { false },
                    onRequestExportAuthorization = { gateRequests++ },
                )
            }
        }

        composeRule.onNodeWithText("Share journal").assertIsDisplayed().performClick()

        // Selection is child work. The caregiver is only asked at dispatch time.
        assertEquals(0, gateRequests)
        composeRule.onNodeWithText("Select the photos to share").assertIsDisplayed()
    }

    @Test
    fun liveSessionEntersSelectionWithoutAGate() {
        var gateRequests = 0
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RangerJournalScreen(
                    childId = "child_maxine",
                    onBack = {},
                    onTakePhoto = {},
                    isExportAuthorized = { true },
                    onRequestExportAuthorization = { gateRequests++ },
                )
            }
        }

        composeRule.onNodeWithText("Share journal").performClick()

        assertEquals(0, gateRequests)
        composeRule.onNodeWithText("Select the photos to share").assertIsDisplayed()
    }

    @Test
    fun exportPinDoesNotStartParentSession() = runBlocking {
        val authManager: ParentAuthManager = entryPoint.authManager()
        val parentSession: ParentSession = entryPoint.parentSession()
        authManager.clearAll()
        authManager.setPin("123456", "Ron")
        parentSession.revoke()

        val authenticated = java.util.concurrent.atomic.AtomicInteger(0)
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                ParentGateScreen(
                    startsParentSession = false,
                    onAuthenticated = { authenticated.incrementAndGet() },
                    onBack = {},
                    viewModel = hiltViewModel(key = "journal-export-1"),
                )
            }
        }

        enterPin("123456")

        composeRule.waitUntil(timeoutMillis = 5_000) { authenticated.get() == 1 }
        assertFalse("a journal export PIN must not open the parent area", parentSession.isAuthorized())
        assertEquals(1, authenticated.get())
    }

    @Test
    fun reopenedGateDoesNotReuseOldSuccess() = runBlocking {
        val authManager: ParentAuthManager = entryPoint.authManager()
        val parentSession: ParentSession = entryPoint.parentSession()
        authManager.clearAll()
        authManager.setPin("123456", "Ron")
        parentSession.revoke()

        val authenticated = java.util.concurrent.atomic.AtomicInteger(0)
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                var gateKey by remember { mutableIntStateOf(1) }
                ParentGateScreen(
                    startsParentSession = false,
                    onAuthenticated = { authenticated.incrementAndGet() },
                    onBack = {},
                    viewModel = hiltViewModel(key = "journal-export-$gateKey"),
                )
                TextButton(onClick = { gateKey += 1 }) { Text("reopen") }
            }
        }

        enterPin("123456")
        composeRule.waitUntil(timeoutMillis = 5_000) { authenticated.get() == 1 }

        // A second export gets a fresh gate: the old success token must not fire.
        composeRule.onNodeWithText("reopen").performClick()
        composeRule.onNodeWithText("Parent Access").assertIsDisplayed()
        assertEquals(1, authenticated.get())
    }

    private fun enterPin(pin: String) {
        pin.forEach { digit ->
            composeRule.onNodeWithContentDescription("Digit $digit")
                .performScrollTo()
                .performClick()
        }
    }
}
