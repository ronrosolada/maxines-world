package com.maxinesworld.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import org.junit.Rule
import org.junit.Test

/**
 * T30 evidence at the real wm window (3048x2032 px @ 320 dpi): the Collection
 * counter in its top bar, plus a frame-by-frame trace of the `StarsPill` pop.
 * Writes PNG + numbers to the app's external files dir under `t30/`.
 *
 * Host side: `adb pull` the t30 dir; the trace CSV is the measurement, the PNGs
 * are the §6 captures. `anim=off` re-runs every capture with motion disabled so
 * the reduce-motion still is byte-comparable with the animated one.
 */
class StarsPillPopCaptureTest {
    @get:Rule val rule = createComposeRule()

    private val dir: java.io.File by lazy {
        java.io.File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "t30",
        ).apply { mkdirs() }
    }

    private fun reduceMotion() =
        InstrumentationRegistry.getArguments().getString("anim") == "off"

    /** §6 Collection capture: the "0 / 63" counter in the real top bar. */
    @Test
    fun collectionCounterCapture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val awarder = BadgeAwarder(db.wildlifeExpeditionDao(), db.collectedBadgeDao(), BadgeLoader(context))
            rule.setContent {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    // MaxinesWorldTheme supplies its own LocalAnimationsDisabled
                    // from the device animator scale, so the override must sit
                    // inside it to take effect.
                    CompositionLocalProvider(LocalAnimationsDisabled provides reduceMotion()) {
                        WildlifeFieldGuideScreen("t30", awarder, onBack = {})
                    }
                }
            }
            rule.waitUntil(20_000) {
                rule.onAllNodes(androidx.compose.ui.test.hasText("0 / 63")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.waitForIdle()
            Thread.sleep(1_500)
            val tag = if (reduceMotion()) "collection-reduced" else "collection"
            val node = rule.onNodeWithText("0 / 63")
            // Whole-window image for the §6 capture set; the pill crop comes
            // from CollectionCounterContrastTest's pixel counting.
            java.io.File(dir, "$tag.png").outputStream().use { out ->
                rule.onRoot().captureToImage().asAndroidBitmap().compress(
                    android.graphics.Bitmap.CompressFormat.PNG,
                    100,
                    out,
                )
            }
            node.captureToImage()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            // Accessibility-tree dump: the structural evidence, independent of
            // the semantics tree the test itself measures.
            fun nodeXml(n: android.view.accessibility.AccessibilityNodeInfo): String {
                val r = android.graphics.Rect().also { n.getBoundsInScreen(it) }
                val text = android.text.TextUtils.htmlEncode(n.text?.toString() ?: "")
                return "<node text=\"$text\" pkg=\"${n.packageName}\" bounds=\"${r.toShortString()}\">" +
                    (0 until n.childCount).joinToString("") { i -> n.getChild(i)?.let { nodeXml(it) } ?: "" } +
                    "</node>"
            }
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            automation.waitForIdle(500, 5_000)
            automation.rootInActiveWindow?.let {
                java.io.File(dir, "$tag-accessibility.xml").writeText(nodeXml(it))
            }
            java.io.File(dir, "$tag-bounds.txt").writeText(
                "counter bounds=$bounds\n" +
                    "window px=${context.resources.displayMetrics.widthPixels}x" +
                    "${context.resources.displayMetrics.heightPixels} density=${context.resources.displayMetrics.densityDpi}\n",
            )
        } finally {
            db.close()
        }
    }

    /**
     * Frame trace of the pop. Steps the compose clock 16 ms at a time and
     * records the pill's rendered width, so "fires once", "settles" and
     * "no motion when disabled" become numbers rather than a description.
     */
    @Test
    fun popFrameTrace() {
        val balance = mutableStateOf(10)
        val reduce = reduceMotion()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                // Inside the theme: it publishes LocalAnimationsDisabled itself.
                CompositionLocalProvider(LocalAnimationsDisabled provides reduce) {
                    Box(Modifier.padding(40.dp)) { StarsPill(balance.value, label = "${balance.value} stars") }
                }
            }
        }
        fun width(): Float = rule.onNode(
            androidx.compose.ui.test.hasText("stars", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot.width
        val rows = mutableListOf<String>()
        var t = 0
        fun step(frames: Int, note: String) {
            repeat(frames) {
                rule.mainClock.advanceTimeBy(16)
                t += 16
                rows += "$t,${note},${width()}"
            }
        }
        step(10, "settle-first-composition")
        rule.runOnIdle { balance.value = 11 }
        step(60, "increase-10-to-11")
        rule.runOnIdle { balance.value = 9 }
        step(30, "decrease-11-to-9")
        rule.runOnIdle { balance.value = 10 }
        step(60, "increase-9-to-10")
        java.io.File(dir, "pop-trace${if (reduce) "-reduced" else ""}.csv").writeText(
            "ms,event,widthPx\n" + rows.joinToString("\n") + "\n",
        )
        java.io.File(dir, "pop-rest.txt")
            .writeText("animationsDisabled=$reduce\nfinal width=${width()}px\n")
    }
}
