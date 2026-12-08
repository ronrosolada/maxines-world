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
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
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
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Star
import com.maxinesworld.coredesignsystem.components.PlayOfflineChip
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.components.StreakPill
import com.maxinesworld.coredesignsystem.components.bottomLip
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featurerewards.SanctuaryCatalog
import kotlin.math.roundToInt


// ─── Wide 1a Header (DESIGN.md §4.2, §4.3) ──────────────────────────

private val HeaderPillMinHeight = 56.dp

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun WidePlayroomHeader(
    childName: String,
    offline: Boolean,
    showPills: Boolean,
    rangerDays: Set<java.time.DayOfWeek>,
    starBalance: Int,
    coinBalance: Int,
    keepsakes: List<KeepsakeUi>,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false,
) {
    val weekday = remember {
        LocalDate.now()
            .dayOfWeek
            .getDisplayName(TextStyle.FULL, Locale.getDefault())
            .uppercase(Locale.getDefault())
    }
    val greeting = wideGreetingText(childName)

    val starsLabel = pluralStringResource(R.plurals.home_stars_count, starBalance, starBalance)
    val pills: @Composable () -> Unit = {
        StreakHeaderPill(rangerDays = rangerDays)
        StarsPill(
            starBalance = starBalance,
            label = starsLabel,
            modifier = Modifier.heightIn(min = HeaderPillMinHeight).semantics(mergeDescendants = true) {
                contentDescription = starsLabel
            },
        )
        if (coinBalance > 0) {
            CoinHeaderPill(coinBalance = coinBalance)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (compactHeight) {
            // Keep the greeting and indicators on one line when they fit; wrap
            // at larger font scales or with longer names and balances.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = greeting,
                    style = PlayType.CardTitle,
                    color = Ink,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                // T03/R8: in compact height the offline chip shares the
                // greeting line instead of adding a 46 dp block above the
                // body, keeping the whole mission card in the first fold.
                if (offline) {
                    PlayOfflineChip(
                        text = stringResource(R.string.state_offline_chip),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
                if (showPills) {
                    FlowRow(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pills()
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = weekday,
                        style = PlayType.Eyebrow,
                        color = PlayroomColors.BrandLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = greeting,
                        style = PlayType.Display.copy(lineHeight = 40.sp),
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showPills) {
                    Spacer(Modifier.width(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        pills()
                    }
                }
            }
        }
        if (offline && !compactHeight) {
            Spacer(Modifier.height(12.dp))
            PlayOfflineChip(text = stringResource(R.string.state_offline_chip))
        }
        // Ron C / R4: the wide header owns the same owned-keepsakes strip the
        // narrow header renders — not a Sanctuary-shelf substitute.
        if (keepsakes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            KeepsakesStrip(keepsakes, inline = true)
        }
    }
}

@Composable
private fun wideGreetingText(childName: String): String {
    val hour = remember { LocalTime.now().hour }
    val trimmed = childName.trim()
    return when {
        hour < 12 -> if (trimmed.isBlank()) {
            stringResource(R.string.home_greeting_morning_fallback)
        } else {
            stringResource(R.string.home_greeting_morning, trimmed)
        }
        hour < 18 -> if (trimmed.isBlank()) {
            stringResource(R.string.home_greeting_afternoon_fallback)
        } else {
            stringResource(R.string.home_greeting_afternoon, trimmed)
        }
        else -> if (trimmed.isBlank()) {
            stringResource(R.string.home_greeting_evening_fallback)
        } else {
            stringResource(R.string.home_greeting_evening, trimmed)
        }
    }
}

@Composable
private fun StreakHeaderPill(
    rangerDays: Set<java.time.DayOfWeek>,
    modifier: Modifier = Modifier,
) {
    val count = rangerDays.size
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val label = if (count > 0) {
        pluralStringResource(R.plurals.home_streak_days_learning, count, count)
    } else {
        stringResource(R.string.home_streak_no_learning_days)
    }
    val explanation = stringResource(R.string.home_ranger_days_explanation)
    val accessibleLabel = "${label.trimEnd('.').trimEnd()}. $explanation"

    StreakPill(
        count = count,
        label = label,
        modifier = modifier
            .heightIn(min = HeaderPillMinHeight)
            .testTag(PlayroomHomeTestTags.Streak)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.home_ranger_days_tap_label),
                onClick = { showDetails = true },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = accessibleLabel
            },
    )

    if (showDetails) {
        RangerDaysDialog(
            count = count,
            onDismiss = { showDetails = false },
        )
    }
}

@Composable
private fun CoinHeaderPill(
    coinBalance: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .heightIn(min = HeaderPillMinHeight)
            .bottomLip(999.dp, 3.dp, Color(0x215C2E00))
            .clip(CircleShape)
            .background(Cream)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$coinBalance sanctuary tokens"
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Pets,
            contentDescription = null,
            tint = VillageTeal,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = coinBalance.toString(),
            style = PlayType.Label,
            color = Ink,
        )
    }
}

@Composable
private fun RangerDaysDialog(
    count: Int,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_ranger_days_dialog_title), style = PlayType.CardTitle, color = Ink) },
        text = {
            Text(
                text = if (count > 0) {
                    pluralStringResource(R.plurals.home_ranger_days_dialog_body, count, count)
                } else {
                    stringResource(R.string.home_ranger_days_dialog_zero)
                },
                style = PlayType.Body,
                color = PlayroomColors.Muted,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_ranger_days_dialog_dismiss), style = PlayType.Label, color = VillageTeal)
            }
        },
        containerColor = White,
        shape = RoundedCornerShape(28.dp),
    )
}

// ─── Header (Compact/Medium, design.md §9) ───────────────────────────

private fun keepsakeIcon(iconKey: String): ImageVector = when (iconKey) {
    "tree", "garden", "meadow", "flower", "park" -> Icons.Default.Park
    else -> Icons.Default.Pets
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayroomHeader(
    childName: String,
    offline: Boolean,
    wide: Boolean,
    showStreak: Boolean = false,
    rangerDays: Set<java.time.DayOfWeek> = emptySet(),
    starBalance: Int = 0,
    coinBalance: Int = 0,
    keepsakes: List<KeepsakeUi> = emptyList(),
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BrandBlock(modifier = Modifier.align(Alignment.CenterVertically))
            if (showStreak) {
                StreakHeaderPill(
                    rangerDays = rangerDays,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            BalanceChips(
                stars = starBalance,
                coins = coinBalance,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
        GreetingBlock(childName, Modifier.fillMaxWidth())
        KeepsakesStrip(keepsakes)
        if (offline) {
            PlayOfflineChip(text = stringResource(R.string.home_offline_chip))
        }
    }
}

/** Child-visible learning stars and sanctuary tokens — earned work stays visible. */
@Composable
private fun BalanceChips(stars: Int, coins: Int, modifier: Modifier = Modifier) {
    val reduceMotion = LocalAnimationsDisabled.current
    // P2 fix: odometer pop keyed to value change so it actually animates; was always 1f->1f.
    // Animate on stars/coins change via keyed Animatable
    val balScale = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(stars, coins) {
        if (reduceMotion) {
            balScale.snapTo(1f)
        } else {
            balScale.snapTo(0.88f)
            balScale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
    }
    Row(modifier.graphicsLayer(scaleX = balScale.value, scaleY = balScale.value), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BalanceChip("stars", Icons.Default.Star, stars, PlaySunshine)
        if (coins > 0) {
            BalanceChip("sanctuary tokens", Icons.Default.Pets, coins, PlayTeal)
        }
    }
}

/**
 * Owned Treat Shop keepsakes — the visible payoff for spending coins. Hidden
 * entirely until the child owns at least one item; every purchase then shows
 * up on the home so the reward loop always ends in something to see.
 */
@Composable
private fun KeepsakesStrip(keepsakes: List<KeepsakeUi>, inline: Boolean = false) {
    if (keepsakes.isEmpty()) return
    if (inline) {
        // Normal-wide Home has horizontal room: heading and chips share one
        // row so the restored R4 strip does not push the subject grid below
        // the Class-C taskbar budget.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.home_milo_decorations),
                style = PlayType.LabelS.copy(fontSize = 15.sp),
                color = PlayroomColors.KeepsakeHeading,
            )
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(keepsakes, key = { it.itemId }) { keepsake -> KeepsakeChip(keepsake) }
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.home_milo_decorations),
            style = PlayType.LabelS.copy(fontSize = 15.sp),
            color = PlayroomColors.KeepsakeHeading,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(keepsakes, key = { it.itemId }) { keepsake -> KeepsakeChip(keepsake) }
        }
    }
}

@Composable
private fun KeepsakeChip(keepsake: KeepsakeUi) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = Color.White.copy(alpha = 0.85f),
        shadowElevation = 1.dp,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Sanctuary keepsake: ${keepsake.name}"
        },
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = keepsakeIcon(keepsake.iconKey),
                contentDescription = null,
                tint = PlayTeal,
                modifier = Modifier.size(18.dp),
            )
            Text(
                keepsake.name,
                color = PlayInk,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun BalanceChip(label: String, icon: ImageVector, value: Int, tint: Color) {
    Surface(
        modifier = Modifier.heightIn(min = HeaderPillMinHeight).semantics(mergeDescendants = true) {
            contentDescription = "$value $label"
        },
        shape = RoundedCornerShape(99.dp),
        color = Color.White.copy(alpha = 0.85f),
        shadowElevation = 1.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                "$value",
                style = PlayType.LabelS.copy(fontSize = 15.sp),
                color = Ink,
            )
        }
    }
}

@Composable
private fun BrandBlock(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "M",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                ),
                color = SunshineGold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                stringResource(R.string.home_brand),
                style = PlayType.CardTitleS,
                color = Ink,
            )
            Text(
                stringResource(R.string.home_playroom_label),
                style = PlayType.LabelXS.copy(letterSpacing = 2.sp),
                color = PlayroomColors.BrandLabel,
            )
        }
    }
}

private val PlayHeritageGold = HeritageGold

@Composable
private fun GreetingBlock(childName: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            stringResource(
                if (childName.isBlank()) R.string.home_greeting_fallback
                else R.string.home_greeting, childName
            ),
            style = PlayType.QuizQuestion,
            color = Ink,
        )
        Text(
            stringResource(R.string.home_encouragement),
            style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 21.sp),
            color = PlayroomColors.KeepsakeHeading,
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        Column {
            Text(value, style = PlayType.CardTitleS, color = Ink)
            Text(label, style = PlayType.BodyS, color = PlayroomColors.Muted)
        }
    }
}
// ─── Glyphs ──────────────────────────────────────────────────────────

@Composable
internal fun PawGlyph(color: Color, size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val toeRadius = this.size.minDimension * 0.115f
        val padRadius = this.size.minDimension * 0.26f
        drawCircle(color, radius = padRadius, center = Offset(w * 0.50f, h * 0.73f))
        drawCircle(color, radius = toeRadius, center = Offset(w * 0.22f, h * 0.38f))
        drawCircle(color, radius = toeRadius, center = Offset(w * 0.42f, h * 0.38f))
        drawCircle(color, radius = toeRadius, center = Offset(w * 0.62f, h * 0.38f))
        drawCircle(color, radius = toeRadius, center = Offset(w * 0.82f, h * 0.38f))
    }
}
