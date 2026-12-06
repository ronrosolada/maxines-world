package com.maxinesworld.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.floor

/**
 * L35 (V16) — the Collection counter was `StatusChip(Reward)`: `GoldChip
 * (#FCE7B0)` on a `#FFD76E` sky, so the pill nearly melted into the backdrop.
 * It must be a `Cream` pill with a `bottomLip`, and its digits must clear
 * 4.5:1 against the gold *backdrop* they actually render on.
 *
 * Every number is measured from the rendered window rather than restated from
 * constants: the backdrop is the flat run immediately left of the chip at the
 * chip's own rows, and the ink is the darkest pixel found inside the chip.
 */
class CollectionCounterContrastTest {
    @get:Rule val rule = createComposeRule()

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun hex(c: Color) = "#%08X".format(c.toArgb())

    @Test fun counterHasCreamFaceAndReadableInk() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val awarder = BadgeAwarder(db.wildlifeExpeditionDao(), db.collectedBadgeDao(), BadgeLoader(context))
            rule.setContent {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    WildlifeFieldGuideScreen("t30", awarder, onBack = {})
                }
            }
            rule.waitUntil(20_000) {
                rule.onAllNodes(androidx.compose.ui.test.hasText("0 / 63")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.waitForIdle()
            // Let RenderThread present before pixels are trusted.
            Thread.sleep(1_500)

            val textBounds = rule.onNodeWithText("0 / 63").fetchSemanticsNode().boundsInRoot
            val window = rule.onRoot().captureToImage().toPixelMap()
            val dpi = context.resources.displayMetrics.densityDpi

            // The chip wraps the text with 16 dp horizontal / 10 dp vertical
            // padding (48 px / 30 px at 320 dpi); cover it with a one-pixel margin.
            val padX = (16 * dpi / 160f).toInt() + 4
            val padY = (10 * dpi / 160f).toInt() + 4
            val l = floor(textBounds.left).toInt() - padX
            val t = floor(textBounds.top).toInt() - padY
            val r = textBounds.right.toInt() + padX
            val b = textBounds.bottom.toInt() + padY

            var creamPx = 0
            var exactInkPx = 0
            var darkest = Color.White
            for (y in t..b) for (x in l..r) {
                if (x < 0 || y < 0 || x >= window.width || y >= window.height) continue
                val px = window[x, y]
                if (px.toArgb() == Cream.toArgb()) creamPx++
                if (px.toArgb() == Ink.toArgb()) exactInkPx++
                if (px.luminance() < darkest.luminance()) darkest = px
            }
            val chipArea = (r - l + 1) * (b - t + 1)

            // Backdrop: 200 px left of the chip on its mid row. The sky is a
            // flat vertical gradient, so neighbouring pixels must agree; that
            // check proves we sampled backdrop and not chrome or a glyph.
            val midY = (t + b) / 2
            val bgX = (l - 200).coerceAtLeast(1)
            val backdrop = window[bgX, midY]
            // The sky is dithered, so neighbours differ by one LSB; a tolerance
            // of 4 per channel still separates a flat field from a glyph edge.
            fun close(c: Color) =
                kotlin.math.abs((c.red * 255).toInt() - (backdrop.red * 255).toInt()) <= 4 &&
                    kotlin.math.abs((c.green * 255).toInt() - (backdrop.green * 255).toInt()) <= 4 &&
                    kotlin.math.abs((c.blue * 255).toInt() - (backdrop.blue * 255).toInt()) <= 4
            val uniform = (-3..3).all { d -> close(window[bgX + d, midY]) } &&
                (-3..3).all { d -> close(window[bgX, midY + d]) }

            val inkOnCream = contrast(darkest, Cream)
            val inkOnBackdrop = contrast(darkest, backdrop)
            val creamOnBackdrop = contrast(Cream, backdrop)

            java.io.File(context.getExternalFilesDir(null), "t30-measure.txt").writeText(
                buildString {
                    appendLine("window=${window.width}x${window.height}px @${dpi}dpi")
                    appendLine("counter text bounds=$textBounds")
                    appendLine("chip box=[$l,$t][$r,$b] area=$chipArea")
                    appendLine("creamPx=$creamPx (${100 * creamPx / chipArea}%), exactInkPx=$exactInkPx")
                    appendLine("darkest ink=${hex(darkest)} backdrop=${hex(backdrop)}")
                    appendLine("contrast ink/Cream    = %.2f:1".format(inkOnCream))
                    appendLine("contrast ink/backdrop = %.2f:1".format(inkOnBackdrop))
                    appendLine("backdrop sample uniform=$uniform (bgX=$bgX midY=$midY)")
                    appendLine("contrast Cream/backdrop = %.2f:1".format(creamOnBackdrop))
                },
            )

            assertTrue(
                "Counter must render on Cream, not GoldChip (only $creamPx of $chipArea px were Cream)",
                creamPx > chipArea / 3,
            )
            assertTrue("Counter must use Ink ${hex(Ink)} (found ${exactInkPx} exact px)", exactInkPx > 0)
            assertTrue(
                "Backdrop sample at ($bgX,$midY) must be a flat gold field", uniform,
            )
            assertTrue(
                "Counter contrast %.2f:1 must be >= 4.5:1 against the gold backdrop".format(inkOnBackdrop),
                inkOnBackdrop >= 4.5f,
            )
        } finally {
            db.close()
        }
    }
}
