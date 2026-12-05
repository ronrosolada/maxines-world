package com.maxinesworld.featurerewards

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.maxinesworld.coremodel.BadgeBiome
import com.maxinesworld.coremodel.CollectibleBadge
import com.maxinesworld.coredesignsystem.components.*
import com.maxinesworld.coredesignsystem.theme.*

/**
 * Pokémon-style badge card — silhouette until earned, full color when collected.
 */
@Composable
fun BadgeCard(
    badge: CollectibleBadge,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val biome = BadgeBiome.fromId(badge.biome)
    val accentColor = Color(biome.colorHex)
    val stateLabel = if (badge.isCollected) "Collected" else "Undiscovered"

    Card(
        modifier
            .clickable(enabled = badge.isCollected, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "${badge.name}, $stateLabel"
                if (badge.isCollected) role = Role.Button
            },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (badge.isCollected) accentColor.copy(alpha = 0.1f)
                else Color.Black.copy(alpha = 0.04f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (badge.isCollected) 4.dp else 0.dp)
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Badge token
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                if (badge.isCollected) {
                    // Earned: colorful + scalloped glow
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(accentColor.copy(alpha = 0.2f), radius = size.minDimension / 2)
                        drawCircle(accentColor.copy(alpha = 0.08f), radius = size.minDimension / 2.3f)
                    }
                    BadgeArtwork(
                        badge = badge,
                        modifier = Modifier.size(56.dp),
                        fallbackTint = accentColor,
                    )
                } else {
                    // Locked: dark silhouette token — no emoji
                    Canvas(Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2
                        drawCircle(Color.Black.copy(alpha = 0.2f), radius = r * 0.9f)
                        drawCircle(Color.Black.copy(alpha = 0.35f), radius = r, style = Stroke(width = 2.5f))
                        // Mystery paw shape
                        val paw = Path().apply {
                            moveTo(r, r * 0.4f)
                            // Main pad
                            addOval(Rect(r * 0.55f, r * 0.5f, r * 1.45f, r * 1.3f))
                        }
                        drawPath(paw, Color.Black.copy(alpha = 0.12f))
                    }
                    Icon(Icons.Default.Lock, "Undiscovered", tint = Color.Black.copy(alpha = 0.18f),
                        modifier = Modifier.size(20.dp).align(Alignment.Center))
                }
            }
            Spacer(Modifier.height(8.dp))

            if (badge.isCollected) {
                // Earned: show title and name
                Text(badge.title, style = PlayType.LabelS, color = Ink,
                    textAlign = TextAlign.Center, maxLines = 2)
                Text(badge.name, style = PlayType.LabelXS.copy(fontSize = 11.sp), color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center, maxLines = 1)
            } else {
                // Locked: "Undiscovered"
                Text("???", style = PlayType.LabelS, color = PlayroomColors.StickerLockedText,
                    textAlign = TextAlign.Center)
                Text("Undiscovered", style = PlayType.LabelXS.copy(fontSize = 11.sp), color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

/**
 * Expanded badge detail — only accessible for earned badges.
 */
@Composable
fun BadgeDetailSheet(badge: CollectibleBadge, onDismiss: () -> Unit) {
    val biome = BadgeBiome.fromId(badge.biome)
    val accentColor = Color(biome.colorHex)

    HeroCard(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        contentPadding = PaddingValues(24.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Cream)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Ink, modifier = Modifier.size(24.dp))
                }
            }
            if (badge.isCollected) {
                BadgeFlipCard(
                    badge = badge,
                    accentColor = accentColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp),
                )
            } else {
                Box(
                    Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(PlayroomColors.StickerLockedStart),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Lock,
                        "Locked",
                        tint = PlayroomColors.StickerLockedText,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (badge.isCollected) {
                Text(badge.title, style = PlayType.CardTitle, color = Ink, textAlign = TextAlign.Center)
                Text(badge.name, style = PlayType.Body, color = PlayroomColors.Muted)
            } else {
                Text("Undiscovered Animal", style = PlayType.CardTitleS, color = Ink)
                Text("Complete the Wildlife Expedition to reveal!", style = PlayType.BodyS, color = PlayroomColors.Muted)
            }
            Spacer(Modifier.height(12.dp))
            if (badge.isCollected) {
                Text(
                    "Tap the card to flip it and meet the real animal.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text("${biome.displayName} • ${biome.description}", style = PlayType.BodyS, color = PlayroomColors.Muted)
                Spacer(Modifier.height(12.dp))
                AssistChip(onClick = {}, label = { Text("Collected!", fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Star, null, tint = SunshineGold, modifier = Modifier.size(18.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SunshineGold.copy(alpha = 0.15f)))
            } else {
                Text("Complete one module in each subject today to earn this badge.", fontSize = 14.sp,
                    color = Ink.copy(alpha = 0.5f), textAlign = TextAlign.Center)
            }
        }
    }
}
