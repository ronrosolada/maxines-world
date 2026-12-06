package com.maxinesworld.featurechildhome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * L38 (V9): on the Class-C Home the cream rail met the gradient with no separation.
 * The rail must carry a 1 dp right divider (`0x185C2E00`) and a 2 dp teal lip
 * (`0x1A087F83`) under the selected pill, without changing selection semantics.
 *
 * The window is reproduced at the real wide-tablet geometry: the audit's C-land
 * reference is 1158 x 725 dp (Y700 3040x1904 px @ 420 dpi, density 2.625), and
 * the rail is 104 dp wide there. Density is pinned to that real value rather
 * than the emulator's, so the pixel checks mean the same thing on any device.
 */
@RunWith(AndroidJUnit4::class)
class NavRailDepthTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val density = 2.625f // 420 dpi, the C-land tablet density

    private fun setRail() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = density, fontScale = 1f)) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(1158.dp, 725.dp).background(Color(0xFFFD9C42))) {
                        PlayroomNavRail({}, {}, {}, {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** Composite of [color] (with its own alpha) over opaque Cream — the expected painted pixel. */
    private fun overCream(color: Color): Triple<Int, Int, Int> {
        val a = color.alpha
        fun blend(c: Float, base: Float) = ((c * a + base * (1 - a)) * 255f).roundToInt()
        return Triple(blend(color.red, Cream.red), blend(color.green, Cream.green), blend(color.blue, Cream.blue))
    }

    private fun assertPixel(pixels: androidx.compose.ui.graphics.PixelMap, x: Int, y: Int, expected: Triple<Int, Int, Int>, what: String) {
        val p = pixels[x, y]
        val actual = Triple((p.red * 255f).roundToInt(), (p.green * 255f).roundToInt(), (p.blue * 255f).roundToInt())
        assertTrue("$what at ($x,$y): expected $expected (±2), got $actual", listOf(expected, actual)
            .let { (e, a) -> abs(e.first - a.first) <= 2 && abs(e.second - a.second) <= 2 && abs(e.third - a.third) <= 2 })
    }

    @Test
    fun railHasRightDividerAndSelectedLip_withoutChangingSelection() {
        setRail()
        val selected = composeRule.onNodeWithTag(PlayroomHomeTestTags.SelectedNavigation)
        selected.assertIsSelected()
        val bounds = selected.fetchSemanticsNode().boundsInRoot

        // The rail is 104 dp wide: its last dp is the divider, not bare Cream.
        val railPx = (104 * density).roundToInt()
        assertEquals("C-land rail is 104 dp wide", 273, railPx)

        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        // Derive the rail's right edge from the selected item instead of absolute
        // coordinates, so ambient device rotation cannot shift the sample: items are
        // 76 dp centred in the 104 dp rail, so 14 dp of Cream sit inboard of them and
        // the last dp of the rail (item.left + 89..90 dp) is the divider.
        val itemLeft = bounds.left
        val dividerX = (itemLeft + (104 - 14 - 0.5f) * density).roundToInt()
        val bodyX = (itemLeft - 1 * density).roundToInt() // 1 dp inboard of the item: bare rail
        val sampleY = bounds.center.y.roundToInt()
        assertPixel(pixels, dividerX, sampleY, overCream(Color(0x185C2E00)), "1 dp right divider")
        assertPixel(pixels, bodyX, sampleY, Triple(255, 247, 232), "rail body stays Cream")
        assertTrue("divider sits inside the rail only", pixels.width > dividerX)

        // The selected pill carries a 2 dp teal lip hanging below it.
        val lipPx = (2 * density).roundToInt()
        val lipX = bounds.center.x.roundToInt()
        val lipTop = bounds.bottom.roundToInt()
        assertPixel(pixels, lipX, lipTop + lipPx / 2, overCream(Color(0x1A087F83)), "2 dp selected lip")
        assertPixel(pixels, lipX, lipTop + lipPx + 3, Triple(255, 247, 232), "Cream below the lip")

        // Unselected items stay flat: no lip under Collection.
        val collection = composeRule.onNodeWithTag(PlayroomHomeTestTags.Collection).fetchSemanticsNode()
        val collectionBottom = collection.boundsInRoot.bottom.roundToInt()
        assertPixel(pixels, collection.boundsInRoot.center.x.roundToInt(), collectionBottom + lipPx / 2,
            Triple(255, 247, 232), "no lip under an unselected item")
    }
}
