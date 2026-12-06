package com.maxinesworld.app

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
 * into the list as its first item.
 *
 * Every assertion reads in dp (density 1, so 1 px per dp).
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
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1f)) {
                MaxinesWorldTheme {
                    // The viewport under test is the full 731 x 411 dp; the emulator's own
                    // system bars (px, read as dp under the 1x density) must not shrink it.
                    Box(
                        Modifier
                            .requiredSize(width = width, height = height)
                            .consumeWindowInsets(WindowInsets.safeDrawing),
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

    private fun listBounds() = composeRule.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot

    private fun slotBounds(name: String) = composeRule
        .onNode(hasContentDescription("$name, ", substring = true))
        .fetchSemanticsNode().boundsInRoot

    private fun assertCardIsFirstListItem(width: Dp, height: Dp) {
        setGuide(width, height)
        val card = composeRule.onNode(
            hasContentDescription("Next animal:", substring = true) and hasAnyAncestor(hasScrollAction()),
        ).fetchSemanticsNode().boundsInRoot
        val list = listBounds()
        assertTrue(
            "next-animal card $card must be the first item inside the sticker list $list " +
                "at ${width.value}x${height.value} dp (L06)",
            abs(card.top - list.top) < 1f,
        )
    }

    @Test
    fun classALandscape_gridHasRoomForTwoStickerRows() {
        setGuide(731.dp, 411.dp)
        val list = listBounds()
        // Five square slots with 12 dp gaps, plus 6 dp vertical padding on each BadgeRow.
        val rowHeight = (list.width - 4 * 12f) / 5f + 12f
        // Forest Friends is first (nothing collected): row 0 starts with the tarsier.
        val firstSlots = composeRule
            .onAllNodes(hasContentDescription("Philippine tarsier, ", substring = true))
            .fetchSemanticsNodes()
        assertTrue(
            "first sticker row is not composed at all: list $list is too short to reach it (L06)",
            firstSlots.isNotEmpty(),
        )
        val firstSlot = firstSlots.first().boundsInRoot
        assertTrue(
            "first sticker row top ${firstSlot.top} must be inside the 411 dp viewport (L06)",
            firstSlot.top >= 0f && firstSlot.top < 411f,
        )
        assertTrue(
            "sticker list height ${list.height} dp must fit >= 2 rows (${2 * rowHeight} dp) at 731x411 (L06)",
            list.height >= 2 * rowHeight,
        )
    }

    @Test
    fun classALandscape_nextAnimalCardIsFirstListItem() = assertCardIsFirstListItem(731.dp, 411.dp)

    @Test
    fun classBLandscape_nextAnimalCardIsFirstListItem() = assertCardIsFirstListItem(1158.dp, 725.dp)

    @Test
    fun portrait_nextAnimalCardIsFirstListItem() = assertCardIsFirstListItem(411.dp, 731.dp)

    @Test
    fun scrollToBadgeLandsOnTheBadgeRow() {
        // Philippine mouse-deer is the 6th Forest Friend -> BadgeRow 1 of the first biome.
        // Once the list lands there the next-animal card is scrolled off, so wait on the target.
        setGuide(731.dp, 411.dp, initialBadgeId = "mammal_mouse_deer", readyDescription = "Philippine mouse-deer, ")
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
}
