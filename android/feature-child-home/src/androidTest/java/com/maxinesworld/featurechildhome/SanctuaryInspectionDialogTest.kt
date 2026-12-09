package com.maxinesworld.featurechildhome

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.view.Choreographer
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ComposeTimeoutException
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

    private data class DialogGeometry(
        val window: Rect,
        val visibleFrame: Rect,
        val insets: WindowInsets,
        val dialog: ComposeRect,
        val close: ComposeRect,
    )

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
        val dialog = composeRule.onNode(isDialog()).assertIsDisplayed().fetchSemanticsNode()
        val close = composeRule.onNode(hasText("Close") and hasClickAction()).fetchSemanticsNode()
        val view = (dialog.root as ViewRootForTest).view
        // Keyboard focus is unrelated to measuring the Compose dialog. Require
        // matching window and unscrolled Close geometry across Android frames.
        var frame = 0
        val tick = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                frame++
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        var previousFrame = -1
        var previous: DialogGeometry? = null
        var lastLayout = "not sampled"
        composeRule.runOnUiThread { Choreographer.getInstance().postFrameCallback(tick) }
        try {
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.runOnUiThread {
                    val insets = view.rootWindowInsets
                    lastLayout = "attached=${view.isAttachedToWindow}, shown=${view.isShown}, " +
                        "laidOut=${view.isLaidOut}, pending=${view.isLayoutRequested}, " +
                        "size=${view.width}x${view.height}, insets=$insets, lastGeometry=$previous"
                    val current = if (view.isAttachedToWindow && view.isShown && view.isLaidOut &&
                        !view.isLayoutRequested && view.width > 0 && view.height > 0 && insets != null
                    ) {
                        val (x, y) = IntArray(2).also(view::getLocationOnScreen)
                        DialogGeometry(
                            Rect(x, y, x + view.width, y + view.height),
                            Rect().also(view::getWindowVisibleDisplayFrame),
                            insets, dialog.boundsInRoot, close.boundsInRoot,
                        ).takeUnless { it.visibleFrame.isEmpty || it.dialog.isEmpty || it.close.isEmpty }
                    } else null
                    val stable = current != null && current == previous && frame != previousFrame
                    previousFrame = frame
                    previous = current
                    stable
                }
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Sanctuary dialog geometry never settled ($lastLayout)", timeout)
        } finally {
            composeRule.runOnUiThread { Choreographer.getInstance().removeFrameCallback(tick) }
        }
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
