package com.maxinesworld.featurechildhome

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpRect
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.SanctuaryCatalog
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File

/**
 * F03 / L05 — on a 731x411 dp landscape window the habitat inspection dialog
 * clipped every resident-animal chip below "Close". The dialog is its own
 * window, so the test drives the real display to the plan §6 Class A override
 * (1920x1080 or 1080x1920 px at 420 dpi) and restores it afterwards.
 *
 * The override is applied by an outer rule *before* the activity launches:
 * changing size/density under a running ComponentActivity recreates it and
 * strands the compose rule on the destroyed instance.
 */
class SanctuaryInspectionDialogTest {

    private val displayOverride = object : TestRule {
        override fun apply(base: Statement, description: Description) = object : Statement() {
            override fun evaluate() {
                val landscape = description.methodName.startsWith("landscape")
                val size = if (landscape) "1920x1080" else "1080x1920"
                shell("wm size $size")
                shell("wm density 420")
                val deadline = System.currentTimeMillis() + 15_000
                while (!shell("dumpsys window displays").contains("base=$size 420dpi cur=$size")) {
                    check(System.currentTimeMillis() < deadline) { "display never settled at $size 420dpi" }
                    Thread.sleep(200)
                }
                try {
                    base.evaluate()
                } finally {
                    shell("wm size reset")
                    shell("wm density reset")
                }
            }
        }
    }

    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(displayOverride).around(composeRule)

    private val meadow = SanctuaryCatalog.pieces.first { it.name == "Sunny Meadow" }

    private fun shell(command: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { String(it.readBytes()) }
    }

    private fun assertDisplay(landscape: Boolean) {
        val config = composeRule.activity.resources.configuration
        assertTrue(
            "activity config ${config.screenWidthDp}x${config.screenHeightDp} dp @ ${config.densityDpi}",
            config.densityDpi == 420 && (config.screenWidthDp > config.screenHeightDp) == landscape,
        )
    }

    private fun openMeadowDialog() {
        val piece = SanctuaryPieceUi(
            id = meadow.id,
            name = meadow.name,
            description = meadow.description,
            iconKey = meadow.iconKey,
            residentWildlife = meadow.residentWildlife,
            funFact = meadow.funFact,
        )
        composeRule.setContent {
            MaxinesWorldTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SanctuaryPreview(
                        sanctuary = SanctuaryUi(earnedPieces = 0, nextPiece = piece),
                        questTotal = 4,
                        onTreatShopClick = {},
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next reward: Sunny Meadow.", substring = true)
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        val dialog = composeRule.onNode(isDialog()).assertIsDisplayed()
        val dialogView = (dialog.fetchSemanticsNode().root as ViewRootForTest).view
        // DisplayManager's size check precedes activity launch; it does not
        // guarantee that the separate dialog window has focus and final insets.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.runOnUiThread {
                dialogView.hasWindowFocus() && dialogView.isLaidOut &&
                    !dialogView.isLayoutRequested && dialogView.rootWindowInsets != null
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertInside(inner: DpRect, outer: DpRect, label: String) {
        assertTrue(
            "$label $inner is not inside $outer",
            inner.left >= outer.left && inner.top >= outer.top &&
                inner.right <= outer.right && inner.bottom <= outer.bottom &&
                inner.right > inner.left && inner.bottom > inner.top,
        )
    }

    private fun assertChipsReachableAboveClose(shot: String) {
        val dialog = composeRule.onNode(isDialog()).getBoundsInRoot()
        // Close must be visible before any scrolling.
        val close = composeRule.onNode(hasText("Close") and hasClickAction()).assertIsDisplayed()
        val closeBounds = close.getUnclippedBoundsInRoot()
        assertInside(closeBounds, dialog, "Close button (unscrolled)")

        meadow.residentWildlife.forEach { animal ->
            val chip = composeRule.onNodeWithText(animal).performScrollTo()
            composeRule.waitForIdle()
            chip.assertIsDisplayed()
            val bounds = chip.getUnclippedBoundsInRoot()
            assertInside(bounds, dialog, "Resident chip '$animal'")
            assertTrue(
                "Resident chip '$animal' bottom ${bounds.bottom} overlaps Close top ${closeBounds.top}",
                bounds.bottom <= closeBounds.top,
            )
            // Close never scrolls away with the body.
            close.assertIsDisplayed()
            val now = close.getUnclippedBoundsInRoot()
            assertTrue(
                "Close moved from $closeBounds to $now while scrolling to '$animal'",
                (now.top - closeBounds.top).value.let { it in -0.5f..0.5f },
            )
        }
        // Evidence at the end of the body, as a child would see it after scrolling.
        composeRule.onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        meadow.residentWildlife.forEach { animal ->
            val bounds = composeRule.onNodeWithText(animal).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("'$animal' at scroll end overlaps Close", bounds.bottom <= closeBounds.top)
        }
        capture(shot)
    }

    /** Evidence only: saved under the test app's external files dir. */
    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val dir = instrumentation.targetContext.getExternalFilesDir(null) ?: return
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun landscape731x411ResidentChipsAreReachableAboveClose() {
        assertDisplay(landscape = true)
        openMeadowDialog()
        assertChipsReachableAboveClose("t05-a-land-sanctuary-dialog")
    }

    @Test
    fun portrait411DialogStillFitsWithChipsAboveClose() {
        assertDisplay(landscape = false)
        openMeadowDialog()
        assertChipsReachableAboveClose("t05-a-port-sanctuary-dialog")
    }
}
