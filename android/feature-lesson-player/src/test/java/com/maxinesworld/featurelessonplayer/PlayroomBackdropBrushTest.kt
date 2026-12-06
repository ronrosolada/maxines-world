package com.maxinesworld.featurelessonplayer

import androidx.compose.ui.graphics.Brush
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * L31 (V1, T26) — [playroomBackdropBrush] is the single gold-to-sunset backdrop used by the
 * Lessons list, the full-screen lesson player and the Assessment Arena. It must keep exactly
 * three stops at 0f / 0.4f / 1f and end on the softened [PlayroomColors.SunsetBottom], not on
 * the brand accent `Coral`.
 *
 * Compose's LinearGradient implements data equality over its colours, stops, start, end and
 * tile mode, so comparing against the expected brush pins the whole gradient — including the
 * stop positions, which is what "no new gradient stops" means.
 */
class PlayroomBackdropBrushTest {

    @Test
    fun backdropEndsOnTheSunsetStop() {
        val expected = Brush.verticalGradient(
            0f to PlayroomColors.GoldTop,
            0.4f to PlayroomColors.GoldMid,
            1f to PlayroomColors.SunsetBottom,
        )
        assertEquals(
            "Lessons/Arena backdrop must run GoldTop -> GoldMid(0.4) -> SunsetBottom(1.0)",
            expected,
            playroomBackdropBrush(),
        )
    }
}
