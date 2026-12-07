package com.maxinesworld.coredesignsystem.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.ReviewText
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White

// R01 states from DESIGN.md §3.10: loading, error, offline, stale, preview,
// locked, saving and download rows. Copy is passed in; no strings here.

@Composable
fun PlayLoadingPanel(modifier: Modifier = Modifier, columns: Int = 3) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val alpha = if (animationsDisabled) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "loadingPulse")
        val animated by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "loadingAlpha",
        )
        animated
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Cream.copy(alpha = 0.55f))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val block = Color(0xFFF3EFE2).copy(alpha = alpha)
        Box(
            modifier = Modifier
                .height(22.dp)
                .fillMaxWidth(0.55f)
                .clip(RoundedCornerShape(8.dp))
                .background(block),
        )
        Box(
            modifier = Modifier
                .height(120.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(block),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(columns) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loading-placeholder-block")
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(block),
                )
            }
        }
    }
}

@Composable
fun PlayErrorCard(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    HeroCard(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        contentPadding = PaddingValues(24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = PlayType.CardTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                color = Ink,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(text = message, style = PlayType.Body, color = PlayroomColors.Muted)
            PlayPrimaryButton(
                text = "Try again",
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
            if (onBack != null) {
                PlaySecondaryButton(
                    text = "Back",
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun PlayOfflineChip(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Ink)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = White,
            modifier = Modifier.size(18.dp),
        )
        Text(text = text, style = PlayType.LabelS, color = White)
    }
}

@Composable
fun PlayStaleBanner(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Cream)
            .border(2.dp, SunshineGold, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 21.sp),
            color = Ink,
        )
    }
}

@Composable
fun PlayPreviewModeBanner(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Coral.copy(alpha = 0.14f))
            .border(2.dp, Coral, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 21.sp),
            color = Ink,
        )
    }
}

@Composable
fun PlayLockedSubjectCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(White)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = VillageTeal,
            modifier = Modifier.size(40.dp),
        )
        Text(text = title, style = PlayType.CardTitle, color = Ink)
        Text(text = message, style = PlayType.Body, color = PlayroomColors.Muted)
        StatusChip(text = "Coming soon", kind = StatusChipKind.Neutral)
    }
}

@Composable
fun PlayQuizSavingCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(White)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.CircularProgressIndicator(
            modifier = Modifier.size(30.dp),
            color = VillageTeal,
            strokeWidth = 3.dp,
            trackColor = PlayroomColors.Track,
        )
        Text(
            text = text,
            style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 22.sp),
            color = Ink,
        )
    }
}

@Composable
fun PlayQuizSaveFailedCard(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(White)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = PlayType.Label.copy(fontSize = 16.sp, lineHeight = 22.sp),
            color = ReviewText,
        )
        Text(text = message, style = PlayType.BodyS, color = PlayroomColors.Muted)
        PlayPrimaryButton(
            text = "Try again",
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun PlayLessonDownloadingRow(
    title: String,
    percent: Int,
    modifier: Modifier = Modifier,
) {
    FeatureRowCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = PlayType.Label, color = Ink)
            PlayProgressBar(
                progress = percent / 100f,
                accent = VillageTeal,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(text = "$percent%", style = PlayType.LabelS, color = PlayroomColors.Muted)
        }
    }
}

@Composable
fun PlayLessonDownloadErrorRow(
    title: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FeatureRowCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = PlayType.Label,
                color = ReviewText,
                modifier = Modifier.weight(1f),
            )
            PlaySecondaryButton(text = "Retry", onClick = onRetry)
        }
    }
}