package com.maxinesworld.featurerewards

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*
import kotlin.math.*

/**
 * T32 / L37 (V14): how long the reveal celebration runs before it settles.
 * One shot, not a loop — an already-earned sticker must stop recomposing.
 */
internal const val BADGE_REVEAL_BURST_MS = 1800

/**
 * Neutral reward reveal celebration overlay (confetti, biome halo ring, and
 * 6 orbiting sparkles). Respects [LocalAnimationsDisabled] — snaps with no motion.
 *
 * The confetti and the sparkle orbit used to come from `rememberInfiniteTransition`,
 * so the reveal never terminated. Both are now driven by one [Animatable] that
 * runs 0f → 1f once over [BADGE_REVEAL_BURST_MS] and then settles back to `0f`:
 * the confetti falls and fades out, the sparkles make one revolution and hold
 * still, and the halo ring is a static draw at every value of the burst.
 *
 * Kept under the existing [MiloCelebration] symbol to avoid cross-module churn.
 */
@Composable
fun MiloCelebration(
    badgeBiomeColor: Color,
    isMilestone: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalAnimationsDisabled.current

    // ── One-shot burst: 0f → 1f over 1.8 s, then settle back to 0f ──
    val burst = remember { Animatable(0f) }
    var bursting by remember { mutableStateOf(false) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            bursting = false
            burst.snapTo(0f)
        } else {
            bursting = true
            burst.snapTo(0f)
            burst.animateTo(1f, tween(BADGE_REVEAL_BURST_MS, easing = LinearEasing))
            bursting = false
            burst.snapTo(0f)
        }
    }
    val progress = if (bursting) burst.value else 0f

    // Confetti falls over the burst and fades out as it lands.
    val confettiFall = progress * 800f
    val confettiAlpha = 0.62f * (1f - progress)
    // One revolution during the burst; 360° is the same star layout as 0°, so
    // the settled frame is visually identical to where the loop used to stop.
    val sparkleAngle = 360f * progress

    val confettiColors = listOf(Coral, SunshineGold, SkyBlue, StoryPurple, LeafGreen, VillageTeal, Coral, SkyBlue)

    Box(modifier, contentAlignment = Alignment.Center) {
        // Confetti behind (subtle, until the burst lands)
        if (!reduceMotion && bursting) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                repeat(8) { i ->
                    val baseX = (w * (0.08f + i * 0.12f)) % w
                    val drift = sin((confettiFall / 200f) + i) * 18f
                    val x = (baseX + drift).coerceIn(0f, w)
                    val y = ((i * 90f + confettiFall) % (h + 60f)) - 30f
                    val r = 3.5f + (i % 3) * 1.2f
                    drawCircle(confettiColors[i % confettiColors.size].copy(alpha = confettiAlpha), radius = r, center = Offset(x, y))
                }
            }
        }

        // Neutral celebration halo ring around the revealed sticker.
        // T32: the entry scale/alpha that used to wrap this draw were
        // animateFloatAsState(targetValue = 1f) — a constant target that never
        // animated. The ring is drawn at its settled size from the first frame,
        // which is exactly what the child saw before.
        Canvas(Modifier.fillMaxSize()) {
            val outerR = size.minDimension / 2f * 0.72f
            val innerR = size.minDimension / 2f * 0.60f
            drawCircle(
                color = badgeBiomeColor.copy(alpha = if (isMilestone) 0.16f else 0.10f),
                radius = outerR,
                center = center,
            )
            drawCircle(
                color = if (isMilestone) VillageTeal.copy(alpha = 0.45f) else badgeBiomeColor.copy(alpha = 0.35f),
                radius = innerR,
                center = center,
                style = Stroke(width = if (isMilestone) 3.dp.toPx() else 2.dp.toPx()),
            )
        }

        // Orbiting sparkles as overlay (cheap — 6 small stars; still at rest)
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f * 0.88f
            val cx = size.width / 2f
            val cy = size.height / 2f
            repeat(6) { i ->
                val ang = Math.toRadians((sparkleAngle + i * 60.0))
                val x = cx + r * cos(ang).toFloat()
                val y = cy + r * sin(ang).toFloat()
                drawStarStroked(x, y, outerR = 7f, innerR = 3.2f, fill = badgeBiomeColor, stroke = Color(0xFF7A3B00), strokeWidth = 1.1f)
            }
        }
    }
}

private fun DrawScope.drawStarStroked(x: Float, y: Float, outerR: Float, innerR: Float, fill: Color, stroke: Color, strokeWidth: Float) {
    val path = Path()
    val points = 5
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerR else innerR
        val a = Math.toRadians(-90.0 + i * 180.0 / points)
        val px = x + r * cos(a).toFloat()
        val py = y + r * sin(a).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = strokeWidth))
}
