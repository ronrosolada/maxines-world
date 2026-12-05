package com.maxinesworld.featurelessonplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayErrorCard
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LeafGreen
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.Molasses
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.SkyBlue
import com.maxinesworld.coredesignsystem.theme.SuccessGreenText
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import com.maxinesworld.coremodel.QuickBitItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// DESIGN.md §6.1 topic dot and fallback thumbnail gradient tokens.
private val TopicSpaceDot = Color(0xFF4B4A9A)
private val ThumbAnimalsStart = Color(0xFF7DBB4F)
private val ThumbAnimalsEnd = Color(0xFF2F7A22)
private val ThumbSpaceEnd = Color(0xFF17204F)
private val ThumbScienceStart = Color(0xFF5AB3E6)
private val ThumbScienceEnd = Color(0xFF1F6FA3)
private val ThumbMathEnd = Color(0xFFC0700F)
private val PillLipColor = Color(0x215C2E00)
private val WarmCardShadow = Color(0x295C2E00)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickBitsScreen(
    state: QuickBitsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onPlayVideo: (QuickBitItemUi) -> Unit,
    onStopPlaying: () -> Unit,
    onDownloadSingle: (QuickBitItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filteredItems = remember(state.items, state.selectedCategory) {
        if (state.selectedCategory.equals("all", ignoreCase = true)) {
            state.items
        } else {
            state.items.filter { it.item.category.equals(state.selectedCategory, ignoreCase = true) }
        }
    }
    val savedCount = remember(state.items) { state.items.count { it.isDownloaded } }
    val animationsDisabled = LocalAnimationsDisabled.current
    val coroutineScope = rememberCoroutineScope()

    val context = LocalContext.current
    val player = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(mediaAudioAttributes(), true)
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    DisposableEffect(player) {
        onDispose {
            onStopPlaying()
            player.stop()
            player.release()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to PlayroomColors.GoldTop,
                    0.4f to PlayroomColors.GoldMid,
                    1f to Coral,
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val isWide = maxWidth >= 1100.dp && fontScale < 1.3f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp, start = 32.dp, end = 32.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PlayTopBar(
                title = stringResource(R.string.quickbits_title),
                eyebrow = stringResource(R.string.quickbits_eyebrow, state.items.size),
                onBack = onBack,
                backContentDescription = stringResource(R.string.quickbits_back_cd),
                right = {
                    QuickBitsOfflinePill(
                        savedCount = savedCount,
                        totalCount = state.items.size,
                    )
                },
            )

            when {
                state.isLoading && state.items.isEmpty() -> {
                    PlayLoadingPanel(modifier = Modifier.weight(1f))
                }

                state.error != null && state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayErrorCard(
                            title = stringResource(R.string.quickbits_error_title),
                            message = state.error,
                            onRetry = onRefresh,
                            onBack = onBack,
                            modifier = Modifier.widthIn(max = 520.dp),
                        )
                    }
                }

                state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        HeroCard(
                            modifier = Modifier.widthIn(max = 520.dp),
                            contentPadding = PaddingValues(24.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.quickbits_empty_topic),
                                style = PlayType.CardTitle,
                                color = Ink,
                            )
                            Spacer(Modifier.height(14.dp))
                            PlaySecondaryButton(
                                text = stringResource(R.string.quickbits_show_all),
                                onClick = { onSelectCategory("all") },
                            )
                        }
                    }
                }

                else -> {
                    val pagerState = rememberPagerState(pageCount = { filteredItems.size })

                    LaunchedEffect(state.playingItem?.item?.id) {
                        val targetId = state.playingItem?.item?.id ?: return@LaunchedEffect
                        val idx = filteredItems.indexOfFirst { it.item.id == targetId }
                        if (idx >= 0 && idx != pagerState.currentPage) {
                            if (animationsDisabled) {
                                pagerState.scrollToPage(idx)
                            } else {
                                pagerState.animateScrollToPage(idx)
                            }
                        }
                    }

                    val currentIndex = if (filteredItems.isEmpty()) {
                        0
                    } else {
                        pagerState.currentPage.coerceIn(0, filteredItems.lastIndex)
                    }
                    val currentItem = filteredItems.getOrNull(currentIndex)
                    val hasPrevious = filteredItems.isNotEmpty() && currentIndex > 0
                    val hasNext = filteredItems.isNotEmpty() && currentIndex < filteredItems.lastIndex

                    val upNextItems = remember(filteredItems, currentIndex) {
                        if (filteredItems.size <= 1) {
                            emptyList()
                        } else {
                            buildList {
                                var idx = currentIndex + 1
                                while (idx < filteredItems.size && size < 3) {
                                    add(filteredItems[idx])
                                    idx++
                                }
                            }
                        }
                    }

                    val navigateToPage: (Int) -> Unit = { targetPage ->
                        if (targetPage in filteredItems.indices) {
                            coroutineScope.launch {
                                if (animationsDisabled) {
                                    pagerState.scrollToPage(targetPage)
                                } else {
                                    pagerState.animateScrollToPage(targetPage)
                                }
                            }
                        }
                    }

                    val onPreviousClick = {
                        if (hasPrevious) navigateToPage(currentIndex - 1)
                    }
                    val onNextClick = {
                        if (hasNext) navigateToPage(currentIndex + 1)
                    }
                    val onUpNextClick: (QuickBitItemUi) -> Unit = { itemUi ->
                        onPlayVideo(itemUi)
                        val idx = filteredItems.indexOfFirst { it.item.id == itemUi.item.id }
                        if (idx >= 0) navigateToPage(idx)
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            QuickBitsPlayerCard(
                                filteredItems = filteredItems,
                                currentItem = currentItem,
                                pagerState = pagerState,
                                player = player,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                onPrevious = onPreviousClick,
                                onNext = onNextClick,
                                onDownloadClick = { itemUi -> onDownloadSingle(itemUi) },
                                onShowAll = { onSelectCategory("all") },
                                fillHeight = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )

                            Column(
                                modifier = Modifier
                                    .width(300.dp)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                QuickBitsTopicsCard(
                                    categories = state.categories,
                                    selectedCategory = state.selectedCategory,
                                    allItems = state.items,
                                    onSelectCategory = onSelectCategory,
                                )
                                QuickBitsUpNextCard(
                                    upNextItems = upNextItems,
                                    isTopicEmpty = filteredItems.isEmpty(),
                                    onPlayItem = onUpNextClick,
                                    onShowAll = { onSelectCategory("all") },
                                    scrollable = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            QuickBitsPlayerCard(
                                filteredItems = filteredItems,
                                currentItem = currentItem,
                                pagerState = pagerState,
                                player = player,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                onPrevious = onPreviousClick,
                                onNext = onNextClick,
                                onDownloadClick = { itemUi -> onDownloadSingle(itemUi) },
                                onShowAll = { onSelectCategory("all") },
                                fillHeight = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            QuickBitsTopicsCard(
                                categories = state.categories,
                                selectedCategory = state.selectedCategory,
                                allItems = state.items,
                                onSelectCategory = onSelectCategory,
                            )
                            QuickBitsUpNextCard(
                                upNextItems = upNextItems,
                                isTopicEmpty = filteredItems.isEmpty(),
                                onPlayItem = onUpNextClick,
                                onShowAll = { onSelectCategory("all") },
                                scrollable = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Informational offline-count pill in the Quick Bits top bar.
 *
 * Intentionally non-interactive (DESIGN.md §6.1 exception recorded in `docs/design-deviations.md`):
 * displays real item counts derived from `QuickBitsUiState.items` and `isDownloaded`, with no click
 * action and no bulk-download or destructive child affordances.
 */
@Composable
private fun QuickBitsOfflinePill(
    savedCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .bottomLip(999.dp, 3.dp, PillLipColor)
            .clip(CircleShape)
            .background(Cream)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudDone,
            contentDescription = null,
            tint = SuccessGreenText,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.quickbits_offline_pill, savedCount, totalCount),
            style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 20.sp),
            color = Ink,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickBitsPlayerCard(
    filteredItems: List<QuickBitItemUi>,
    currentItem: QuickBitItemUi?,
    pagerState: PagerState,
    player: ExoPlayer,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDownloadClick: (QuickBitItemUi) -> Unit,
    onShowAll: () -> Unit,
    fillHeight: Boolean,
    modifier: Modifier = Modifier,
) {
    var positionMs by remember(currentItem?.item?.id) { mutableLongStateOf(0L) }
    var durationMs by remember(currentItem?.item?.id) {
        mutableLongStateOf((currentItem?.item?.durationSeconds ?: 0) * 1000L)
    }
    var isPlaying by remember(currentItem?.item?.id) { mutableStateOf(false) }

    LaunchedEffect(isPlaying, currentItem?.item?.id) {
        while (isPlaying) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            val playerDuration = player.duration
            if (playerDuration > 0L) {
                durationMs = playerDuration
            }
            delay(500L)
        }
    }

    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = modifier
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Ink.copy(alpha = 0.30f),
                spotColor = Ink.copy(alpha = 0.30f),
            )
            .clip(shape)
            .background(Ink)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val videoBoxModifier = if (fillHeight) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        }

        Box(
            modifier = videoBoxModifier
                .clip(RoundedCornerShape(18.dp))
                .background(Ink),
        ) {
            if (filteredItems.isEmpty() || currentItem == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.quickbits_empty_topic),
                        style = PlayType.CardTitle,
                        color = White,
                    )
                    Spacer(Modifier.height(14.dp))
                    PlaySecondaryButton(
                        text = stringResource(R.string.quickbits_show_all),
                        onClick = onShowAll,
                    )
                }
            } else {
                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    key = { page -> filteredItems.getOrNull(page)?.item?.id ?: page },
                ) { page ->
                    val itemUi = filteredItems[page]
                    val isPageActive = pagerState.currentPage == page
                    QuickBitVideoPage(
                        itemUi = itemUi,
                        isPageActive = isPageActive,
                        player = player,
                        isPlaying = isPlaying,
                        onPlayingChange = { playing -> isPlaying = playing },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Bottom scrubber bar
                val totalSeconds = (durationMs / 1000L).toInt()
                    .coerceAtLeast(currentItem.item.durationSeconds.coerceAtLeast(1))
                val elapsedSeconds = (positionMs / 1000L).toInt().coerceIn(0, totalSeconds)
                val fraction = if (durationMs > 0L) {
                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Ink.copy(alpha = 0.55f),
                                ),
                            ),
                        )
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatClockTime(elapsedSeconds),
                            style = PlayType.LabelXS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = White,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(White.copy(alpha = 0.35f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction)
                                    .clip(CircleShape)
                                    .background(SunshineGold),
                            )
                        }
                        Text(
                            text = formatClockTime(totalSeconds),
                            style = PlayType.LabelXS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = White,
                        )
                    }
                }
            }
        }

        if (currentItem != null) {
            QuickBitsInfoAndControlsRow(
                itemUi = currentItem,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                onPrevious = onPrevious,
                onNext = onNext,
                onDownloadClick = { onDownloadClick(currentItem) },
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun QuickBitVideoPage(
    itemUi: QuickBitItemUi,
    isPageActive: Boolean,
    player: ExoPlayer,
    isPlaying: Boolean,
    onPlayingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(isPageActive, itemUi.item.id, itemUi.isDownloaded, itemUi.localFile) {
        if (!isPageActive) return@LaunchedEffect
        val uri = if (itemUi.isDownloaded && itemUi.localFile != null && itemUi.localFile.exists()) {
            Uri.fromFile(itemUi.localFile)
        } else {
            Uri.parse(itemUi.item.videoUrl)
        }
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.playWhenReady = false
        onPlayingChange(false)
    }

    val thumbnail = rememberThumbnailBitmap(itemUi.item.thumbnailUrl)

    Box(
        modifier = modifier
            .background(categoryFallbackBrush(itemUi.item.category))
            .clickable(enabled = isPageActive) {
                if (player.isPlaying) {
                    player.pause()
                    onPlayingChange(false)
                } else {
                    player.play()
                    onPlayingChange(true)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail.asImageBitmap(),
                contentDescription = itemUi.item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isPageActive) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx)
                        .inflate(R.layout.view_offline_video_player, null, false) as PlayerView).apply {
                        this.player = player
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        contentDescription = itemUi.item.title
                    }
                },
                update = {
                    it.player = player
                    it.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    it.contentDescription = itemUi.item.title
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (!isPageActive || !isPlaying) {
            val playCd = if (isPageActive) {
                stringResource(R.string.quickbits_paused_cd)
            } else {
                stringResource(R.string.quickbits_play_cd)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Ink.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.25f),
                            spotColor = Color.Black.copy(alpha = 0.25f),
                        )
                        .clip(CircleShape)
                        .background(White.copy(alpha = 0.95f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = playCd,
                        tint = VillageTeal,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickBitsInfoAndControlsRow(
    itemUi: QuickBitItemUi,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previousCd = stringResource(R.string.quickbits_previous_cd)
    val downloadCd = stringResource(R.string.quickbits_download_cd)
    val downloadable = !itemUi.isDownloaded && !itemUi.isDownloading

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (downloadable) {
                        Modifier
                            .clickable(role = Role.Button, onClick = onDownloadClick)
                            .semantics(mergeDescendants = true) {
                                contentDescription = downloadCd
                                role = Role.Button
                            }
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = itemUi.item.title,
                style = PlayType.QuizQuestion.copy(lineHeight = 32.sp),
                color = White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.quickbits_meta_format,
                        itemUi.item.channel,
                        itemUi.item.durationSeconds / 60,
                        itemUi.item.durationSeconds % 60,
                    ),
                    style = PlayType.LabelS,
                    color = PlayroomColors.SanctuaryBoardSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StatusChip(
                    text = categoryDisplayName(itemUi.item.category),
                    kind = StatusChipKind.CategoryDark,
                    compact = true,
                )
                when {
                    itemUi.isDownloaded -> {
                        StatusChip(
                            text = stringResource(R.string.quickbits_offline_ready),
                            kind = StatusChipKind.NeutralDark,
                            compact = true,
                        )
                    }

                    itemUi.isDownloading -> {
                        StatusChip(
                            text = stringResource(
                                R.string.quickbits_downloading_pct,
                                itemUi.downloadProgressPercent,
                            ),
                            kind = StatusChipKind.NeutralDark,
                            compact = true,
                        )
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(White.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.quickbits_download),
                                style = PlayType.LabelS,
                                color = White,
                            )
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(White.copy(alpha = if (hasPrevious) 0.12f else 0.06f))
                    .clickable(
                        enabled = hasPrevious,
                        role = Role.Button,
                        onClick = onPrevious,
                    )
                    .semantics {
                        contentDescription = previousCd
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = null,
                    tint = if (hasPrevious) White else White.copy(alpha = 0.35f),
                    modifier = Modifier.size(26.dp),
                )
            }

            PlayPrimaryButton(
                text = stringResource(R.string.quickbits_next),
                onClick = onNext,
                enabled = hasNext,
                gold = true,
                trailing = {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = if (hasNext) Molasses else PlayroomColors.Muted,
                        modifier = Modifier.size(22.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun QuickBitsTopicsCard(
    categories: List<String>,
    selectedCategory: String,
    allItems: List<QuickBitItemUi>,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    CreamCard(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = WarmCardShadow,
                spotColor = WarmCardShadow,
            ),
        contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.quickbits_topics),
            style = PlayType.CardTitleS,
            color = Ink,
            modifier = Modifier
                .padding(start = 4.dp, end = 4.dp, bottom = 1.dp)
                .semantics { heading() },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory.equals(cat, ignoreCase = true)
                val count = remember(allItems, cat) {
                    if (cat.equals("all", ignoreCase = true)) {
                        allItems.size
                    } else {
                        allItems.count { it.item.category.equals(cat, ignoreCase = true) }
                    }
                }
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelectCategory(cat) },
                        )
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) VillageTeal else White)
                            .indication(interactionSource, LocalIndication.current)
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) White else topicDotColor(cat)),
                        )
                        Text(
                            text = categoryDisplayName(cat),
                            style = PlayType.Label,
                            color = if (isSelected) White else Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = count.toString(),
                            style = PlayType.LabelXS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = (if (isSelected) White else Ink).copy(alpha = 0.80f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickBitsUpNextCard(
    upNextItems: List<QuickBitItemUi>,
    isTopicEmpty: Boolean,
    onPlayItem: (QuickBitItemUi) -> Unit,
    onShowAll: () -> Unit,
    scrollable: Boolean,
    modifier: Modifier = Modifier,
) {
    CreamCard(
        modifier = modifier.shadow(
            elevation = 10.dp,
            shape = RoundedCornerShape(22.dp),
            ambientColor = WarmCardShadow,
            spotColor = WarmCardShadow,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.quickbits_up_next),
            style = PlayType.CardTitleS,
            color = Ink,
            modifier = Modifier
                .padding(horizontal = 0.dp)
                .semantics { heading() },
        )

        if (isTopicEmpty) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.quickbits_empty_topic),
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                )
                PlaySecondaryButton(
                    text = stringResource(R.string.quickbits_show_all),
                    onClick = onShowAll,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                upNextItems.forEach { itemUi ->
                    UpNextVideoRow(
                        itemUi = itemUi,
                        onClick = { onPlayItem(itemUi) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UpNextVideoRow(
    itemUi: QuickBitItemUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbnail = rememberThumbnailBitmap(itemUi.item.thumbnailUrl)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 0.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 96.dp, height = 54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(categoryFallbackBrush(itemUi.item.category)),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = White,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = itemUi.item.title,
                style = PlayType.LabelS.copy(fontSize = 13.sp, lineHeight = 16.sp),
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.quickbits_meta_format,
                    itemUi.item.channel,
                    itemUi.item.durationSeconds / 60,
                    itemUi.item.durationSeconds % 60,
                ),
                style = PlayType.BodyS.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = PlayroomColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun rememberThumbnailBitmap(url: String?): Bitmap? {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                java.net.URL(url).openStream().use(BitmapFactory::decodeStream)?.let(::trimBlackLetterbox)
            }.getOrNull()
        }
    }
    return bitmap
}

private fun trimBlackLetterbox(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width < 8 || height < 8) return bitmap

    val threshold = 16
    val maxVerticalTrim = (height * 0.25f).toInt()
    val maxHorizontalTrim = (width * 0.25f).toInt()
    val xStep = (width / 24).coerceAtLeast(1)
    val yStep = (height / 24).coerceAtLeast(1)

    fun isNearBlack(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return r <= threshold && g <= threshold && b <= threshold
    }

    fun isRowBlack(y: Int): Boolean {
        var x = 0
        while (x < width) {
            if (!isNearBlack(bitmap.getPixel(x, y))) return false
            x += xStep
        }
        return isNearBlack(bitmap.getPixel(width - 1, y))
    }

    fun isColBlack(x: Int, top: Int, bottom: Int): Boolean {
        var y = top
        while (y < bottom) {
            if (!isNearBlack(bitmap.getPixel(x, y))) return false
            y += yStep
        }
        return isNearBlack(bitmap.getPixel(x, bottom - 1))
    }

    var top = 0
    while (top < maxVerticalTrim && isRowBlack(top)) top++
    var bottom = 0
    while (bottom < maxVerticalTrim && isRowBlack(height - 1 - bottom)) bottom++
    val vTrim = minOf(top, bottom)

    val croppedTop = vTrim
    val croppedBottom = height - vTrim
    var left = 0
    while (left < maxHorizontalTrim && isColBlack(left, croppedTop, croppedBottom)) left++
    var right = 0
    while (right < maxHorizontalTrim && isColBlack(width - 1 - right, croppedTop, croppedBottom)) right++
    val hTrim = minOf(left, right)

    val newWidth = width - hTrim * 2
    val newHeight = height - vTrim * 2
    if ((vTrim == 0 && hTrim == 0) || newWidth < width / 2 || newHeight < height / 2) {
        return bitmap
    }
    return Bitmap.createBitmap(bitmap, hTrim, vTrim, newWidth, newHeight)
}

@Composable
private fun categoryDisplayName(category: String): String = when (category.lowercase()) {
    "all" -> stringResource(R.string.quickbits_all)
    "animals" -> stringResource(R.string.quickbits_topic_animals)
    "space" -> stringResource(R.string.quickbits_topic_space)
    "science" -> stringResource(R.string.quickbits_topic_science)
    "math" -> stringResource(R.string.quickbits_topic_math)
    else -> category.replaceFirstChar { it.uppercase() }
}

private fun topicDotColor(category: String): Color = when (category.lowercase()) {
    "all" -> VillageTeal
    "animals" -> LeafGreen
    "space" -> TopicSpaceDot
    "science" -> SkyBlue
    "math" -> SunshineGold
    else -> VillageTeal
}

private fun categoryFallbackBrush(category: String): Brush = when (category.lowercase()) {
    "animals" -> Brush.linearGradient(listOf(ThumbAnimalsStart, ThumbAnimalsEnd))
    "space" -> Brush.linearGradient(listOf(TopicSpaceDot, ThumbSpaceEnd))
    "science" -> Brush.linearGradient(listOf(ThumbScienceStart, ThumbScienceEnd))
    "math" -> Brush.linearGradient(listOf(SunshineGold, ThumbMathEnd))
    else -> Brush.linearGradient(listOf(ThumbAnimalsStart, ThumbAnimalsEnd))
}

private fun formatClockTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

@Preview(widthDp = 1200, heightDp = 800, showBackground = true)
@Composable
private fun QuickBitsScreenPreview() {
    val sampleItems = listOf(
        QuickBitItemUi(
            item = QuickBitItem(
                id = "qb-1",
                title = "Incredible Animal Senses",
                channel = "SciShow Kids",
                category = "animals",
                durationSeconds = 186,
                videoUrl = "",
            ),
            isDownloaded = true,
        ),
        QuickBitItemUi(
            item = QuickBitItem(
                id = "qb-2",
                title = "Ocean Giants: Whales & Sharks",
                channel = "BBC Earth Kids",
                category = "animals",
                durationSeconds = 269,
                videoUrl = "",
            ),
            isDownloaded = true,
        ),
        QuickBitItemUi(
            item = QuickBitItem(
                id = "qb-3",
                title = "3 Cool Facts About Cats!",
                channel = "Nat Geo Kids",
                category = "animals",
                durationSeconds = 218,
                videoUrl = "",
            ),
        ),
        QuickBitItemUi(
            item = QuickBitItem(
                id = "qb-4",
                title = "What Is a Nebula in Deep Space?",
                channel = "NASA Space Place",
                category = "space",
                durationSeconds = 168,
                videoUrl = "",
            ),
        ),
    )
    MaxinesWorldTheme {
        QuickBitsScreen(
            state = QuickBitsUiState(
                isLoading = false,
                items = sampleItems,
                selectedCategory = "all",
            ),
            onBack = {},
            onRefresh = {},
            onSelectCategory = {},
            onPlayVideo = {},
            onStopPlaying = {},
            onDownloadSingle = {},
        )
    }
}
