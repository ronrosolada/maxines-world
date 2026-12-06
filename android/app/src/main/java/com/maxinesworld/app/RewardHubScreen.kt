package com.maxinesworld.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White

@Composable
fun RewardHubScreen(
    childId: String,
    rewardBreakId: String,
    onPlayCatCafe: (Long) -> Unit,
    onPlayParkour: (Long) -> Unit,
    onPlayKittenMatch: (Long) -> Unit,
    onPlaySourceGame: (String, Long) -> Unit,
    onPlayTarsier: (Long) -> Unit = {},
    onReturnToVillage: () -> Unit,
    viewModel: RewardBreakViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    RewardBreakHostLifecycle(viewModel, childId, rewardBreakId)
    MiniGameLibraryScreen(
        childId = childId,
        rewardBreakId = rewardBreakId,
        onPlay = onPlaySourceGame,
        onPlayCatCafe = onPlayCatCafe,
        onPlayParkour = onPlayParkour,
        onPlayKittenMatch = onPlayKittenMatch,
        onPlayTarsier = onPlayTarsier,
        consumeOnBack = true,
        onBack = onReturnToVillage,
        onReturnToVillage = onReturnToVillage,
        viewModel = viewModel,
    )
}

/** Fails closed when a child attempts to deep-link directly into a game. */
@Composable
fun RewardBreakRouteGuard(
    childId: String,
    rewardBreakId: String,
    viewModel: RewardBreakViewModel,
    onReturnToVillage: () -> Unit,
    content: @Composable (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RewardBreakHostLifecycle(viewModel, childId, rewardBreakId)

    LaunchedEffect(childId, rewardBreakId) {
        viewModel.load(childId, rewardBreakId, requireActive = true)
    }

    // H1: once a game has started it must stay composed when the break expires,
    // so the current round can finish and report its collectible.
    val contentStarted by viewModel.contentStarted.collectAsStateWithLifecycle()
    var lastRemaining by remember(childId, rewardBreakId) { mutableLongStateOf(0L) }
    val ready = state as? RewardBreakUiState.Ready
    SideEffect {
        if (ready?.started == true) {
            viewModel.markContentStarted()
            lastRemaining = ready.remainingMillis
        }
    }

    if (ready?.started == true || contentStarted) {
        content(if (ready?.started == true) ready.remainingMillis else lastRemaining.coerceAtLeast(1L))
    } else {
        when (val current = state) {
            RewardBreakUiState.Loading -> RewardBreakLoading()
            is RewardBreakUiState.Unavailable -> RewardBreakUnavailable(
                message = current.message,
                onReturnToVillage = onReturnToVillage,
            )
            is RewardBreakUiState.Ready -> {
                if (current.started) content(current.remainingMillis)
                else RewardBreakUnavailable(
                    message = "Open the reward break from the Playroom first.",
                    remainingMillis = current.remainingMillis,
                    durationMillis = current.durationMillis,
                    onReturnToVillage = onReturnToVillage,
                )
            }
        }
    }
}

/**
 * T3.4: both the hub and each game route keep the host clock in step with the
 * activity. Without this the hosted game pauses but the entitlement keeps
 * running on wall time, so a break can expire mid-round and drop the earned
 * collectible.
 */
@Composable
private fun RewardBreakHostLifecycle(
    viewModel: RewardBreakViewModel,
    childId: String,
    rewardBreakId: String,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, childId, rewardBreakId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onHostPause(childId, rewardBreakId)
                Lifecycle.Event.ON_RESUME -> viewModel.onHostResume(childId, rewardBreakId)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun RewardBreakLoading() {
    val backdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(backdrop)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        PlayLoadingPanel()
    }
}

@Composable
private fun RewardBreakUnavailable(
    message: String,
    remainingMillis: Long? = null,
    durationMillis: Long? = null,
    onReturnToVillage: () -> Unit,
) {
    val reduceMotion = LocalAnimationsDisabled.current
    val gateProgress = if (remainingMillis != null && durationMillis != null && durationMillis > 0L) {
        (remainingMillis.toFloat() / durationMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        0.7f
    }
    val gateAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else tween(400, easing = FastOutSlowInEasing),
        label = "gateAlpha",
    )
    val ringScale = 1f
    val backdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(backdrop)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        HeroCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(32.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .graphicsLayer(scaleX = ringScale, scaleY = ringScale)
                        .alpha(gateAlpha),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = { gateProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = VillageTeal,
                        trackColor = PlayroomColors.Track,
                        strokeWidth = 4.dp,
                    )
                    Icon(
                        Icons.Default.Lock,
                        "Reward break unavailable",
                        tint = Coral,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(message, textAlign = TextAlign.Center, style = PlayType.CardTitleS, color = Ink)
                Spacer(Modifier.height(24.dp))
                PlayPrimaryButton(
                    text = "Back to Playroom",
                    onClick = onReturnToVillage,
                    leading = {
                        Icon(Icons.Default.Home, "Playroom", tint = White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                    },
                )
            }
        }
    }
}
