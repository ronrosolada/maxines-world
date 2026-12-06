package com.maxinesworld.featurerewards

import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.windowProfileForWidth
import org.junit.Assert.assertEquals
import org.junit.Test

/** L14 (T15): field-guide columns follow the shared WindowProfile ladder. */
class FieldGuideColumnsTest {

    private fun columnsAt(widthDp: Int) = fieldGuideColumnsFor(windowProfileForWidth(widthDp.dp))

    @Test
    fun compactIsThreeColumns() {
        assertEquals(3, columnsAt(411))
        assertEquals(3, columnsAt(599))
    }

    @Test
    fun narrowAndMediumAreFiveColumns() {
        assertEquals(5, columnsAt(600))
        assertEquals(5, columnsAt(725))
        assertEquals(5, columnsAt(731))
        assertEquals(5, columnsAt(1099))
    }

    @Test
    fun wideIsSevenColumns() {
        assertEquals(7, columnsAt(1100))
        assertEquals(7, columnsAt(1158))
        assertEquals(7, columnsAt(1280))
    }
}
