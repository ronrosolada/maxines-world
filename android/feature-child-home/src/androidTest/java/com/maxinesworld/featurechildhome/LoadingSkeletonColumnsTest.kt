package com.maxinesworld.featurechildhome

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Uses the actual emulator window, density and insets, never a synthetic Density. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class LoadingSkeletonColumnsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun homeSkeletonMatchesShippedGrid() {
        val args = InstrumentationRegistry.getArguments()
        // Evidence runs pin `wm size` and pass widthDp; CI boots its own AVD
        // geometry, so only pin the width assertion when the arg is present.
        val pinnedWidth = args.getString("widthDp")?.toInt()
        val expected = args.getString("columns", "2").toInt()
        val reducedMotion = args.getString("reducedMotion", "false").toBoolean()
        val name = "${pinnedWidth ?: "ci"}-$expected-$reducedMotion"
        rule.setContent {
            val config = LocalConfiguration.current
            if (pinnedWidth != null) {
                assertEquals("actual window width", pinnedWidth, config.screenWidthDp)
            }
            MaxinesWorldTheme {
                CompositionLocalProvider(LocalAnimationsDisabled provides reducedMotion) {
                    Column(Modifier.fillMaxWidth().testTag("loading-fixture").semantics {
                        testTagsAsResourceId = true
                    }) {
                        LoadingPlaceholders(columns = expected)
                    }
                }
            }
        }
        rule.onAllNodesWithTag("loading-placeholder-block", useUnmergedTree = true)
            .assertCountEquals(expected)
        val nodes = rule.onAllNodesWithTag("loading-placeholder-block", useUnmergedTree = true)
            .fetchSemanticsNodes()
        nodes.forEach { assertTrue("visible block ${it.boundsInRoot}", it.boundsInRoot.width > 0f) }
        rule.onNodeWithTag("loading-fixture").captureToImage()
        // Allow RenderThread to present the measured Compose frame before the system capture.
        Thread.sleep(500)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "t23").apply { mkdirs() }
        File(dir, "$name-semantics.txt").writeText(nodes.joinToString("\n") { it.boundsInRoot.toString() })
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        var root = instrumentation.uiAutomation.rootInActiveWindow
        repeat(20) { if (root == null) { Thread.sleep(100); root = instrumentation.uiAutomation.rootInActiveWindow } }
        checkNotNull(root) { "No real window hierarchy" }
        val lines = mutableListOf<String>()
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo) {
            val bounds = Rect(); node.getBoundsInScreen(bounds)
            lines += "${node.viewIdResourceName} | ${node.text} | $bounds"
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }
        }
        visit(root!!)
        File(dir, "$name-window-bounds.txt").writeText(lines.joinToString("\n"))
    }
}
