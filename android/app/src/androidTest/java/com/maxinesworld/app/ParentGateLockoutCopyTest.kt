package com.maxinesworld.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import com.maxinesworld.featureparent.ParentGateScreen
import com.maxinesworld.featureparent.ParentGateViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** T24 / L27: use the real window and persisted lockout, not a fabricated banner state. */
@RunWith(AndroidJUnit4::class)
class ParentGateLockoutCopyTest {
    @get:Rule val compose = createComposeRule()
    private val auth = ParentAuthManager(ApplicationProvider.getApplicationContext<Context>())

    @Before fun setUp() = runBlocking {
        auth.clearAll()
        auth.setPin("123456", "Ron")
        repeat(5) { auth.recordFailedAttempt() }
    }

    @After fun tearDown() = runBlocking { auth.clearAll() }

    @Test fun lockoutExplainsAutomaticUnlockInBothLanguagesAndCountsDown() {
        val model = ParentGateViewModel(auth, ParentSession())
        compose.setContent {
            MaxinesWorldTheme {
                ParentGateScreen(onAuthenticated = {}, onBack = {}, viewModel = model)
            }
        }
        compose.waitUntil(5_000) { model.state.value.lockRemainingSeconds > 0 }
        compose.onNodeWithText("math question", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Too many attempts. Keypad will unlock automatically", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithText("Masyadong maraming pagsubok. Kusang magbubukas ang keypad", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("Digit 1").assertIsNotEnabled()

        val first = model.state.value.lockRemainingSeconds
        compose.waitUntil(5_000) { model.state.value.lockRemainingSeconds in 1 until first }
        compose.waitForIdle()
        val seconds = model.state.value.lockRemainingSeconds
        compose.onNodeWithText("Too many attempts. Keypad will unlock automatically in $seconds seconds.")
            .assertIsDisplayed()
        compose.onNodeWithText("Masyadong maraming pagsubok. Kusang magbubukas ang keypad pagkatapos ng $seconds segundo.")
            .assertIsDisplayed()
        // Leave the real locked screen available for the task's parent-gate capture.
        Thread.sleep(5_000)
    }
}
