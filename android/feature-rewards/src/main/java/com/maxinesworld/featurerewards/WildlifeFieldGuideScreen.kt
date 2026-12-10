package com.maxinesworld.featurerewards

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FlutterDash
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.maxinesworld.coremodel.BadgeBiome
import com.maxinesworld.coremodel.CollectibleBadge
import com.maxinesworld.coredesignsystem.WindowProfile
import com.maxinesworld.coredesignsystem.components.*
import com.maxinesworld.coredesignsystem.windowProfileForWidth
import com.maxinesworld.coredesignsystem.theme.*

private sealed interface FieldGuideItem {
    val key: String

    data class Header(val biome: BadgeBiome) : FieldGuideItem {
        override val key: String = "header_${biome.name.lowercase()}"
    }

    data class BadgeRow(
        val biome: BadgeBiome,
        val rowIndex: Int,
        val badges: List<CollectibleBadge>,
    ) : FieldGuideItem {
        override val key: String = "badges_${biome.name.lowercase()}_$rowIndex"
    }

    data class Spacer(val biome: BadgeBiome) : FieldGuideItem {
        override val key: String = "spacer_${biome.name.lowercase()}"
    }
}

/**
 * L14: sticker columns follow the shared width ladder instead of a fixed five,
 * so tiles stay a readable size from a 411 dp phone to a 1158 dp tablet.
 */
internal fun fieldGuideColumnsFor(profile: WindowProfile): Int = when (profile) {
    WindowProfile.COMPACT -> 3
    WindowProfile.NARROW, WindowProfile.MEDIUM -> 5
    WindowProfile.EXPANDED, WindowProfile.LARGE_TABLET -> 7
}

/** L14: artwork scales with its tile instead of a fixed 56/64 dp. */
private const val COLLECTED_ART_FRACTION = 0.62f
private const val NEXT_ART_FRACTION = 0.58f

/**
 * Header glyph for a biome section (L15/F21). Exhaustive on purpose: a new
 * [BadgeBiome] must fail compilation here rather than silently reuse an icon.
 */
internal fun biomeHeaderIcon(biome: BadgeBiome): ImageVector = when (biome) {
    BadgeBiome.FOREST_FRIENDS -> Icons.Rounded.Park
    BadgeBiome.SKY_SCOUTS -> Icons.Rounded.FlutterDash
    BadgeBiome.SONGBIRD_GROVE -> Icons.Rounded.MusicNote
    BadgeBiome.RIVER_GUARDIANS -> Icons.Rounded.Water
    BadgeBiome.CREEK_CORAL -> Icons.Rounded.Waves
    BadgeBiome.MILESTONE -> Icons.Rounded.EmojiEvents
}

internal fun orderBiomesWithCollectedFirst(
    allBadges: List<CollectibleBadge>,
): List<BadgeBiome> = BadgeBiome.entries.sortedWith(
    compareByDescending<BadgeBiome> { biome ->
        allBadges.count { badge ->
            badge.isCollected && BadgeBiome.fromId(badge.biome) == biome
        }
    }.thenBy { it.ordinal },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WildlifeFieldGuideScreen(
    childId: String,
    badgeAwarder: BadgeAwarder,
    initialBadgeId: String? = null,
    loadAccreditedSeconds: suspend () -> Int = { 0 },
    onBack: () -> Unit
) {
    val allBadges by produceState<List<CollectibleBadge>>(emptyList()) {
        value = badgeAwarder.getCollectedBadges(childId)
    }
    val accreditedSeconds by produceState<Int?>(null) {
        value = runCatching { loadAccreditedSeconds() }.getOrNull()
    }
    val totalCollected = allBadges.count { it.isCollected }
    val nextAnimal = remember(allBadges, accreditedSeconds) {
        accreditedSeconds?.let { seconds -> nextAnimalHint(allBadges, seconds) }
    }
    var selectedBadge by remember { mutableStateOf<CollectibleBadge?>(null) }

    // #32: collected biomes come first so a newly earned sticker is visible
    // without scrolling past empty locked sections. The pure ordering helper
    // also keeps the milestone path covered by a JVM regression test.
    val biomeOrder = remember(allBadges) {
        orderBiomesWithCollectedFirst(allBadges)
    }

    // Build the same keyed item list that LazyColumn emits. Scroll targets are
    // resolved from this list instead of duplicating the row-count arithmetic
    // used by the layout.
    val columns = fieldGuideColumnsFor(
        windowProfileForWidth(LocalConfiguration.current.screenWidthDp.dp),
    )
    val fieldGuideItems = remember(allBadges, biomeOrder, columns) {
        buildList<FieldGuideItem> {
            biomeOrder.forEach { biome ->
                val badges = allBadges.filter { it.biome == biome.name.lowercase() }
                add(FieldGuideItem.Header(biome))
                badges.chunked(columns).forEachIndexed { rowIndex, row ->
                    add(FieldGuideItem.BadgeRow(biome, rowIndex, row))
                }
                add(FieldGuideItem.Spacer(biome))
            }
        }
    }

    // L06: the next-animal card scrolls with the list instead of being pinned
    // above it, so compact-height landscape keeps room for the sticker grid.
    // The "next_animal" item is always the list's first entry (empty until the
    // accredited time loads) so the card never appears above a list that is
    // already anchored on the first biome header, and scroll targets shift by
    // a constant one.
    val showNextAnimalComplete = accreditedSeconds != null && nextAnimal == null && allBadges.isNotEmpty()
    val leadingItemCount = 1

    // Scroll to the newly earned sticker when arriving via the reveal screen.
    val listState = rememberLazyListState()
    LaunchedEffect(allBadges, initialBadgeId) {
        if (initialBadgeId != null) {
            selectedBadge = allBadges.firstOrNull { it.id == initialBadgeId && it.isCollected }
            val targetBiome = allBadges.firstOrNull { it.id == initialBadgeId }?.biome
            if (targetBiome != null) {
                val targetIndex = fieldGuideItems.indexOfFirst { item ->
                    item is FieldGuideItem.BadgeRow &&
                        item.biome.name.lowercase() == targetBiome &&
                        item.badges.any { it.id == initialBadgeId }
                }
                // The next-animal card (when shown) is the list's first item, so
                // field-guide items start after it.
                if (targetIndex >= 0) listState.animateScrollToItem(leadingItemCount + targetIndex)
            }
        }
    }

    val playroomBackdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(playroomBackdrop),
    ) {
        // L06/T06b: below 600 dp of height (731x411 dp landscape phones) the chrome
        // above the sticker list is trimmed so two full sticker rows fit.
        val shortViewport = LocalConfiguration.current.screenHeightDp < 600
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(
                    start = 32.dp,
                    end = 32.dp,
                    top = if (shortViewport) 4.dp else 24.dp,
                    bottom = if (shortViewport) 8.dp else 16.dp,
                ),
        ) {
            PlayTopBar(
                title = "Wildlife Field Guide",
                eyebrow = "Collection",
                onBack = onBack,
                backContentDescription = "Back",
                right = {
                    Text(
                        text = "$totalCollected / ${allBadges.size}",
                        style = PlayType.Label,
                        color = Ink,
                        modifier = Modifier
                            .bottomLip(999.dp, 3.dp, Color(0x215C2E00))
                            .clip(CircleShape)
                            .background(Cream)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                },
            )
            if (!shortViewport) Spacer(Modifier.height(20.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            item(key = "next_animal") {
                // 1 dp floor: a zero-height first item is skipped as the scroll
                // anchor, so the card would fill in above the viewport once the
                // accredited time loads.
                Column(Modifier.fillMaxWidth().heightIn(min = 1.dp)) {
                    nextAnimal?.let { hint ->
                        NextAnimalProgressCard(badge = hint.badge, remainingSeconds = hint.remainingSeconds)
                    }
                    if (showNextAnimalComplete) {
                        NextAnimalCompleteCard()
                    }
                }
            }
            items(fieldGuideItems, key = { it.key }) { item ->
                when (item) {
                    is FieldGuideItem.Header -> {
                        val biome = item.biome
                        val biomeBadges = allBadges.filter { it.biome == biome.name.lowercase() }
                        val biomeCollected = biomeBadges.count { it.isCollected }
                        val accent = Color(biome.colorHex)
                        WhiteCard(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconTile(
                                    background = accent.copy(alpha = 0.14f),
                                    tint = accent,
                                    icon = biomeHeaderIcon(biome),
                                    contentDescription = biome.displayName,
                                    size = 48.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(biome.displayName, style = PlayType.CardTitleS, color = Ink)
                                    Text(biome.description, style = PlayType.BodyS, color = PlayroomColors.Muted)
                                }
                                StatusChip(
                                    text = "$biomeCollected/${biomeBadges.size}",
                                    kind = if (biomeCollected == biomeBadges.size) StatusChipKind.Reward else StatusChipKind.Neutral,
                                )
                            }
                        }
                    }
                    is FieldGuideItem.BadgeRow -> {
                        val accent = Color(item.biome.colorHex)
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            item.badges.forEach { badge ->
                                PokemonStyleBadgeSlot(
                                    badge = badge,
                                    accent = accent,
                                    isNextToEarn = badge.id == nextAnimal?.badge?.id,
                                    modifier = Modifier.weight(1f).aspectRatio(1f),
                                ) {
                                    selectedBadge = badge
                                }
                            }
                            repeat(columns - item.badges.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    is FieldGuideItem.Spacer -> Spacer(Modifier.height(8.dp))
                }
            }
            }
        }
    }

    selectedBadge?.let { badge ->
        BadgeDetailSheet(badge = badge, onDismiss = { selectedBadge = null })
    }
}

// ─── G-A2: concrete progress toward the next animal ───

internal data class NextAnimalHint(
    val badge: CollectibleBadge,
    val remainingSeconds: Int,
)

/**
 * Next animal = first still-locked field-guide badge (milestones excluded,
 * they are not wildlife). Progress is the 30-minute watch policy remainder so
 * the number shown always matches the real award rule.
 */
internal fun nextAnimalHint(
    allBadges: List<CollectibleBadge>,
    totalAccreditedSeconds: Int,
): NextAnimalHint? {
    val next = allBadges.firstOrNull { badge ->
        !badge.isCollected && badge.biome.lowercase() != "milestone"
    } ?: return null
    return NextAnimalHint(
        badge = next,
        remainingSeconds = VideoWatchRewardPolicy.remainingSecondsToNextSticker(totalAccreditedSeconds),
    )
}

@Composable
private fun NextAnimalProgressCard(badge: CollectibleBadge, remainingSeconds: Int) {
    val minutes = ((remainingSeconds + 59) / 60).coerceAtLeast(1)
    val progress = 1f - remainingSeconds.toFloat() / VideoWatchRewardPolicy.SECONDS_PER_STICKER
    val spoken = "Next animal: ${badge.name}. $minutes more minutes of passed videos to meet this friend."
    CreamCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(PlayroomColors.TealTile),
                contentAlignment = Alignment.Center,
            ) {
                BadgeArtwork(
                    badge = badge,
                    modifier = Modifier.size(38.dp),
                    fallbackTint = VillageTeal,
                    contentDescription = null,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Next animal: ${badge.name}", style = PlayType.CardTitleS, color = Ink)
                Text(
                    "$minutes more ${if (minutes == 1) "minute" else "minutes"} of passed videos to meet this friend.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                )
                Spacer(Modifier.height(8.dp))
                PlayProgressBar(
                    progress = progress.coerceIn(0f, 1f),
                    accent = VillageTeal,
                    height = 8.dp,
                )
            }
        }
    }
}

@Composable
private fun NextAnimalCompleteCard() {
    CreamCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
                background = PlayroomColors.GoldChip,
                tint = HeritageGold,
                icon = Icons.Default.EmojiEvents,
                contentDescription = null,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "Every animal friend is in your Field Guide. You are a true wildlife ranger!",
                style = PlayType.Label,
                color = Ink,
            )
        }
    }
}

// ─── Pokémon-style Badge Slot — silhouette until earned ───

@Composable
private fun PokemonStyleBadgeSlot(
    badge: CollectibleBadge,
    accent: Color,
    isNextToEarn: Boolean = false,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val stateLabel = if (badge.isCollected) "Collected" else "Locked — pass quizzes to meet this animal"
    // T32 / L37: this used to carry `popKey` (written by a LaunchedEffect, never
    // read) plus two `animateFloatAsState(targetValue = 1f)` calls. A constant
    // target never animates, so the slot rendered an identity transform while
    // claiming to pop. They are gone; the earned frame is exactly what a child
    // already saw, without two dead animation states per sticker.
    val shape = RoundedCornerShape(18.dp)
    val dashColor = PlayroomColors.StickerLockedBorder

    Box(
        modifier = modifier
            .then(
                if (badge.isCollected) {
                    Modifier
                        .shadow(
                            elevation = 6.dp,
                            shape = shape,
                            ambientColor = Color(0x245C2E00),
                            spotColor = Color(0x245C2E00),
                        )
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(PlayroomColors.StickerWonStart, PlayroomColors.StickerWonEnd),
                            ),
                        )
                } else {
                    Modifier
                        .clip(shape)
                        // L14: an 8% biome tint lifts the flat locked fill off the backdrop.
                        .background(accent.copy(alpha = 0.08f).compositeOver(PlayroomColors.StickerLockedStart))
                        .drawBehind {
                            val strokePx = 1.5.dp.toPx()
                            val halfStroke = strokePx / 2f
                            val insetRadius = (18.dp.toPx() - halfStroke).coerceAtLeast(0f)
                            drawRoundRect(
                                color = dashColor,
                                topLeft = Offset(halfStroke, halfStroke),
                                size = Size(
                                    width = (size.width - strokePx).coerceAtLeast(0f),
                                    height = (size.height - strokePx).coerceAtLeast(0f),
                                ),
                                style = Stroke(
                                    width = strokePx,
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                                        0f,
                                    ),
                                ),
                                cornerRadius = CornerRadius(insetRadius, insetRadius),
                            )
                        }
                },
            )
            .clickable(enabled = badge.isCollected, onClick = {
                if (badge.isCollected) onClick()
            })
            .semantics(mergeDescendants = true) {
                contentDescription = if (badge.isCollected) "${badge.name}, $stateLabel"
                    else "${badge.name}, $stateLabel. Locked."
                if (badge.isCollected) role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            badge.isCollected -> {
                BadgeArtwork(
                    badge = badge,
                    modifier = Modifier.fillMaxSize(COLLECTED_ART_FRACTION),
                    fallbackTint = accent,
                )
                Icon(
                    Icons.Default.Park,
                    null,
                    tint = SuccessGreen,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(16.dp),
                )
            }
            isNextToEarn -> {
                // L14: next-to-earn reads as a silhouette inside a radial ring in the
                // biome accent — tints and geometry only, no new drawables.
                val silhouette = PlayroomColors.StickerLockedText.copy(alpha = 0.55f)
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val radius = size.minDimension * 0.42f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to accent.copy(alpha = 0.22f),
                                    1f to accent.copy(alpha = 0f),
                                    center = center,
                                    radius = radius,
                                ),
                                radius = radius,
                            )
                            drawCircle(
                                color = accent.copy(alpha = 0.55f),
                                radius = radius,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        },
                )
                BadgeArtwork(
                    badge = badge,
                    modifier = Modifier
                        .fillMaxSize(NEXT_ART_FRACTION)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(color = silhouette, blendMode = BlendMode.SrcIn)
                        },
                    fallbackTint = PlayroomColors.StickerLockedText,
                )
                Icon(
                    Icons.Default.Lock,
                    null,
                    tint = PlayroomColors.StickerLockedText,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(14.dp),
                )
            }
            else -> {
                Text(
                    text = "?",
                    style = PlayType.CardTitle,
                    color = PlayroomColors.StickerLockedText,
                )
                Icon(
                    Icons.Default.Lock,
                    null,
                    tint = PlayroomColors.StickerLockedText.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(14.dp),
                )
            }
        }
    }
}

// ─── Badge Reveal — Pokémon-style discovery ───

@Composable
fun BadgeRevealScreen(
    badge: CollectibleBadge,
    challengeProgress: ChallengeProgress,
    onViewFieldGuide: () -> Unit,
    onReturnToVillage: () -> Unit,
    onPlayGames: (() -> Unit)? = null,
) {
    val biome = BadgeBiome.fromId(badge.biome)
    val accent = Color(biome.colorHex)
    val reduceMotion = LocalAnimationsDisabled.current
    val isMilestone = badge.biome == BadgeAwarder.MILESTONE_BIOME
    var step by remember { mutableIntStateOf(if (reduceMotion) 2 else 0) }

    LaunchedEffect(reduceMotion) {
        if (!reduceMotion) {
            kotlinx.coroutines.delay(800)
            step = 1
            kotlinx.coroutines.delay(1000)
            step = 2
        }
    }

    // ── Celebration effects (confetti, pop-in, orbiting sparkles) ──
    val confettiColors = if (!reduceMotion) {
        listOf(Coral, SunshineGold, SkyBlue, StoryPurple, LeafGreen, VillageTeal)
    } else {
        emptyList()
    }
    val particles = remember(isMilestone, reduceMotion) {
        List(if (reduceMotion) 0 else if (isMilestone) 40 else 12) {
            Offset((Math.random() * 1000).toFloat(), (-Math.random() * 800).toFloat())
        }
    }
    // T32 / L37: confetti and the orbiting sparkles used to be
    // rememberInfiniteTransition loops, so the reveal never settled — an already
    // earned sticker kept recomposing at 60 fps. One Animatable now runs
    // 0f -> 1f once over BADGE_REVEAL_BURST_MS and settles back to 0f.
    val burst = remember { Animatable(0f) }
    var burstPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(step, reduceMotion) {
        if (reduceMotion || step != 2) {
            burstPlaying = false
            burst.snapTo(0f)
        } else {
            burstPlaying = true
            burst.snapTo(0f)
            burst.animateTo(1f, tween(BADGE_REVEAL_BURST_MS, easing = LinearEasing))
            burstPlaying = false
            burst.snapTo(0f)
        }
    }
    val burstProgress = if (burstPlaying) burst.value else 0f
    val confettiAnim = burstProgress * 800f
    val confettiAlpha = 0.6f * (1f - burstProgress)
    // Mystery step pulse: two 500 ms breaths, bounded by the step itself.
    val pulseScale = remember { Animatable(1f) }
    LaunchedEffect(step, reduceMotion) {
        if (!reduceMotion && step == 1) {
            pulseScale.snapTo(0.85f)
            pulseScale.animateTo(1.15f, tween(500, easing = LinearEasing))
            pulseScale.animateTo(0.85f, tween(500, easing = LinearEasing))
            pulseScale.snapTo(1f)
        } else {
            pulseScale.snapTo(1f)
        }
    }
    val popScale by animateFloatAsState(
        targetValue = if (step == 2) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "stickerPop",
    )

    val playroomBackdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )

    Box(Modifier.fillMaxSize().background(playroomBackdrop)) {
            // Confetti rain behind everything, for the one-shot burst only:
            // it used to be gated on `step == 2` alone and restarted forever.
            if (!reduceMotion && burstPlaying) {
                Canvas(Modifier.fillMaxSize()) {
                    particles.forEachIndexed { i, pos ->
                        val y = (pos.y + confettiAnim + (i * 37)) % size.height
                        val x = (pos.x + kotlin.math.sin(confettiAnim / 200 + i) * 50) % size.width
                        drawCircle(
                            confettiColors[i % confettiColors.size].copy(alpha = confettiAlpha),
                            radius = (4 + (i % 5)).toFloat(),
                            center = Offset(x.toFloat(), y)
                        )
                    }
                }
            }

            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                when (step) {
                    0 -> {
                        if (isMilestone) {
                            Text("Your First Sticker!", fontWeight = FontWeight.Bold, fontSize = 26.sp,
                                color = accent, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Text("You finished your very first lesson!", fontSize = 18.sp,
                                color = Ink.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            Text("Great job getting started!", fontSize = 16.sp,
                                color = VillageTeal, textAlign = TextAlign.Center)
                        } else {
                            Text("Wildlife Expedition Complete!", fontWeight = FontWeight.Bold, fontSize = 26.sp, color = VillageTeal, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(16.dp))
                            WildlifeExpeditionProgressRow(challengeProgress)
                        }
                    }
                    1 -> {
                        // T32: this was a rememberInfiniteTransition(RepeatMode.Reverse)
                        // pulse. Two bounded breaths now cover the whole 1 s
                        // "Discovering..." step, so the motion still reads as a
                        // breath but terminates when the step ends.
                        val pulse = if (reduceMotion) 1f else pulseScale.value
                        Box(Modifier.size(150.dp).scale(pulse)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2
                                drawCircle(Color(0xFF1A1A2E).copy(alpha = 0.85f), radius = r, center = center)
                                drawCircle(Color.Black.copy(alpha = 0.6f), radius = r * 0.85f, style = Stroke(width = 3f))
                                drawCircle(accent.copy(alpha = 0.15f), radius = r * 0.6f, center = center)
                                drawCircle(accent.copy(alpha = 0.3f), radius = r * 0.15f, center = center)
                            }
                            Text("?", fontSize = 48.sp, color = accent.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center))
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("Discovering...", fontSize = 18.sp, color = accent, fontWeight = FontWeight.Medium)
                    }
                    2 -> {
                        // Neutral celebration ring + orbiting sparkles framing the revealed sticker.
                        Box(
                            modifier = Modifier.size(200.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiloCelebration(
                                badgeBiomeColor = accent,
                                isMilestone = isMilestone,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier
                                    .size(112.dp)
                                    .graphicsLayer { scaleX = popScale; scaleY = popScale }
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                BadgeArtwork(
                                    badge = badge,
                                    modifier = Modifier.size(84.dp),
                                    fallbackTint = accent,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(badge.title, style = PlayType.CardTitle, color = Ink, textAlign = TextAlign.Center)
                        Text(badge.name, style = PlayType.Body, color = PlayroomColors.Muted)
                        Spacer(Modifier.height(12.dp))
                        CreamCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lightbulb, "Fun Fact", tint = HeritageGold, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(badge.funFact, style = PlayType.Body, color = Ink)
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PlayPrimaryButton(
                                text = "Back to Playroom",
                                onClick = onReturnToVillage,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (onPlayGames != null) {
                                PlayPrimaryButton(
                                    text = "Play Game",
                                    onClick = onPlayGames,
                                    gold = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    leading = {
                                        Icon(Icons.Default.SportsEsports, "Games", tint = Molasses, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                    },
                                )
                            }
                            PlaySecondaryButton(
                                text = "View Field Guide",
                                onClick = onViewFieldGuide,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

internal fun badgeRevealAnimationEnabled(animatorDurationScale: Float): Boolean =
    animatorDurationScale > 0f

@Composable
fun WildlifeExpeditionProgressRow(progress: ChallengeProgress) {
    val subjects = listOf(
        Triple("English", progress.english, Icons.AutoMirrored.Filled.MenuBook),
        Triple("Filipino", progress.filipino, Icons.Default.AutoStories),
        Triple("Math", progress.mathematics, Icons.Default.Calculate),
        Triple("Science", progress.science, Icons.Default.Science),
        Triple("AP", progress.makabansa, Icons.Default.Flag),
        Triple("GMRC", progress.gmrc, Icons.Default.Favorite),
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "${progress.completedCount}/3 adventures · ${progress.subjectCount}/2 learning areas",
            style = PlayType.LabelS,
            color = VillageTeal,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            subjects.forEach { (name, done, icon) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(40.dp).clip(CircleShape)
                        .background(if (done) PlayroomColors.SuccessTint else PlayroomColors.StickerLockedStart),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, name, tint = if (done) SuccessGreen else PlayroomColors.StickerLockedText, modifier = Modifier.size(18.dp))
                    }
                    Text(name, style = PlayType.LabelXS.copy(fontSize = 11.sp), color = if (done) SuccessGreenText else PlayroomColors.Muted)
                }
            }
        }
    }
}

/** Compatibility alias for existing callers and tests. */
@Composable
fun DailyChallengeProgressRow(progress: ChallengeProgress) = WildlifeExpeditionProgressRow(progress)
