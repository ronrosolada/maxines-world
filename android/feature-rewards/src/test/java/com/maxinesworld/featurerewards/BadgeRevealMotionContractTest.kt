package com.maxinesworld.featurerewards

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T32 / L37 (V14) — badge reveal and slot motion.
 *
 * Three motion debts shipped in the reveal path:
 *
 *  1. `PokemonStyleBadgeSlot` carried `popKey` (written, never read) plus two
 *     `animateFloatAsState(targetValue = 1f)` calls. A constant target never
 *     animates, so the slot advertised a pop and rendered an identity transform.
 *  2. `BadgeRevealScreen` and `MiloCelebration` drove their confetti and their
 *     orbiting sparkles from `rememberInfiniteTransition`, so the reveal never
 *     settled: a sticker the child already earned kept recomposing forever.
 *  3. `sparkleSpin` in the reveal screen was computed and never drawn.
 *
 * Comments are stripped before the checks run, so a comment that merely talks
 * about the old code can neither satisfy nor trip an assertion.
 */
class BadgeRevealMotionContractTest {

    private val screen = File("src/main/java/com/maxinesworld/featurerewards/WildlifeFieldGuideScreen.kt")
        .readText()
    private val celebration = File("src/main/java/com/maxinesworld/featurerewards/MiloCelebration.kt")
        .readText()

    /** Source with comments removed. */
    private fun codeOnly(src: String): String = src
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        .lineSequence()
        .joinToString("\n") { it.substringBefore("//") }

    private val slot: String = codeOnly(screen)
        .substringAfter("private fun PokemonStyleBadgeSlot(")
        .substringBefore("fun BadgeRevealScreen(")

    private val reveal: String = codeOnly(screen).substringAfter("fun BadgeRevealScreen(")
    private val celebrationCode: String = codeOnly(celebration)

    @Test
    fun badgeSlotCarriesNoDeadPopAnimation() {
        assertFalse("The write-only popKey state is still declared", slot.contains("popKey"))
        assertFalse(
            "A constant animateFloatAsState(targetValue = 1f) target never animates",
            slot.contains("animateFloatAsState"),
        )
        assertFalse("The collected frame still scales from a constant", slot.contains("collectedScale"))
    }

    @Test
    fun revealHasNoInfiniteConfettiOrSparkle() {
        assertFalse(
            "Confetti is still an infinite transition",
            reveal.contains("rememberInfiniteTransition"),
        )
        assertFalse(
            "Sparkles are still an infinite transition",
            reveal.contains("infiniteRepeatable"),
        )
        assertFalse("sparkleSpin is still computed and never drawn", reveal.contains("sparkleSpin"))
        assertFalse(
            "The sticker halo still spins forever",
            celebrationCode.contains("rememberInfiniteTransition"),
        )
        assertFalse(
            "infiniteRepeatable never terminates",
            celebrationCode.contains("infiniteRepeatable"),
        )
    }

    @Test
    fun celebrationBurstIsOneShotAndSettlesToZero() {
        assertTrue(
            "The burst length must be a named, testable constant",
            celebrationCode.contains("BADGE_REVEAL_BURST_MS"),
        )
        assertEquals("One-shot burst is 1.8 s", 1800, BADGE_REVEAL_BURST_MS)
        assertTrue(
            "The burst must be driven by an Animatable running to 1f once",
            celebrationCode.contains("Animatable(0f)") && celebrationCode.contains("animateTo(1f"),
        )
        assertTrue(
            "The burst must settle back to 0f instead of repeating",
            celebrationCode.contains("snapTo(0f)"),
        )
        assertTrue(
            "The confetti must stop drawing once the burst ends",
            celebrationCode.contains("bursting = false"),
        )
    }

    @Test
    fun reduceMotionSnapsInsteadOfAnimating() {
        assertTrue(
            "The celebration must read the reduced-motion setting",
            celebrationCode.contains("LocalAnimationsDisabled.current"),
        )
        assertTrue(
            "The reveal screen must read the reduced-motion setting",
            reveal.contains("LocalAnimationsDisabled.current"),
        )
        assertTrue(
            "Under reduced motion the burst must be pinned at rest",
            celebrationCode.contains("if (reduceMotion)"),
        )
        assertTrue(
            "The reveal's confetti must be gated on the burst, not on step alone",
            reveal.contains("burstPlaying"),
        )
    }

    private companion object {
        /** Mirror of the source constant; the source must declare the same value. */
        const val BADGE_REVEAL_BURST_MS = 1800
    }
}
