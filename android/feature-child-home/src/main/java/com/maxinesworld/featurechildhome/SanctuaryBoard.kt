package com.maxinesworld.featurechildhome

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One place on Milo's home-building board. */
data class SanctuaryBoardCellUi(
    val piece: SanctuaryPieceUi,
    val isEarned: Boolean,
    val isNext: Boolean,
)

/**
 * Orders the visible sanctuary as a child-facing board: earned places first,
 * then the next unlock, then the remaining locked places.
 */
internal fun sanctuaryBoardCells(
    sanctuary: SanctuaryUi,
    orderedPieces: List<SanctuaryPieceUi>,
): List<SanctuaryBoardCellUi> {
    val pieces = orderedPieces.take(sanctuary.totalPieces.coerceAtLeast(0))
    val earnedCount = sanctuary.earnedPieces.coerceIn(0, pieces.size)
    val visibleById = sanctuary.visiblePieces.associateBy { it.id }

    return pieces.mapIndexed { index, catalogPiece ->
        SanctuaryBoardCellUi(
            piece = visibleById[catalogPiece.id] ?: catalogPiece,
            isEarned = index < earnedCount,
            isNext = index == earnedCount && sanctuary.nextPiece != null,
        )
    }
}

/** Upcoming plots the Home preview teases after the next unlock (T17 / V17). */
internal const val SANCTUARY_PREVIEW_UPCOMING = 2

/**
 * The Home preview of the board: every earned place, the next unlock, then at
 * most [SANCTUARY_PREVIEW_UPCOMING] upcoming plots. The full board lives in the
 * Sanctuary itself, so Home never shows a wall of locked places.
 */
internal fun sanctuaryPreviewCells(cells: List<SanctuaryBoardCellUi>): List<SanctuaryBoardCellUi> {
    val earned = cells.filter { it.isEarned }
    val rest = cells.filterNot { it.isEarned }
    val next = rest.filter { it.isNext }
    val upcoming = rest.filterNot { it.isNext }.take(SANCTUARY_PREVIEW_UPCOMING)
    return earned + next + upcoming
}

/** Board columns on Home: 3 from the 600 dp Narrow floor up, 2 on Compact. */
internal fun sanctuaryBoardColumnsFor(windowWidth: Dp): Int =
    if (windowWidth >= 600.dp) 3 else 2
