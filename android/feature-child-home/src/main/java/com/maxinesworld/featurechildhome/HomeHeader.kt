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

@Composable
internal fun WidePlayroomHeader(
    childName: String,
    offline: Boolean,
    showPills: Boolean,
    rangerDays: Set<java.time.DayOfWeek>,
    starBalance: Int,
    coinBalance: Int,
    keepsakes: List<KeepsakeUi>,
    modifier: Modifier = Modifier,
) {
    val weekday = remember {
        LocalDate.now()
            .dayOfWeek
            .getDisplayName(TextStyle.FULL, Locale.getDefault())
            .uppercase(Locale.getDefault())
    }
    val greeting = wideGreetingText(childName)

    Column(modifier = modifier.fillMaxWidth()) {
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
                val starsLabel = pluralStringResource(R.plurals.home_stars_count, starBalance, starBalance)
                Spacer(Modifier.width(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StreakHeaderPill(rangerDays = rangerDays)
                    StarsPill(
                        starBalance = starBalance,
                        label = starsLabel,
                        modifier = Modifier.semantics(mergeDescendants = true) {
                            contentDescription = starsLabel
                        },
                    )
                    if (coinBalance > 0) {
                        CoinHeaderPill(coinBalance = coinBalance)
                    }
                }
            }
        }
        if (keepsakes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            KeepsakesStrip(keepsakes)
        }
        if (offline) {
            Spacer(Modifier.height(12.dp))
            PlayOfflineChip(text = stringResource(R.string.state_offline_chip))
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
    val accessibleLabel = "$label. $explanation"

    StreakPill(
        count = count,
        label = label,
        modifier = modifier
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

@Composable
internal fun PlayroomHeader(
    childName: String,
    offline: Boolean,
    wide: Boolean,
    starBalance: Int = 0,
    coinBalance: Int = 0,
    keepsakes: List<KeepsakeUi> = emptyList(),
) {
    if (wide) {
        Row(Modifier.fillMaxWidth().heightIn(min = 96.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandBlock(Modifier.width(210.dp))
            GreetingBlock(childName, Modifier.widthIn(min = 250.dp).padding(horizontal = 16.dp))
            BalanceChips(starBalance, coinBalance, Modifier.weight(1f))
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandBlock(Modifier.weight(1f))
            BalanceChips(starBalance, coinBalance)
        }
        GreetingBlock(childName, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    KeepsakesStrip(keepsakes)
    if (offline) {
        Spacer(Modifier.height(8.dp))
        PlayOfflineChip(text = stringResource(R.string.home_offline_chip))
    }
}

/** Child-facing, non-punishing quest-day progress. Missed days are simply unfilled. */
@Composable
internal fun LearningStreakCard(
    rangerDays: Set<java.time.DayOfWeek>,
    modifier: Modifier = Modifier,
) {
    val count = rangerDays.size
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val title = if (count > 0) {
        pluralStringResource(R.plurals.home_ranger_days_title, count, count)
    } else {
        stringResource(R.string.home_ranger_days_title_zero)
    }
    val explanation = stringResource(R.string.home_ranger_days_explanation)
    val accessibleLabel = "$title. $explanation"
    val week = listOf(
        java.time.DayOfWeek.MONDAY to "Mo",
        java.time.DayOfWeek.TUESDAY to "Tu",
        java.time.DayOfWeek.WEDNESDAY to "We",
        java.time.DayOfWeek.THURSDAY to "Th",
        java.time.DayOfWeek.FRIDAY to "Fr",
        java.time.DayOfWeek.SATURDAY to "Sa",
        java.time.DayOfWeek.SUNDAY to "Su",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp, max = 104.dp)
            .testTag(PlayroomHomeTestTags.Streak)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.home_ranger_days_tap_label),
                onClick = { showDetails = true },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = accessibleLabel
            },
        shape = RoundedCornerShape(16.dp),
        color = PlayCream,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PlayCoral.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Pets,
                    contentDescription = null,
                    tint = PlayCoral,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 21.sp),
                    color = Ink,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    explanation,
                    style = PlayType.BodyS.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = PlayroomColors.Muted,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    week.forEach { (day, label) ->
                        val filled = day in rangerDays
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) PlayCoral else PlayCoral.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Pets,
                                    contentDescription = null,
                                    tint = if (filled) PlayCream else PlayMuted.copy(alpha = 0.5f),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                label,
                                color = PlayMuted,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDetails) {
        RangerDaysDialog(
            count = count,
            onDismiss = { showDetails = false },
        )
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
        BalanceChip("sanctuary tokens", Icons.Default.Pets, coins, PlayTeal)
    }
}

/**
 * Owned Treat Shop keepsakes — the visible payoff for spending coins. Hidden
 * entirely until the child owns at least one item; every purchase then shows
 * up on the home so the reward loop always ends in something to see.
 */
@Composable
private fun KeepsakesStrip(keepsakes: List<KeepsakeUi>) {
    if (keepsakes.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.home_milo_decorations),
            style = PlayType.LabelS.copy(fontSize = 15.sp),
            color = PlayroomColors.KeepsakeHeading,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(keepsakes, key = { it.itemId }) { keepsake ->
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color.White.copy(alpha = 0.85f),
                    shadowElevation = 1.dp,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Milo's keepsake: ${keepsake.name}"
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
        }
    }
}

@Composable
private fun BalanceChip(label: String, icon: ImageVector, value: Int, tint: Color) {
    Surface(
        modifier = Modifier.semantics(mergeDescendants = true) {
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
            PawGlyph(PlayHeritageGold)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                stringResource(R.string.home_brand),
                style = PlayType.CardTitleS,
                color = Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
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
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.home_encouragement),
            style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 21.sp),
            color = PlayroomColors.KeepsakeHeading,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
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
        val c = color
        drawCircle(c, radius = size.toPx() * .30f, center = Offset(this.size.width / 2f, this.size.height * .72f))
        drawCircle(c, radius = size.toPx() * .16f, center = Offset(this.size.width * .32f, this.size.height * .40f))
        drawCircle(c, radius = size.toPx() * .16f, center = Offset(this.size.width * .68f, this.size.height * .40f))
        drawCircle(c, radius = size.toPx() * .13f, center = Offset(this.size.width * .18f, this.size.height * .58f))
        drawCircle(c, radius = size.toPx() * .13f, center = Offset(this.size.width * .82f, this.size.height * .58f))
    }
}
