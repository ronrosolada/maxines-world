package com.maxinesworld.coredesignsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.HeritageGold
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.Molasses
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.SuccessGreenText
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White

/**
 * R01 shared primitives from DESIGN.md §3. Every screen reuses these; callers
 * supply copy and semantics so no app/module resources are imported here.
 */

fun Modifier.bottomLip(corner: Dp, lip: Dp, color: Color): Modifier = drawBehind {
    val radius = corner.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(0f, lip.toPx()),
        size = size,
        cornerRadius = CornerRadius(radius, radius),
    )
}

@Composable
fun PlayPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    gold: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animationsDisabled = LocalAnimationsDisabled.current
    val pressedOffset by animateDpAsState(
        targetValue = if (pressed && enabled && !animationsDisabled) 4.dp else 0.dp,
        animationSpec = if (animationsDisabled) snap() else tween(120),
        label = "primaryPressedOffset",
    )

    val face = when {
        !enabled -> PlayroomColors.Track
        gold -> SunshineGold
        else -> VillageTeal
    }
    val faceText = when {
        !enabled -> PlayroomColors.Muted
        gold -> Molasses
        else -> White
    }
    val lip = if (gold) HeritageGold else PlayroomColors.TealPressed
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .height(if (enabled) 65.dp else 60.dp)
            .clip(shape)
            .background(if (enabled) lip else PlayroomColors.Track)
            .clickable(
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        // The face fills the button without taking part in its width
        // measurement. A fillMaxSize child here would consume the Row's
        // remaining width and collapse sibling buttons to 0.dp.
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(bottom = if (enabled) 5.dp else 0.dp)
                .offset(y = pressedOffset)
                .clip(shape)
                .background(face),
        )
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .heightIn(min = 60.dp)
                .padding(bottom = if (enabled) 5.dp else 0.dp)
                .offset(y = pressedOffset)
                .padding(horizontal = 28.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(
                text = text,
                style = PlayType.Button,
                color = faceText,
                textAlign = TextAlign.Center,
            )
            trailing?.invoke()
        }
    }
}

@Composable
fun PlaySecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animationsDisabled = LocalAnimationsDisabled.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !animationsDisabled) 0.98f else 1f,
        animationSpec = if (animationsDisabled) snap() else tween(90),
        label = "secondaryScale",
    )
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(White)
            .border(2.dp, VillageTeal, shape)
            .clickable(
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            text = text,
            style = PlayType.ButtonS,
            color = if (enabled) VillageTeal else PlayroomColors.Muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun PlayTopBar(
    title: String,
    eyebrow: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backContentDescription: String = "Back to home",
    backBackground: Color = Cream,
    right: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                .clip(RoundedCornerShape(18.dp))
                .background(backBackground)
                .clickable(
                    role = androidx.compose.ui.semantics.Role.Button,
                    onClick = onBack,
                )
                .semantics { contentDescription = backContentDescription },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(26.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = eyebrow.uppercase(),
                style = PlayType.Eyebrow,
                color = PlayroomColors.BrandLabel,
            )
            // L16: the compact token keys on window width only, never on font scale.
            val windowWidthDp = LocalConfiguration.current.screenWidthDp
            val compactWidth = windowWidthDp < 600
            // Two lines is the floor; a longer (e.g. Filipino) title drops whole
            // words and ends in "…" rather than ellipsizing mid-word.
            var shownTitle by remember(title, windowWidthDp) { mutableStateOf(title) }
            Text(
                text = shownTitle,
                style = if (compactWidth) PlayType.ScreenTitleCompact else PlayType.ScreenTitle,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    if (layout.hasVisualOverflow) {
                        val base = shownTitle.removeSuffix("\u2026").trimEnd()
                        val cut = base.lastIndexOf(' ')
                        if (cut > 0) {
                            shownTitle = base.substring(0, cut).trimEnd(' ', '\u00B7') + "\u2026"
                        }
                    }
                },
                modifier = Modifier.semantics {
                    heading()
                    if (shownTitle != title) contentDescription = title
                },
            )
        }
        right?.invoke()
    }
}

@Composable
fun StarsPill(
    starBalance: Int,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val rewardScale = remember { Animatable(1f) }
    var previousBalance by remember { mutableStateOf(starBalance) }
    LaunchedEffect(starBalance, animationsDisabled) {
        val increased = starBalance > previousBalance
        // Record before suspending: cancellation must not replay this reward.
        previousBalance = starBalance
        if (increased && !animationsDisabled) {
            rewardScale.snapTo(0.88f)
            rewardScale.animateTo(
                1f,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        } else {
            rewardScale.snapTo(1f)
        }
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = if (animationsDisabled) 1f else rewardScale.value
                scaleY = if (animationsDisabled) 1f else rewardScale.value
            }
            .bottomLip(999.dp, 3.dp, Color(0x215C2E00))
            .clip(CircleShape)
            .background(Cream)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outer = size.minDimension * 0.45f
            val inner = outer * 0.44f
            val path = Path()
            for (i in 0 until 10) {
                val angle = Math.toRadians((-90.0 + i * 36.0))
                val r = if (i % 2 == 0) outer else inner
                val x = cx + (r * kotlin.math.cos(angle)).toFloat()
                val y = cy + (r * kotlin.math.sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = SunshineGold)
            drawPath(
                path = path,
                color = HeritageGold,
                style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round),
            )
        }
        Text(
            text = label ?: if (starBalance == 1) "$starBalance star" else "$starBalance stars",
            style = PlayType.Label,
            color = Ink,
        )
    }
}

@Composable
fun StreakPill(
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .bottomLip(999.dp, 3.dp, Color(0x215C2E00))
            .clip(CircleShape)
            .background(Cream)
            .padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(SunshineGold),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                ),
                color = Molasses,
            )
        }
        Text(text = label, style = PlayType.Label, color = Ink)
    }
}

@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(28.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .shadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = Color(0x2E5C2E00),
                spotColor = Color(0x2E5C2E00),
            )
            .clip(RoundedCornerShape(28.dp))
            .background(White)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun WhiteCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = Color(0x295C2E00),
                spotColor = Color(0x295C2E00),
            )
            .clip(RoundedCornerShape(24.dp))
            .background(White)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun CreamCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Cream)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

@Composable
fun FeatureRowCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .bottomLip(20.dp, 4.dp, Color(0x1F5C2E00))
            .clip(RoundedCornerShape(20.dp))
            .background(Cream)
            .heightIn(min = 76.dp)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
fun IconTile(
    background: Color,
    tint: Color,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

enum class StatusChipKind {
    Success,
    Neutral,
    Reward,
    CategoryDark,
    NeutralDark,
}

@Composable
fun StatusChip(
    text: String,
    kind: StatusChipKind = StatusChipKind.Neutral,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val fill = when (kind) {
        StatusChipKind.Success -> PlayroomColors.SuccessTint
        StatusChipKind.Neutral -> Color(0xFFF3EFE2)
        StatusChipKind.Reward -> PlayroomColors.GoldChip
        StatusChipKind.CategoryDark -> PlayroomColors.NavSelected
        StatusChipKind.NeutralDark -> Color(0x1FFFFFFF)
    }
    val ink = when (kind) {
        StatusChipKind.Success -> SuccessGreenText
        StatusChipKind.Neutral -> Color(0xFF5C4A2A)
        StatusChipKind.Reward -> PlayroomColors.KeepsakeHeading
        StatusChipKind.CategoryDark -> SuccessGreenText
        StatusChipKind.NeutralDark -> White
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(fill)
            .padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 1.dp else 4.dp,
            ),
    ) {
        Text(
            text = text,
            style = if (compact) PlayType.LabelXS.copy(fontSize = 11.sp, lineHeight = 16.sp) else PlayType.LabelS,
            color = ink,
        )
    }
}

@Composable
fun PlayProgressBar(
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (animationsDisabled) snap() else tween(700, easing = EaseOutCubic),
        label = "progressFill",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(PlayroomColors.Track)
            .semantics(mergeDescendants = false) {
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(clamped, 0f..1f)
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .clip(CircleShape)
                .background(accent),
        )
    }
}