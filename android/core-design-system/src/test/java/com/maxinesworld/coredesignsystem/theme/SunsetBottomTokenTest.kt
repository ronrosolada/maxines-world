package com.maxinesworld.coredesignsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L31 (V1, T26) — the Playroom backdrop ran `GoldTop` -> `GoldMid` -> `Coral` at 1.0f, so the
 * bottom third of Home, Collection, Lessons, Arena and Auth burned salmon and fought the beige
 * sticker tiles and the coral Filipino speech bubble. `Coral` cannot simply be shifted because it
 * is also the brand accent (text, focus rings, badges, confetti), so the backdrop needs its own
 * softer stop: [PlayroomColors.SunsetBottom].
 *
 * This test pins both halves of that contract: the new token's value, and that `Coral` itself did
 * not move. It also proves the acceptance line "text/card contrast ratios unchanged or improved"
 * by comparing every ink token that sits on the backdrop against the old and the new stop.
 */
class SunsetBottomTokenTest {

    @Test
    fun sunsetBottomIsTheApricotPeachStop() {
        assertEquals(
            "T26: PlayroomColors.SunsetBottom must be the softened 0xFFF6A88A stop",
            Color(0xFFF6A88A),
            PlayroomColors.SunsetBottom,
        )
    }

    @Test
    fun sunsetBottomIsDistinctFromTheBrandCoral() {
        // Same hue family, clearly lighter: enough separation that the backdrop reads as a
        // warm sunset rather than as the accent fill.
        assertTrue(
            "SunsetBottom must not be Coral, or the gradient is unchanged",
            PlayroomColors.SunsetBottom != Coral,
        )
        val ratio = contrastRatio(PlayroomColors.SunsetBottom, Coral)
        assertTrue(
            "SunsetBottom vs Coral contrast was %.2f:1; expected at least 1.20:1".format(ratio),
            ratio >= 1.20,
        )
    }

    @Test
    fun coralStaysTheBrandAccent() {
        assertEquals("Coral is the brand accent and must not move", Color(0xFFF47C6B), Coral)
        assertEquals("legacy Orange40 alias must still track Coral", Coral, Orange40)
        assertEquals("legacy BahayNgKuwentoBlue alias must still track Coral", Coral, BahayNgKuwentoBlue)
        assertEquals("OnCoral must stay the accessible companion of Coral", Color(0xFF3D1109), OnCoral)
    }

    @Test
    fun inkContrastOnTheSunsetStopIsUnchangedOrImproved() {
        // Every ink token that renders directly on the backdrop gradient.
        listOf(
            "Ink" to Ink,
            "BrandLabel" to PlayroomColors.BrandLabel,
            "Muted" to PlayroomColors.Muted,
            "OnCoral" to OnCoral,
            "DeepNight" to DeepNight,
        ).forEach { (name, ink) ->
            val before = contrastRatio(ink, Coral)
            val after = contrastRatio(ink, PlayroomColors.SunsetBottom)
            assertTrue(
                "$name on the backdrop was %.2f:1 and is now %.2f:1 — must not regress".format(before, after),
                after >= before - 0.01,
            )
        }
    }

    private fun contrastRatio(first: Color, second: Color): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }

        return 0.2126 * linear(color.red) +
            0.7152 * linear(color.green) +
            0.0722 * linear(color.blue)
    }
}
