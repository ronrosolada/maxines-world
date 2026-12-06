package com.maxinesworld.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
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
import kotlin.math.abs

/**
 * L14 (F18, V3) — the Wildlife Field Guide hardcoded five sticker columns and a
 * fixed 56/64 dp artwork. At 1158 dp (Class-B landscape, shot 35) each tile was
 * ~200 dp wide with art at ~25-30% of it; at 411 dp five tiles were cramped.
 * T15 derives the columns from WindowProfile (3 / 5 / 7 for Compact /
 * Narrow+Medium / Wide) and sizes the art to the tile.
 *
 * Honest window: the emulator's real density is kept (no Density override); the
 * emulator's own bars are consumed and replaced by explicit 24 dp top + 24 dp
 * bottom bars, so the screen gets the space the target window gives it. Bounds
 * are read in px and converted with that real density.
 */
@RunWith(AndroidJUnit4::class)
class CollectionResponsiveColumnsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: MaxinesDatabase
    private lateinit var badgeAwarder: BadgeAwarder
    private var density = 1f

    @Before
    fun setUp() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        density = context.resources.displayMetrics.density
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
                            childId = "child_t15",
                            badgeAwarder = badgeAwarder,
                            // 10 minutes accredited -> the next-to-earn slot shows its silhouette art.
                            loadAccreditedSeconds = { 600 },
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasContentDescription("Next animal:", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    /** Unclipped bounds in dp: a slot cut by the list edge must still report its full size. */
    private fun SemanticsNode.unclippedDp(): Rect {
        val r = Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat()))
        return Rect(r.left / density, r.top / density, r.right / density, r.bottom / density)
    }

    /** Sticker slots (merged nodes) read "<name>, Collected" or "<name>, Locked — …". */
    private fun firstRow(): List<Rect> {
        val slots = composeRule
            .onAllNodes(
                hasContentDescription(", Locked", substring = true) or
                    hasContentDescription(", Collected", substring = true),
            )
            .fetchSemanticsNodes()
            .map { it.unclippedDp() }
        assertTrue("no sticker slots composed", slots.isNotEmpty())
        val top = slots.minOf { it.top }
        return slots.filter { abs(it.top - top) < 1f }
    }

    private fun assertColumns(width: Dp, height: Dp, expected: Int) {
        setGuide(width, height)
        val row = firstRow()
        assertEquals(
            "first sticker row at ${width.value}x${height.value} dp must have $expected tiles " +
                "(got ${row.size}, widths ${row.map { it.width }}) (L14)",
            expected,
            row.size,
        )
        row.forEach { tile ->
            assertTrue(
                "tile ${tile.width}x${tile.height} dp is smaller than the 48 dp touch target (L14)",
                tile.width >= 48f && tile.height >= 48f,
            )
        }
    }

    @Test
    fun compactPortrait_threeColumns() = assertColumns(411.dp, 731.dp, 3)

    @Test
    fun narrowPortrait_fiveColumns() = assertColumns(725.dp, 1158.dp, 5)

    @Test
    fun classALandscape_fiveColumns() = assertColumns(731.dp, 411.dp, 5)

    @Test
    fun wideLandscape_sevenColumns() = assertColumns(1158.dp, 725.dp, 7)

    @Test
    fun wideLandscape_nextToEarnArtIsAtLeast55PercentOfTile() {
        setGuide(1158.dp, 725.dp)
        // Forest Friends leads an empty guide; its first locked badge is the next to earn.
        val tile = composeRule
            .onNode(hasContentDescription("Philippine tarsier, ", substring = true))
            .fetchSemanticsNode().unclippedDp()
        val art = composeRule
            .onNode(hasContentDescription("Philippine tarsier sticker"), useUnmergedTree = true)
            .fetchSemanticsNode().unclippedDp()
        val ratio = art.width / tile.width
        assertTrue(
            "art ${art.width} dp is ${"%.0f".format(ratio * 100)}% of tile ${tile.width} dp; " +
                "must be >= 55% at 1158 dp (L14)",
            ratio >= 0.55f,
        )
    }

    @Test
    fun lockedSlotKeepsItsAccessibilityLabel() {
        setGuide(1158.dp, 725.dp)
        composeRule
            .onNode(
                hasContentDescription(
                    "Philippine tarsier, Locked — pass quizzes to meet this animal. Locked.",
                ),
            )
            .fetchSemanticsNode()
    }

    private companion object {
        /** The target window's 24 dp status bar and 24 dp navigation bar. */
        val SYSTEM_BAR = 24.dp
    }
}
