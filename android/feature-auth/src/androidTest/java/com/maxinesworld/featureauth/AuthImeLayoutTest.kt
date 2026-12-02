package com.maxinesworld.featureauth

import android.graphics.Insets
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthImeLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tappingPinPadRequestsNameKeyboardDismissal() {
        val state = AuthUiState(
            isLoading = false,
            currentScreen = AuthScreen.PIN_SETUP,
        )
        var pinPadInteraction = false

        composeRule.setContent {
            MaxinesWorldTheme {
                PinSetupContent(
                    state = state,
                    onUpdateName = {},
                    onPinDigit = {},
                    onPinDelete = {},
                    onRestartSetup = {},
                    onPinPadInteraction = { pinPadInteraction = true },
                )
            }
        }

        composeRule.onNodeWithText("Choose a 6-digit PIN").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).performClick()
        composeRule.onNodeWithContentDescription("Digit 1").performClick()
        composeRule.waitForIdle()

        assertTrue(pinPadInteraction)
    }

    @Test
    fun pinSetupIdentifiesParentName() {
        composeRule.setContent {
            MaxinesWorldTheme {
                PinSetupContent(
                    state = AuthUiState(isLoading = false, currentScreen = AuthScreen.PIN_SETUP),
                    onUpdateName = {},
                    onPinDigit = {},
                    onPinDelete = {},
                    onRestartSetup = {},
                    onPinPadInteraction = {},
                )
            }
        }

        composeRule.onNodeWithText("Parent or guardian name (optional)").assertIsDisplayed()
    }

    @Test
    fun pinDotsAnnounceEnteredDigitCount() {
        composeRule.setContent {
            MaxinesWorldTheme { PinDots(length = 3) }
        }

        composeRule
            .onNodeWithContentDescription("3 of 6 digits entered")
            .assertIsDisplayed()
    }

    @Test
    fun pinSetupKeepsKeypadActionsAboveOpenIme() {
        composeRule.setContent {
            MaxinesWorldTheme {
                PinSetupContent(
                    state = AuthUiState(isLoading = false, currentScreen = AuthScreen.PIN_SETUP),
                    onUpdateName = {},
                    onPinDigit = {},
                    onPinDelete = {},
                    onRestartSetup = {},
                    onPinPadInteraction = {},
                )
            }
        }

        composeRule.onNode(hasSetTextAction()).performClick()
        composeRule.waitForIdle()
        val fakeImeBottom = composeRule.activity.window.decorView.height / 3
        composeRule.runOnIdle {
            val fakeImeInsets = WindowInsets.Builder()
                .setInsets(
                    WindowInsets.Type.ime(),
                    Insets.of(0, 0, 0, fakeImeBottom),
                )
                .setVisible(WindowInsets.Type.ime(), true)
                .build()
            composeRule.activity.window.decorView.dispatchApplyWindowInsets(fakeImeInsets)
        }
        composeRule.waitForIdle()
        val imeTop = composeRule.activity.window.decorView.height - fakeImeBottom

        fun assertAboveIme(nodeDescription: String) {
            val node = composeRule.onNodeWithContentDescription(nodeDescription)
            node.assertIsDisplayed()
            assertTrue(
                "$nodeDescription bottom=${node.fetchSemanticsNode().boundsInRoot.bottom} " +
                    "must be above IME top=$imeTop",
                node.fetchSemanticsNode().boundsInRoot.bottom <= imeTop.toFloat(),
            )
        }

        assertAboveIme("Digit 0")
        val delete = composeRule.onNodeWithText("Delete")
        delete.assertIsDisplayed()
        assertTrue(
            "Delete bottom=${delete.fetchSemanticsNode().boundsInRoot.bottom} must be above IME top=$imeTop",
            delete.fetchSemanticsNode().boundsInRoot.bottom <= imeTop.toFloat(),
        )
        val resetNote = composeRule.onNodeWithText(
            "If you forget this PIN, the only reset is clearing this app's data in Android settings."
        )
        resetNote.assertIsDisplayed()
    }
}
