package com.maxinesworld.featurechildhome

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import android.graphics.Bitmap
import java.io.File

class HoldFeedbackTest {
    @get:Rule val rule = createComposeRule()
    private var count = 0
    private fun fixture(width: Int, reduced: Boolean = false, fontScale: Float = 1f) {
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalAnimationsDisabled provides reduced,
                LocalDensity provides Density(density, fontScale)) {
                Box(Modifier.fillMaxSize()) {
                    HoldToConfirmButton("Grown-up: hold to confirm", { count++ },
                        Modifier.width(width.dp).testTag("hold"))
                }
            }
        }
        rule.mainClock.autoAdvance = false
    }
    private fun capture(width: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "t29").apply { mkdirs() }
        File(dir, "hold-${width}.png").outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // Use the active runner's UiAutomation connection: a concurrent shell
        // uiautomator dump steals that connection and kills instrumentation.
        fun dump(node: android.view.accessibility.AccessibilityNodeInfo?): String {
            if (node == null) return ""
            val rect = android.graphics.Rect()
            node.getBoundsInScreen(rect)
            return "<node text=\"${node.text ?: ""}\" description=\"${node.contentDescription ?: ""}\" bounds=\"$rect\">" +
                (0 until node.childCount).joinToString("") { dump(node.getChild(it)) } + "</node>"
        }
        File(dir, "bounds-$width.xml").writeText(dump(instrumentation.uiAutomation.rootInActiveWindow))
        File(dir, "ready-$width").writeText("ready")
        // Host captures real accessibility bounds at this exact half-filled frame.
        Thread.sleep(12000)
    }
    private fun face(width: Int, fontScale: Float) {
        fixture(width, fontScale = fontScale)
        val button = rule.onNodeWithTag("hold")
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(750)
        val outer = button.fetchSemanticsNode().boundsInRoot
        val fill = rule.onNodeWithTag("holdFaceFill", true).fetchSemanticsNode().boundsInRoot
        assertTrue("Face fill must cover half the full width: $fill / $outer", fill.width / outer.width in 0.43f..0.55f)
        assertTrue("Fill is a full face, not the former 6dp sliver", fill.height / outer.height > 0.8f)
        assertEquals(0, count)
        rule.waitForIdle()
        val pixels = button.captureToImage().toPixelMap()
        val left = pixels[pixels.width / 4, pixels.height / 4]
        val right = pixels[pixels.width * 3 / 4, pixels.height / 4]
        assertTrue("Gold must visibly lighten the left half", left.red > right.red + 0.15f)
        Thread.sleep(250) // let RenderThread present the paused half-fill frame
        capture(width)
        rule.mainClock.advanceTimeBy(950)
        assertEquals(1, count)
        button.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(300)
        assertEquals(1, count)
    }
    @Test fun face411AtFont130() = face(411, 1.3f)
    @Test fun face1158() = face(1158, 1f)
    @Test fun cancelEdgeTapsAndTalkBackConfirm() {
        fixture(411)
        val button = rule.onNodeWithTag("hold")
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(650)
        button.performTouchInput { cancel() }
        rule.mainClock.advanceTimeBy(1800)
        button.performTouchInput { click(androidx.compose.ui.geometry.Offset(1f, 1f)) }
        button.performTouchInput { click(androidx.compose.ui.geometry.Offset(width - 1f, height - 1f)) }
        rule.mainClock.advanceTimeBy(1800)
        assertEquals(0, count)
        assertEquals("Confirm", button.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].label)
        button.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        rule.runOnIdle { assertEquals(1, count) }
    }
    @Test fun reducedMotionHasNoIntermediateFillAndStillRequires1500ms() {
        fixture(411, reduced = true)
        val button = rule.onNodeWithTag("hold")
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(750)
        Thread.sleep(700)
        assertEquals(0, count)
        assertEquals(0f, rule.onNodeWithTag("holdFaceFill", true).fetchSemanticsNode().boundsInRoot.width)
        button.performTouchInput { up() }
        Thread.sleep(950)
        assertEquals(0, count)
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1700)
        assertEquals(1, count)
        button.performTouchInput { up() }
    }
}
