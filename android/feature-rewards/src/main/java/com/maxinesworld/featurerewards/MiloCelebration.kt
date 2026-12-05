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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*
import kotlin.math.*

/**
 * Neutral reward reveal celebration overlay (confetti, biome halo ring, and
 * 6 orbiting sparkles). Respects [LocalAnimationsDisabled] — snaps with no motion.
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

    // ── Bouncy entry ──
    val entryScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (reduceMotion) snap()
        else tween(durationMillis = 800, easing = EaseOutBack),
        label = "celebrationEntry",
    )
    val entryAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (reduceMotion) snap() else tween(400, easing = LinearEasing),
        label = "celebrationEntryAlpha",
    )

    // ── Sparkle orbit angle ──
    val sparkleAngle by if (reduceMotion) remember { mutableStateOf(0f) } else rememberInfiniteTransition(label = "celebrationSparkle").let { t ->
        t.animateFloat(0f, 360f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), "spin")
    }.let { s -> s as State<Float>; s }

    // Confetti fall (light — 8 particles for cheap draw)
    val confettiFall by if (reduceMotion) remember { mutableStateOf(0f) } else rememberInfiniteTransition(label = "celebrationConfetti").let { t ->
        t.animateFloat(0f, 800f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), "fall")
    }.let { s -> s as State<Float>; s }

    val confettiColors = listOf(Coral, SunshineGold, SkyBlue, StoryPurple, LeafGreen, VillageTeal, Coral, SkyBlue)

    Box(modifier, contentAlignment = Alignment.Center) {
        // Confetti behind (subtle)
        if (!reduceMotion) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                repeat(8) { i ->
                    val baseX = (w * (0.08f + i * 0.12f)) % w
                    val drift = sin((confettiFall / 200f) + i) * 18f
                    val x = (baseX + drift).coerceIn(0f, w)
                    val y = ((i * 90f + confettiFall) % (h + 60f)) - 30f
                    val r = 3.5f + (i % 3) * 1.2f
                    drawCircle(confettiColors[i % confettiColors.size].copy(alpha = 0.62f), radius = r, center = Offset(x, y))
                }
            }
        }

        // Neutral celebration halo ring around the revealed sticker
        Canvas(
            Modifier
                .fillMaxSize()
                .alpha(entryAlpha)
                .graphicsLayer {
                    scaleX = entryScale
                    scaleY = entryScale
                }
        ) {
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

        // Orbiting sparkles as overlay (cheap — 6 small stars; static when reduced motion)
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

// easeOutBack matching the JS engine's easeFns.easeOutBack
private val EaseOutBack = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)
