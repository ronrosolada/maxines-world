package com.maxinesworld.featurechildhome

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion

import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featurerewards.SanctuaryCatalog
import kotlin.math.roundToInt


// ─── Left navigation rail (Wide 1a, DESIGN.md §4.2) ─────────────────

@Composable
internal fun PlayroomNavRail(
    onHomeClick: () -> Unit,
    onCollectionClick: () -> Unit,
    onVisitSanctuary: () -> Unit,
    onParentsClick: () -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false,
) {
    val verticalPadding = if (compactHeight) 8.dp else 18.dp
    val brandSize = if (compactHeight) 44.dp else 56.dp
    val brandCorner = if (compactHeight) 14.dp else 18.dp

    BoxWithConstraints(
        modifier = modifier
            .width(104.dp)
            .fillMaxHeight()
            .testTag(PlayroomHomeTestTags.NavRail)
            .background(Cream)
            .drawBehind {
                val dividerWidth = 1.dp.toPx()
                drawRect(
                    color = Color(0x185C2E00),
                    topLeft = Offset(size.width - dividerWidth, 0f),
                    size = Size(dividerWidth, size.height),
                )
            },
    ) {
        val minRailHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minRailHeight)
                .padding(vertical = verticalPadding)
                .selectableGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Brand tile: white rounded square with bottom lip and gold "M"
                Box(
                    modifier = Modifier
                        .size(brandSize)
                        .bottomLip(brandCorner, 4.dp, Color(0x245C2E00))
                        .clip(RoundedCornerShape(brandCorner))
                        .background(White),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "M",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactHeight) 22.sp else 28.sp,
                            lineHeight = if (compactHeight) 26.sp else 32.sp,
                        ),
                        color = SunshineGold,
                    )
                }

                Spacer(Modifier.height(if (compactHeight) 8.dp else 22.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NavRailItem(
                        label = stringResource(R.string.nav_home),
                        icon = Icons.Outlined.Home,
                        isSelected = true,
                        onClick = onHomeClick,
                        accessibilityLabel = stringResource(R.string.nav_home),
                        testTag = PlayroomHomeTestTags.SelectedNavigation,
                        compactHeight = compactHeight,
                    )
                    NavRailItem(
                        label = stringResource(R.string.nav_collection),
                        icon = Icons.Outlined.CollectionsBookmark,
                        isSelected = false,
                        onClick = onCollectionClick,
                        accessibilityLabel = stringResource(R.string.nav_collection),
                        testTag = PlayroomHomeTestTags.Collection,
                        compactHeight = compactHeight,
                    )
                    NavRailItem(
                        label = stringResource(R.string.nav_sanctuary),
                        icon = Icons.Outlined.Spa,
                        isSelected = false,
                        onClick = onVisitSanctuary,
                        accessibilityLabel = stringResource(R.string.nav_sanctuary_description),
                        testTag = PlayroomHomeTestTags.Sanctuary,
                        compactHeight = compactHeight,
                    )
                }

                Spacer(Modifier.height(if (compactHeight) 4.dp else 8.dp))
            }

            NavRailItem(
                label = stringResource(R.string.nav_parents),
                icon = Icons.Outlined.Lock,
                isSelected = false,
                onClick = onParentsClick,
                accessibilityLabel = stringResource(R.string.nav_parents_description),
                testTag = PlayroomHomeTestTags.Parents,
                compactHeight = compactHeight,
            )
        }
    }
}

@Composable
private fun NavRailItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    accessibilityLabel: String,
    testTag: String,
    compactHeight: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val containerColor = when {
        isSelected -> PlayroomColors.NavSelected
        pressed -> Color(0xFFF3EBD8)
        else -> Color.Transparent
    }
    val contentColor = if (isSelected) VillageTeal else PlayroomColors.Muted

    Column(
        modifier = Modifier
            .width(76.dp)
            .heightIn(min = if (compactHeight) 48.dp else 62.dp)
            .then(
                if (isSelected) Modifier.bottomLip(18.dp, 2.dp, Color(0x1A087F83)) else Modifier,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(containerColor)
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityLabel
                role = Role.Button
                selected = isSelected
            }
            .testTag(testTag)
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = if (compactHeight) 4.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = label,
            style = PlayType.LabelXS.copy(fontSize = 12.sp, lineHeight = 15.sp),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ─── Bottom nav (Compact/Medium, design.md §13) ──────────────────────

@Composable
internal fun PlayroomBottomNav(
    onHomeClick: () -> Unit,
    onCollectionClick: () -> Unit,
    onVisitSanctuary: () -> Unit,
    onParentsClick: () -> Unit,
    compact: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(PlayroomHomeTestTags.BottomNav)
            .selectableGroup()
            .clip(RoundedCornerShape(32.dp))
            .background(Cream, RoundedCornerShape(32.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        NavItem(
            label = stringResource(R.string.nav_home),
            isSelected = true,
            onClick = onHomeClick,
            compact = compact,
            icon = Icons.Rounded.Home,
        )
        NavItem(
            stringResource(R.string.nav_collection),
            isSelected = false,
            onClick = onCollectionClick,
            compact = compact,
            testTag = PlayroomHomeTestTags.Collection,
            icon = Icons.Rounded.CollectionsBookmark,
        )
        NavItem(
            label = stringResource(R.string.nav_sanctuary),
            isSelected = false,
            onClick = onVisitSanctuary,
            compact = compact,
            testTag = PlayroomHomeTestTags.Sanctuary,
            accessibilityLabel = stringResource(R.string.nav_sanctuary_description),
            icon = Icons.Outlined.Spa,
        )
        NavItem(
            stringResource(R.string.nav_parents),
            isSelected = false,
            onClick = onParentsClick,
            compact = compact,
            testTag = PlayroomHomeTestTags.Parents,
            accessibilityLabel = stringResource(R.string.nav_parents_description),
            leadingIcon = {
                Icon(Icons.Rounded.Lock, null, tint = PlayroomColors.Muted, modifier = Modifier.size(24.dp))
            },
        )
    }
}

@Composable
private fun RowScope.NavItem(
    label: String,
    isSelected: Boolean,
    onClick: (() -> Unit)?,
    compact: Boolean,
    comingSoon: Boolean = false,
    testTag: String? = null,
    accessibilityLabel: String = label,
    icon: ImageVector? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val enabled = onClick != null
    val interaction = remember { MutableInteractionSource() }
    val showComingSoon = comingSoon && !compact
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (isSelected) PlayroomColors.NavSelected else Color.Transparent)
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityLabel
                role = Role.Button
                selected = isSelected
                if (!enabled) disabled()
            }
            .then(if (isSelected) Modifier.testTag(PlayroomHomeTestTags.SelectedNavigation) else Modifier)
            .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
            .focusable(enabled = enabled, interactionSource = interaction)
            .then(
                if (enabled) Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (leadingIcon != null) {
            leadingIcon()
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) VillageTeal else if (enabled) PlayroomColors.Muted else PlayroomColors.Muted.copy(alpha = 0.5f),
                modifier = Modifier.size(24.dp),
            )
        } else {
            Spacer(Modifier.size(24.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = PlayType.LabelS,
            color = if (isSelected) VillageTeal else if (enabled) PlayroomColors.Muted else PlayroomColors.Muted.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
        )
        if (showComingSoon) {
            Text(
                stringResource(R.string.home_coming_soon),
                style = PlayType.BodyS,
                color = PlayroomColors.Muted.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
