package com.maxinesworld.featurechildhome

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.SanctuaryCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * T17 / L22 (F29, V17), L23 (F33) — shot 41 showed eleven grey `Locked` tiles
 * and three button systems in one Home sanctuary card. The preview is rendered
 * at the device's real density (no Density override, no inset consumption): it
 * is a card inside the Home scroll body, so its width is the only window input.
 */
class SanctuaryPreviewTeaserTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val pieces = SanctuaryCatalog.pieces.take(12).map { piece ->
        SanctuaryPieceUi(
            id = piece.id,
            name = piece.name,
            description = piece.description,
            iconKey = piece.iconKey,
            residentWildlife = piece.residentWildlife,
            funFact = piece.funFact,
        )
    }

    private fun sanctuary(earned: Int) = SanctuaryUi(
        earnedPieces = earned,
        visiblePieces = pieces.take(earned),
        nextPiece = pieces.getOrNull(earned),
        totalPieces = 12,
    )

    private fun setPreview(width: Dp, earned: Int) {
        composeRule.setContent {
            MaxinesWorldTheme {
                Box(Modifier.width(width).verticalScroll(rememberScrollState())) {
                    SanctuaryPreview(
                        sanctuary = sanctuary(earned),
                        questTotal = 4,
                        onTreatShopClick = {},
                        // The Home caller's rule (T17): 3 columns at >= 600 dp, 2 below.
                        boardColumns = if (width >= 600.dp) 3 else 2,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun nonEarnedTiles(): Int = composeRule.onAllNodes(
        hasContentDescription("Next reward:", substring = true) or
            hasContentDescription("Coming soon:", substring = true) or
            hasContentDescription("locked place", substring = true),
    ).fetchSemanticsNodes().size

    private fun heightDp(node: SemanticsNodeInteraction): Float =
        node.getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }

    /** Writes real pixel bounds + a screenshot beside the shots set (evidence, not inference). */
    private fun recordMeasurements(label: String, nodes: Map<String, SemanticsNodeInteraction>): String {
        val density = composeRule.activity.resources.displayMetrics.density
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val lines = mutableListOf(
            "label=$label density=$density " +
                "window=${(root.right - root.left).value.dpToPx(density)}x" +
                "${(root.bottom - root.top).value.dpToPx(density)} px",
        )
        nodes.forEach { (name, node) ->
            val b = node.getUnclippedBoundsInRoot()
            lines += "$name dp=[${b.left.value},${b.top.value}][${b.right.value},${b.bottom.value}] " +
                "px=[${b.left.value.dpToPx(density)},${b.top.value.dpToPx(density)}]" +
                "[${b.right.value.dpToPx(density)},${b.bottom.value.dpToPx(density)}] " +
                "h=${(b.bottom - b.top).value}dp"
        }
        val text = lines.joinToString("\n")
        val dir = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .targetContext.getExternalFilesDir(null)
        if (dir != null) {
            java.io.File(dir, "$label.txt").writeText(text)
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .uiAutomation.takeScreenshot()
                ?.let { bitmap ->
                    java.io.File(dir, "$label.png").outputStream().use {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
        }
        return text
    }

    private fun Float.dpToPx(density: Float): Int = (this * density).toInt()

    @Test
    fun emptySanctuaryShowsAtMostFourNonEarnedTilesAndNoPadlocks() {
        setPreview(width = 725.dp, earned = 0)

        val next = composeRule.onNodeWithContentDescription("Next reward:", substring = true)
        val teasers = (0 until 2).map { i ->
            composeRule.onAllNodes(hasContentDescription("Coming soon:", substring = true))[i]
        }
        val measurements = recordMeasurements(
            "t17-preview-725x1158",
            linkedMapOf(
                "next" to next,
                "teaser1" to teasers[0],
                "teaser2" to teasers[1],
            ),
        )
        val tiles = nonEarnedTiles()
        assertTrue("Expected <= 4 non-earned tiles in the Home preview, found $tiles\n$measurements", tiles <= 4)
        composeRule.onAllNodesWithText("Locked").assertCountEquals(0)
        // Three cells across the 725 dp card, each with its own column.
        val lefts = (listOf(next) + teasers).map { it.getUnclippedBoundsInRoot().left.value }.distinct()
        assertEquals("Expected 3 columns, got $lefts\n$measurements", 3, lefts.size)
    }

    @Test
    fun partlyBuiltSanctuaryKeepsEarnedPlotsAndCapsTheRest() {
        setPreview(width = 411.dp, earned = 3)

        pieces.take(3).forEach { piece ->
            composeRule.onNodeWithContentDescription("${piece.name}, place added", substring = true)
                .performScrollTo().assertIsDisplayed()
        }
        val tiles = nonEarnedTiles()
        assertTrue("Expected <= 4 non-earned tiles with 3 earned, found $tiles", tiles <= 4)
        // Compact width: earned 3 + next + 2 teasers = 6 cells in 3 rows of 2.
        val next = composeRule.onNodeWithContentDescription("Next reward:", substring = true)
        val teasers = (0 until 2).map { i ->
            composeRule.onAllNodes(hasContentDescription("Coming soon:", substring = true))[i]
        }
        val previewCellLefts = composeRule.onAllNodes(
            hasContentDescription("place added", substring = true) or
                hasContentDescription("Next reward:", substring = true) or
                hasContentDescription("Coming soon:", substring = true),
        ).fetchSemanticsNodes().map { it.boundsInRoot.left }
        assertEquals(
            "Compact board should be 2 columns, got lefts $previewCellLefts",
            2,
            previewCellLefts.distinct().size,
        )
        assertEquals(
            "Compact board should stack 6 cells into 3 rows, got lefts $previewCellLefts",
            3,
            previewCellLefts.distinct().let { previewCellLefts.size / it.size },
        )
        recordMeasurements(
            "t17-preview-411x731",
            linkedMapOf("next" to next, "teaser1" to teasers[0], "teaser2" to teasers[1]),
        )
    }

    @Test
    fun visitAndJournalUseR01ButtonsAtLeast48dpTall() {
        setPreview(width = 725.dp, earned = 2)

        val visit = composeRule.onNode(hasText("Visit Sanctuary / Bisitahin ang Santuwaryo", substring = true) and hasClickAction())
            .performScrollTo()
        val journal = composeRule.onNode(hasText("Ranger Journal / Talaan ng Ranger", substring = true) and hasClickAction())
            .performScrollTo()
        val measurements = recordMeasurements("t17-buttons-725x1158", linkedMapOf("visit" to visit, "journal" to journal))
        val visitH = heightDp(visit)
        val journalH = heightDp(journal)
        assertTrue("Visit button $visitH dp < 48 dp\n$measurements", visitH >= 48f)
        assertTrue("Journal button $journalH dp < 48 dp\n$measurements", journalH >= 48f)
        // R01 PlayPrimaryButton is a fixed 65 dp tactile button with a 5 dp lip;
        // MaxinesPrimaryButton is 56 dp. R01 PlaySecondaryButton is >= 56 dp;
        // the raw OutlinedButton was 52 dp.
        assertEquals("Visit is not R01 PlayPrimaryButton (65 dp)", 65f, visitH, 0.6f)
        assertTrue("Journal is not R01 PlaySecondaryButton (>= 56 dp): $journalH dp", journalH >= 55.5f)
    }

    @Test
    fun earnedAndNextPlotsStillOpenTheirDetailDialog() {
        setPreview(width = 725.dp, earned = 1)

        composeRule.onNodeWithContentDescription("${pieces[0].name}, place added", substring = true)
            .performScrollTo().performClick()
        composeRule.onNode(isDialog()).assertIsDisplayed()
        composeRule.onNodeWithText("Sanctuary Habitat • Unlocked").assertIsDisplayed()
        composeRule.onNode(hasText("Close") and hasClickAction()).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(isDialog()).assertCountEquals(0)

        composeRule.onNodeWithContentDescription("Next reward: ${pieces[1].name}.", substring = true)
            .performScrollTo().performClick()
        composeRule.onNodeWithText("Next Habitat Unlock").assertIsDisplayed()
    }
}
