package com.maxinesworld.featurechildhome

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.FeatureRowCard
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*

// ─── Wide 1a Side-column cards (DESIGN.md §4.2) ──────────────────────

@Composable
internal fun WideAssessmentArenaRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalAnimationsDisabled.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(100),
        label = "arenaRowScale",
    )
    val lift by animateDpAsState(
        targetValue = if (isPressed) (-2).dp else 0.dp,
        animationSpec = if (reduceMotion) snap() else tween(100),
        label = "arenaRowLift",
    )
    val cd = stringResource(R.string.home_arena_content_description)

    FeatureRowCard(
        modifier = modifier
            .fillMaxWidth()
            .offset(y = lift)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = cd
                role = Role.Button
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconTile(
                background = SunshineGold,
                tint = PlayroomColors.KeepsakeHeading,
                icon = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                size = 48.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_arena_title),
                    style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 22.sp),
                    color = Ink,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
                )
                Text(
                    text = stringResource(R.string.home_arena_subtitle),
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_arena_action),
                    style = PlayType.LabelS,
                    color = VillageTeal,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = VillageTeal,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WideQuickBitsRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalAnimationsDisabled.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(100),
        label = "quickBitsRowScale",
    )
    val lift by animateDpAsState(
        targetValue = if (isPressed) (-2).dp else 0.dp,
        animationSpec = if (reduceMotion) snap() else tween(100),
        label = "quickBitsRowLift",
    )

    FeatureRowCard(
        modifier = modifier
            .fillMaxWidth()
            .offset(y = lift)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "Quick Bits video explorer. Watch 60 fun bite-sized science, space, animals, and math videos offline."
                role = Role.Button
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PlayroomColors.TealTile),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(VillageTeal),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                if (singleLine) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_quickbits_title),
                            style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 22.sp),
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StatusChip(
                            text = stringResource(R.string.home_quickbits_tag, 60),
                            kind = StatusChipKind.Reward,
                            compact = true,
                        )
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_quickbits_title),
                            style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 22.sp),
                            color = Ink,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        StatusChip(
                            text = stringResource(R.string.home_quickbits_tag, 60),
                            kind = StatusChipKind.Reward,
                            compact = true,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.home_quickbits_subtitle),
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_quickbits_action),
                    style = PlayType.LabelS,
                    color = VillageTeal,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = VillageTeal,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun WideWildlifeStickersCard(
    wildlifeStickers: WildlifeStickersUi,
    questComplete: Boolean,
    onOpenCollection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val wonStickers = wildlifeStickers.stickers.filter { it.won }
    val slotCount = 6

    CreamCard(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clickable(role = Role.Button, onClick = onOpenCollection),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_stickers_title),
                style = PlayType.CardTitleS,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.home_stickers_count,
                    wildlifeStickers.collectedCount,
                    wildlifeStickers.totalCount,
                ),
                style = PlayType.LabelS,
                color = VillageTeal,
                maxLines = 1,
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val earnedShown = wonStickers.take(slotCount)
            for (index in 0 until slotCount) {
                val earned = earnedShown.getOrNull(index)
                val isNextSlot = earned == null && index == earnedShown.size
                WideStickerSlot(
                    earned = earned,
                    isNextToEarn = isNextSlot,
                    questComplete = questComplete,
                    drawableRes = when {
                        earned != null -> resolveStickerDrawable(context, earned, index)
                        isNextSlot -> R.drawable.animal_tamaraw
                        else -> null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .heightIn(max = 56.dp),
                )
            }
        }
    }
}

@Composable
private fun WideStickerSlot(
    earned: StickerUi?,
    isNextToEarn: Boolean,
    questComplete: Boolean,
    @DrawableRes drawableRes: Int?,
    modifier: Modifier = Modifier,
) {
    val mystery = stringResource(R.string.home_mystery_sticker)
    val shape = RoundedCornerShape(12.dp)
    val showAsEarned = earned != null || (isNextToEarn && questComplete)
    val dashColor = PlayroomColors.StickerLockedBorder

    Box(
        modifier = modifier
            .then(
                if (showAsEarned) {
                    Modifier
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(PlayroomColors.StickerWonStart, PlayroomColors.StickerWonEnd),
                            ),
                        )
                } else {
                    Modifier
                        .clip(shape)
                        .background(PlayroomColors.StickerLockedStart)
                        .drawBehind {
                            val strokePx = 1.dp.toPx()
                            val r = 12.dp.toPx()
                            drawRoundRect(
                                color = dashColor,
                                style = Stroke(
                                    width = strokePx,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                ),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                },
            )
            .semantics {
                contentDescription = if (earned != null) "${earned.id} collected sticker" else mystery
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            showAsEarned && drawableRes != null -> {
                Image(
                    painter = painterResource(drawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(0.86f),
                )
            }
            isNextToEarn && drawableRes != null -> {
                Image(
                    painter = painterResource(drawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxSize(0.78f),
                )
            }
            else -> {
                Text(
                    text = "?",
                    style = PlayType.Label,
                    color = PlayroomColors.StickerLockedText,
                )
            }
        }
    }
}

@DrawableRes
internal fun resolveStickerDrawable(
    context: android.content.Context,
    sticker: StickerUi,
    fallbackIndex: Int = 0,
): Int {
    sticker.iconRes?.let { return it }
    val normalized = sticker.id.lowercase().replace('-', '_')
    val directId = context.resources.getIdentifier("animal_$normalized", "drawable", context.packageName)
    if (directId != 0) return directId
    val fallbackPool = listOf(
        R.drawable.animal_philippine_tarsier,
        R.drawable.animal_philippine_eagle,
        R.drawable.animal_pangolin,
        R.drawable.animal_tamaraw,
        R.drawable.animal_cebu_flowerpecker,
        R.drawable.animal_flying_fox,
    )
    return fallbackPool[fallbackIndex % fallbackPool.size]
}

@Composable
internal fun QuickBitsHomeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WideQuickBitsRow(onClick = onClick, modifier = modifier, singleLine = false)
}

@Composable
internal fun VideoLibraryCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "VideoLibraryCardPress"
    )

    Surface(
        modifier = Modifier
            .then(modifier)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .semantics {
                contentDescription = "Video lesson library. Open videos to download and watch offline."
                role = Role.Button
            },
        shape = RoundedCornerShape(18.dp),
        color = PlayCream,
        contentColor = PlayInk,
        border = BorderStroke(1.dp, PlayTeal.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = null,
                tint = PlayTeal,
                modifier = Modifier.size(34.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.home_video_lessons),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
                Text(
                    stringResource(R.string.home_video_lessons_description),
                    color = PlayMuted,
                    fontSize = 15.sp,
                )
            }
            Text(stringResource(R.string.home_open), color = PlayTeal, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun FlameGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val c = color
        drawCircle(c, radius = size.minDimension * .28f, center = Offset(size.width * .5f, size.height * .68f))
        drawCircle(c, radius = size.minDimension * .22f, center = Offset(size.width * .42f, size.height * .42f))
        drawCircle(c, radius = size.minDimension * .15f, center = Offset(size.width * .58f, size.height * .30f))
    }
}

@Composable
internal fun WatchToEarnQuestCard(
    totalAccreditedSeconds: Int,
    onOpenVideos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = (totalAccreditedSeconds % 1800).toFloat() / 1800f
    val currentMins = (totalAccreditedSeconds % 1800) / 60
    val watchReduce = LocalAnimationsDisabled.current
    // Animated ring: draw progress with easeOutCubic; tick-pop handled by scale on gift box
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (watchReduce) snap() else tween(700, easing = com.maxinesworld.coredesignsystem.theme.DelightMotion.EaseOutCubic),
        label = "watchProgress",
    )
    val tickPop by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (watchReduce) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 720f),
        label = "watchTickPop",
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(PlayTeal.copy(alpha = 0.12f))
                        .graphicsLayer(scaleX = tickPop, scaleY = tickPop),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎁", fontSize = 28.sp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Watch-to-Earn Challenge",
                        color = PlayInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                    Text(
                        "1 Wildlife Sticker per 30 mins watched + passed quizzes",
                        color = PlayMuted,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayTeal.copy(alpha = 0.12f),
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(
                        "$currentMins / 30 Mins",
                        color = PlayTeal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { animatedProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    color = PlayTeal,
                    trackColor = PlayTeal.copy(alpha = 0.15f),
                    strokeWidth = 7.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.CardGiftcard,
                        contentDescription = null,
                        tint = PlayTeal,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "$currentMins",
                        color = PlayInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Next Reward: 🦌 Tamaraw Habitat Sticker",
                    color = PlayInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
                TextButton(onClick = onOpenVideos) {
                    Text("Browse videos", color = PlayTeal, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Browse videos",
                        tint = PlayTeal,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AssessmentArenaBannerCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WideAssessmentArenaRow(onClick = onClick, modifier = modifier, singleLine = false)
}
