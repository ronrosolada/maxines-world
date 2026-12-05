package com.maxinesworld.featurechildhome

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for the DESIGN.md §9 responsive Home breakpoint contract.
 */
class PlayroomHomeResponsiveLayoutTest {

    @Test
    fun widthClassesFollowResponsiveBreakpoints() {
        assertEquals(HomeWidthClass.Compact, homeWidthClassFor(360.dp))
        assertEquals(HomeWidthClass.Compact, homeWidthClassFor(599.dp))
        assertEquals(HomeWidthClass.Narrow, homeWidthClassFor(600.dp))
        assertEquals(HomeWidthClass.Narrow, homeWidthClassFor(720.dp))
        assertEquals(HomeWidthClass.Narrow, homeWidthClassFor(839.dp))
        assertEquals(HomeWidthClass.Medium, homeWidthClassFor(840.dp))
        assertEquals(HomeWidthClass.Medium, homeWidthClassFor(1099.dp))
        assertEquals(HomeWidthClass.Wide, homeWidthClassFor(1100.dp))
        assertEquals(HomeWidthClass.Wide, homeWidthClassFor(1200.dp))
    }

    @Test
    fun featureRowIsTwoColumnOnlyAtMediumAndNormalFontScale() {
        // Medium 840–1099 dp with fontScale < 1.3 -> two-column row
        assertTrue(shouldUseTwoColumnFeatureRow(840.dp, 1.0f))
        assertTrue(shouldUseTwoColumnFeatureRow(960.dp, 1.0f))
        assertTrue(shouldUseTwoColumnFeatureRow(1099.dp, 1.29f))

        // fontScale >= 1.3 -> stacked full width (never clip)
        assertFalse(shouldUseTwoColumnFeatureRow(840.dp, 1.3f))
        assertFalse(shouldUseTwoColumnFeatureRow(1099.dp, 1.3f))
        assertFalse(shouldUseTwoColumnFeatureRow(1100.dp, 1.3f))

        // Narrow & Compact -> stacked full width
        assertFalse(shouldUseTwoColumnFeatureRow(839.dp, 1.0f))
        assertFalse(shouldUseTwoColumnFeatureRow(720.dp, 1.0f))
        assertFalse(shouldUseTwoColumnFeatureRow(600.dp, 1.0f))
        assertFalse(shouldUseTwoColumnFeatureRow(360.dp, 1.0f))
    }

    @Test
    fun subjectGridColumnsMatchSection9AtNormalFontScale() {
        assertEquals(3, subjectGridColumns(840.dp, 1.0f))
        assertEquals(3, subjectGridColumns(1099.dp, 1.0f))
        assertEquals(2, subjectGridColumns(839.dp, 1.0f))
        assertEquals(2, subjectGridColumns(720.dp, 1.0f))
        assertEquals(2, subjectGridColumns(600.dp, 1.0f))
        assertEquals(1, subjectGridColumns(599.dp, 1.0f))
        assertEquals(1, subjectGridColumns(360.dp, 1.0f))
    }

    @Test
    fun subjectGridColumnsScaleDownSafelyAtLargeFontScales() {
        // fontScale >= 1.3: 2 columns at >= 720 dp, 1 column below 720 dp
        assertEquals(2, subjectGridColumns(1100.dp, 1.3f))
        assertEquals(2, subjectGridColumns(840.dp, 1.3f))
        assertEquals(2, subjectGridColumns(720.dp, 1.3f))
        assertEquals(1, subjectGridColumns(600.dp, 1.3f))
        assertEquals(1, subjectGridColumns(360.dp, 1.3f))

        // fontScale >= 1.8: 1 column everywhere
        assertEquals(1, subjectGridColumns(1100.dp, 1.8f))
        assertEquals(1, subjectGridColumns(840.dp, 1.8f))
        assertEquals(1, subjectGridColumns(720.dp, 1.8f))
        assertEquals(1, subjectGridColumns(360.dp, 2.0f))
    }
}
