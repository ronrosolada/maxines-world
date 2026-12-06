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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * L06 (F04) — the Wildlife Field Guide pinned NextAnimalProgressCard above the
 * LazyColumn, so at Class-A landscape (731 x 411 dp) the top bar plus the pinned
 * card left the sticker grid less than two rows of height. T06 moves the card
 * into the list as its first item; T06b trims the chrome above the list on
 * short (< 600 dp) viewports so two rows genuinely fit.
 *
 * The harness reproduces the real Class-A window instead of a 1x density: a
 * 1920 x 1080 px display at 420 dpi (density 2.625 = 731.43 x 411.43 dp). The
 * emulator's own system-bar insets are consumed and the real window's 24 dp
 * status bar + 24 dp navigation bar (63 px each) are reserved explicitly, so the
 * screen gets exactly the space the device gives it. Bounds are read in px and
 * converted to dp with that density.
 */
@RunWith(AndroidJUnit4::class)
class CollectionNextAnimalLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: MaxinesDatabase
    private lateinit var badgeAwarder: BadgeAwarder

    @Before
    fun setUp() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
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

    private fun setGuide(
        width: Dp,
        height: Dp,
        initialBadgeId: String? = null,
        readyDescription: String = "Next animal:",
    ) {
        composeRule.setContent {
            // PlayTopBar keys on the configured window width; report the window under test.
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = width.value.toInt()
                screenHeightDp = height.value.toInt()
                densityDpi = DENSITY_DPI
            }
            CompositionLocalProvider(
                LocalConfiguration provides window,
                LocalDensity provides Density(density = DENSITY, fontScale = 1f),
            ) {
                // The shipped fonts, as MainActivity sets them: line heights decide the chrome.
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    // The window is width x height dp. The emulator's own bars are consumed
                    // and replaced by the real window's 24 dp top + 24 dp bottom bars.
                    Box(
                        Modifier
                            .requiredSize(width = width, height = height)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(top = SYSTEM_BAR, bottom = SYSTEM_BAR),
                    ) {
                        WildlifeFieldGuideScreen(
                            childId = "child_t06",
                            badgeAwarder = badgeAwarder,
                            initialBadgeId = initialBadgeId,
                            // 10 minutes accredited -> a next-animal hint is shown.
                            loadAccreditedSeconds = { 600 },
                            onBack = {},
                        )
                    }
                }
            }
        }
        // Badges and accredited seconds load asynchronously; the card needs both.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasContentDescription(readyDescription, substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    private fun Rect.toDp() = Rect(left / DENSITY, top / DENSITY, right / DENSITY, bottom / DENSITY)

    private fun listBounds() = composeRule.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot.toDp()

    /**
     * Unclipped slot bounds: boundsInRoot is clipped to the list, which would make a
     * row cut off at the list's bottom edge look fully visible.
     */
    private fun SemanticsNode.unclippedDp(): Rect =
        Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat())).toDp()

    private fun slotBounds(name: String) = composeRule
        .onNode(hasContentDescription("$name, ", substring = true))
        .fetchSemanticsNode().unclippedDp()

    /** One BadgeRow: five square slots with 12 dp gaps, plus 6 dp vertical padding each side. */
    private fun rowHeight(listWidth: Float) = (listWidth - 4 * 12f) / 5f + 12f

    private fun assertCardIsFirstListItem(width: Dp, height: Dp) {
        setGuide(width, height)
        val card = composeRule.onNode(
            hasContentDescription("Next animal:", substring = true) and hasAnyAncestor(hasScrollAction()),
        ).fetchSemanticsNode().boundsInRoot.toDp()
        val list = listBounds()
        assertTrue(
            "next-animal card $card must be the first item inside the sticker list $list " +
                "at ${width.value}x${height.value} dp (L06)",
            abs(card.top - list.top) < 1f,
        )
    }

    @Test
    fun classALandscape_gridHasRoomForTwoStickerRows() {
        setGuide(CLASS_A_W, CLASS_A_H)
        val list = listBounds()
        val twoRows = 2 * rowHeight(list.width)
        assertTrue(
            "sticker list $list is ${list.height} dp tall; two full rows need $twoRows dp " +
                "at 731x411 dp with the real 24 dp + 24 dp system bars (L06)",
            list.height >= twoRows,
        )
    }

    @Test
    fun classALandscape_firstPaintShowsFullCardAndFirstRowPeeks() {
        // Lead decision (T06b): a full first row at first paint is impossible at 411 dp
        // (card ~99 dp + header ~100 dp + row 135.9 dp ~ 335 dp > ~278 dp list). The card
        // must stay fully visible, the list must start high, and row 0 must peek below.
        setGuide(CLASS_A_W, CLASS_A_H)
        val list = listBounds()
        assertTrue(
            "sticker list top ${list.top * DENSITY} px must be <= 310 px at 731x411 dp (L06)",
            list.top * DENSITY <= 310f,
        )
        val card = composeRule.onNode(
            hasContentDescription("Next animal:", substring = true) and hasAnyAncestor(hasScrollAction()),
        ).fetchSemanticsNode().unclippedDp()
        assertTrue(
            "next-animal card $card must be fully visible at first paint inside list $list (L06)",
            card.top >= list.top - 0.5f && card.bottom <= list.bottom + 0.5f,
        )
        // Forest Friends is first (nothing collected): row 0 starts with the tarsier.
        val firstSlots = composeRule
            .onAllNodes(hasContentDescription("Philippine tarsier, ", substring = true))
            .fetchSemanticsNodes()
        assertTrue(
            "first sticker row is not composed at all: list $list is too short to reach it (L06)",
            firstSlots.isNotEmpty(),
        )
        val firstSlot = firstSlots.first().unclippedDp()
        assertTrue(
            "first sticker row $firstSlot must peek into the list $list at first paint (L06)",
            firstSlot.top < list.bottom,
        )
    }

    @Test
    fun classALandscape_scrolledToGridShowsTwoFullRows() {
        // Land the list on Forest Friends row 1 (mouse-deer); the row after it must be fully visible too.
        setGuide(CLASS_A_W, CLASS_A_H, initialBadgeId = "mammal_mouse_deer", readyDescription = "Philippine mouse-deer, ")
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        val list = listBounds()
        val rowTop = slotBounds("Philippine mouse-deer").top - 6f
        val secondRowBottom = rowTop + 2 * rowHeight(list.width)
        assertTrue(
            "scrolled to the grid, two rows end at $secondRowBottom dp but list $list ends at " +
                "${list.bottom} dp (L06)",
            secondRowBottom <= list.bottom + 0.5f,
        )
    }

    @Test
    fun classALandscape_nextAnimalCardIsFirstListItem() = assertCardIsFirstListItem(CLASS_A_W, CLASS_A_H)

    @Test
    fun classBLandscape_nextAnimalCardIsFirstListItem() = assertCardIsFirstListItem(1158.dp, 725.dp)

    @Test
    fun portrait_nextAnimalCardIsFirstListItem() = assertCardIsFirstListItem(CLASS_A_H, CLASS_A_W)

    @Test
    fun scrollToBadgeLandsOnTheBadgeRow() {
        // Philippine mouse-deer is the 6th Forest Friend -> BadgeRow 1 of the first biome.
        // Once the list lands there the next-animal card is scrolled off, so wait on the target.
        setGuide(CLASS_A_W, CLASS_A_H, initialBadgeId = "mammal_mouse_deer", readyDescription = "Philippine mouse-deer, ")
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        val list = listBounds()
        val target = slotBounds("Philippine mouse-deer")
        assertTrue("target $target must be inside the list $list", target.top < list.bottom)
        assertTrue(
            "scroll-to-badge must land the target row at the list top: row top ${target.top}, " +
                "list top ${list.top} (expected the 6 dp row padding)",
            target.top - list.top in 0f..12f,
        )
    }

    private companion object {
        /** 420 dpi: the Class-A phone density the steward measured at. */
        const val DENSITY_DPI = 420
        const val DENSITY = DENSITY_DPI / 160f

        /** 1920 x 1080 px at 420 dpi = 731.43 x 411.43 dp. */
        val CLASS_A_W = (1920 / DENSITY).dp
        val CLASS_A_H = (1080 / DENSITY).dp

        /** 63 px status bar and 63 px navigation bar at 420 dpi. */
        val SYSTEM_BAR = 24.dp
    }
}
