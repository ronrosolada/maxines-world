package com.maxinesworld.featurechildhome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import org.junit.Test

class SanctuaryBoardTest {
    private val pieces = listOf(
        SanctuaryPieceUi("meadow", "Sunny Meadow", "A bright place.", "meadow"),
        SanctuaryPieceUi("pond", "Little Pond", "A quiet pond.", "pond"),
        SanctuaryPieceUi("tree", "Story Tree", "A shady tree.", "tree"),
        SanctuaryPieceUi("nest", "Bird Nest", "A cozy home.", "nest"),
    )

    @Test
    fun `empty sanctuary shows first place as next and the rest locked`() {
        val cells = sanctuaryBoardCells(SanctuaryUi(totalPieces = pieces.size, nextPiece = pieces.first()), pieces)

        assertEquals(4, cells.size)
        assertTrue(cells.first().isNext)
        assertFalse(cells.first().isEarned)
        assertEquals("Sunny Meadow", cells.first().piece.name)
        assertTrue(cells.drop(1).all { !it.isEarned && !it.isNext })
    }

    @Test
    fun `earned places are shown before the next place`() {
        val sanctuary = SanctuaryUi(
            earnedPieces = 2,
            visiblePieces = pieces.take(2),
            nextPiece = pieces[2],
            totalPieces = pieces.size,
        )

        val cells = sanctuaryBoardCells(sanctuary, pieces)

        assertEquals(listOf(true, true, false, false), cells.map { it.isEarned })
        assertEquals(listOf(false, false, true, false), cells.map { it.isNext })
        assertEquals("Story Tree", cells[2].piece.name)
    }

    @Test
    fun `complete sanctuary has no next place`() {
        val sanctuary = SanctuaryUi(
            earnedPieces = pieces.size,
            visiblePieces = pieces,
            nextPiece = null,
            totalPieces = pieces.size,
        )

        val cells = sanctuaryBoardCells(sanctuary, pieces)

        assertTrue(cells.all { it.isEarned })
        assertTrue(cells.none { it.isNext })
        assertNull(cells.firstOrNull { it.isNext })
    }

    // T17 / L22 (F29, V17): the Home preview caps the board at earned + next + 2.
    private val twelve = (1..12).map { SanctuaryPieceUi("p$it", "Place $it", "Place $it.", "meadow") }

    @Test
    fun `preview of an empty sanctuary shows next plus two upcoming plots`() {
        val sanctuary = SanctuaryUi(nextPiece = twelve.first(), totalPieces = 12)

        val preview = sanctuaryPreviewCells(sanctuaryBoardCells(sanctuary, twelve))

        assertEquals(listOf("p1", "p2", "p3"), preview.map { it.piece.id })
        assertEquals(listOf(true, false, false), preview.map { it.isNext })
        assertTrue(preview.count { !it.isEarned } <= 4)
    }

    @Test
    fun `preview keeps every earned plot then next plus two upcoming`() {
        val sanctuary = SanctuaryUi(
            earnedPieces = 5,
            visiblePieces = twelve.take(5),
            nextPiece = twelve[5],
            totalPieces = 12,
        )

        val preview = sanctuaryPreviewCells(sanctuaryBoardCells(sanctuary, twelve))

        assertEquals((1..8).map { "p$it" }, preview.map { it.piece.id })
        assertEquals(5, preview.count { it.isEarned })
        assertEquals(3, preview.count { !it.isEarned })
    }

    @Test
    fun `preview of a complete sanctuary is every earned plot`() {
        val sanctuary = SanctuaryUi(earnedPieces = 12, visiblePieces = twelve, nextPiece = null, totalPieces = 12)

        val preview = sanctuaryPreviewCells(sanctuaryBoardCells(sanctuary, twelve))

        assertEquals(12, preview.size)
        assertTrue(preview.all { it.isEarned })
    }

    @Test
    fun `board is two columns below 600 dp and three at 600 dp and wider`() {
        assertEquals(2, sanctuaryBoardColumnsFor(411.dp))
        assertEquals(2, sanctuaryBoardColumnsFor(599.dp))
        assertEquals(3, sanctuaryBoardColumnsFor(600.dp))
        assertEquals(3, sanctuaryBoardColumnsFor(725.dp))
        assertEquals(3, sanctuaryBoardColumnsFor(731.dp))
        assertEquals(3, sanctuaryBoardColumnsFor(1158.dp))
    }
}
