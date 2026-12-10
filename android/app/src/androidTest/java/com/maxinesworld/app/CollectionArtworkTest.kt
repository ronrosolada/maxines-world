package com.maxinesworld.app

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.roundToInt

class CollectionArtworkTest {
    @get:Rule val rule = createComposeRule()

    @Test fun nextAnimalCardShowsTarsierRatherThanPaw() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java).build()
        try {
            val awarder = BadgeAwarder(db.wildlifeExpeditionDao(), db.collectedBadgeDao(), BadgeLoader(context))
            rule.setContent {
                MaxinesWorldTheme {
                    WildlifeFieldGuideScreen("t31", awarder, loadAccreditedSeconds = { 600 }, onBack = {})
                }
            }
            val next = hasContentDescription("Next animal: Philippine tarsier.", substring = true)
            rule.waitUntil(15_000) { rule.onAllNodes(next).fetchSemanticsNodes().size == 1 }
            val bounds = rule.onNode(next).fetchSemanticsNode().boundsInRoot
            val pixels = rule.onRoot().captureToImage().toPixelMap()
            val density = rule.density.density
            // The leading 44 dp tile is inset 16 dp from the card. Its dark
            // copper fur cannot come from the teal tile/paw or adjacent text.
            val x0 = (bounds.left + 18 * density).roundToInt()
            val x1 = (bounds.left + 58 * density).roundToInt()
            val y0 = (bounds.top + 16 * density).roundToInt()
            val y1 = (bounds.bottom - 24 * density).roundToInt()
            val furPixels = (y0 until y1).sumOf { y ->
                (x0 until x1).count { x ->
                    val p = pixels[x, y]
                    p.red in 0.23f..0.78f && p.red > p.green + 0.09f && p.green > p.blue + 0.04f
                }
            }
            assertTrue("Next Tarsier tile should contain copper fur, not a teal paw ($furPixels pixels)",
                furPixels > 20)
        } finally {
            db.close()
        }
    }
}
