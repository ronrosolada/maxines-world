package com.maxinesworld.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.components.PlayErrorCard
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlayProgressBar
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import org.junit.Rule
import org.junit.Test

/**
 * R01 contract for the shared Playroom primitives. This is deliberately a
 * behaviour test: every assertion is a promise later screens rely on (button
 * role and tap size, disabled state, progress semantics, heading and polite
 * feedback for TalkBack), not a screenshot.
 */
class PlayroomComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun primaryButtonsInARowKeepTheirOwnHitTargets() {
        compose.setContent {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                Row {
                    PlayPrimaryButton(text = "Start", onClick = {})
                    PlayPrimaryButton(text = "Continue", onClick = {})
                }
            }
        }

        compose.onNodeWithText("Start")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(56.dp)
        compose.onNodeWithText("Continue")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(56.dp)
    }

    @Test
    fun errorCardWithBackKeepsBothActionsUsable() {
        compose.setContent {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                PlayErrorCard(
                    title = "Hmm, something went wrong",
                    message = "Your stars are safe.",
                    onRetry = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Try again")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(56.dp)
            .assertHasClickAction()
        compose.onNodeWithText("Back")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(56.dp)
            .assertHasClickAction()
    }

    @Test
    fun buttonsProgressAndFeedbackExposeTheirContract() {
        compose.setContent {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                Column {
                    PlayPrimaryButton(text = "Next", onClick = {})
                    PlaySecondaryButton(text = "Hint", onClick = {})
                    PlayPrimaryButton(text = "Disabled", onClick = {}, enabled = false)
                    PlayProgressBar(progress = 0.5f, accent = VillageTeal)
                    PlayTopBar(
                        title = "Today",
                        eyebrow = "TODAY",
                        onBack = {},
                    )
                    PlayErrorCard(
                        title = "Hmm, something went wrong",
                        message = "Try again",
                        onRetry = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Next")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(56.dp)

        compose.onNodeWithText("Hint")
            .assertHasClickAction()
            .assertHeightIsAtLeast(56.dp)

        compose.onNodeWithText("Disabled")
            .assertIsNotEnabled()

        compose.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(0.5f, 0f..1f),
            ),
        ).assertExists()

        compose.onNodeWithText("Today")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        compose.onNodeWithText("Hmm, something went wrong")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.LiveRegion,
                    LiveRegionMode.Polite,
                ),
            )

        // Emulator evidence for the PR: the same setContent gallery is written
        // to the app's external files dir, then pulled with adb.
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getExternalFilesDir(null)
            ?: File("/sdcard")
        val out = File(dir, "r01-gallery.png")
        out.outputStream().use { stream ->
            image.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        println("R01_SCREENSHOT=${out.absolutePath}")
    }
}