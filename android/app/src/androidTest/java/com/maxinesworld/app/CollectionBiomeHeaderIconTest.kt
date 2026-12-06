package com.maxinesworld.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coremodel.BadgeBiome
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * L15 (F21) — every biome header in the Wildlife Field Guide drew the same
 * Icons.Default.Park (shots 35, 04). T16 gives each BadgeBiome its own rounded
 * glyph. This renders the real screen at the 1158x725 dp Class-B landscape window
 * (real density, explicit 24 dp bars), scrolls to each header, and compares the
 * rendered glyph silhouettes pixel by pixel: all six must differ.
 */
@RunWith(AndroidJUnit4::class)
class CollectionBiomeHeaderIconTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MaxinesDatabase
    private lateinit var badgeAwarder: BadgeAwarder

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        badgeAwarder = BadgeAwarder(
            database.wildlifeExpeditionDao(),
            database.collectedBadgeDao(),
            BadgeLoader(context),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun setGuide(width: Dp, height: Dp) {
        composeRule.setContent {
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = width.value.toInt()
                screenHeightDp = height.value.toInt()
            }
            CompositionLocalProvider(LocalConfiguration provides window) {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    Box(
                        Modifier
                            .requiredSize(width = width, height = height)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(top = SYSTEM_BAR, bottom = SYSTEM_BAR),
                    ) {
                        WildlifeFieldGuideScreen(
                            childId = "child_t16",
                            badgeAwarder = badgeAwarder,
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                hasContentDescription(BadgeBiome.FOREST_FRIENDS.displayName),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    /** Glyph silhouette: pixels that differ clearly from the tile's own background corner. */
    private fun Bitmap.silhouette(): BooleanArray {
        val bg = getPixel(0, 0)
        return BooleanArray(width * height) { i ->
            val p = getPixel(i % width, i / width)
            val d = abs(((p shr 16) and 0xFF) - ((bg shr 16) and 0xFF)) +
                abs(((p shr 8) and 0xFF) - ((bg shr 8) and 0xFF)) +
                abs((p and 0xFF) - (bg and 0xFF))
            d > 90
        }
    }

    @Test
    fun sixBiomeHeadersRenderSixDistinctGlyphs() {
        setGuide(1158.dp, 725.dp)
        val outDir = File(context.getExternalFilesDir(null), "t16").apply { mkdirs() }
        val masks = BadgeBiome.entries.associateWith { biome ->
            val header = hasContentDescription(biome.displayName)
            composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(header)
            composeRule.waitForIdle()
            val icon = composeRule.onNode(header, useUnmergedTree = true)
            // Acceptance: the header glyph's contentDescription is still the display name.
            assertEquals(
                biome.displayName,
                icon.fetchSemanticsNode().config[
                    androidx.compose.ui.semantics.SemanticsProperties.ContentDescription,
                ].single(),
            )
            val bitmap = icon.captureToImage().asAndroidBitmap()
            File(outDir, "${biome.name.lowercase()}_icon.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.width to bitmap.silhouette()
        }
        val sizes = masks.values.map { it.first }.toSet()
        assertEquals("header glyphs rendered at different sizes: $sizes", 1, sizes.size)
        val entries = masks.entries.toList()
        val report = StringBuilder()
        for (i in entries.indices) for (j in i + 1 until entries.size) {
            val a = entries[i].value.second
            val b = entries[j].value.second
            val differing = a.indices.count { a[it] != b[it] }
            val fraction = differing.toFloat() / a.size
            report.append("${entries[i].key}/${entries[j].key}=${"%.3f".format(fraction)} ")
            assertTrue(
                "${entries[i].key} and ${entries[j].key} headers render the same glyph " +
                    "(only ${"%.1f".format(fraction * 100)}% of pixels differ) (L15)",
                fraction >= MIN_DIFFERENT_FRACTION,
            )
        }
        android.util.Log.i("T16", "glyph px=${sizes.single()} pairwise diff: $report")
    }

    private companion object {
        val SYSTEM_BAR = 24.dp

        /** Identical glyphs differ by ~0% (anti-aliasing only); distinct ones by far more. */
        const val MIN_DIFFERENT_FRACTION = 0.05f
    }
}
