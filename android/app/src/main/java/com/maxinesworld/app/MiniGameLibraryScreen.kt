package com.maxinesworld.app

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LeafGreen
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.ReviewText
import com.maxinesworld.coredesignsystem.theme.SkyBlue
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import kotlinx.coroutines.launch

private data class BuiltInMiniGame(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val accent: Color,
    @DrawableRes val thumbnailRes: Int,
)

private val BuiltInMiniGames = listOf(
    BuiltInMiniGame(
        id = "cat-cafe",
        title = "Cat Café Dash",
        description = "Serve yummy food to animal friends!",
        category = "Playful",
        accent = Coral,
        thumbnailRes = com.maxinesworld.gamecatcafe.R.drawable.cat_cafe_background,
    ),
    BuiltInMiniGame(
        id = "pawprint-parkour",
        title = "Pawprint Parkour",
        description = "Jump and run along the trail!",
        category = "Adventure",
        accent = SkyBlue,
        thumbnailRes = com.maxinesworld.gamepawprintparkour.R.drawable.parkour_background,
    ),
    BuiltInMiniGame(
        id = "kitten-match",
        title = "Kitten Match",
        description = "Find animal friends hiding in pairs!",
        category = "Memory",
        accent = SunshineGold,
        thumbnailRes = com.maxinesworld.gamekittenmatch.R.drawable.ic_tamaraw,
    ),
    BuiltInMiniGame(
        id = "tarsier-canopy",
        title = "Tarsier Canopy",
        description = "Hop through the forest with Tarsier!",
        category = "Adventure",
        accent = LeafGreen,
        thumbnailRes = com.maxinesworld.gametarsiercanopy.R.drawable.ic_tarsier_canopy,
    ),
)

@Composable
fun MiniGameLibraryScreen(
    childId: String,
    rewardBreakId: String,
    onPlay: (String, Long) -> Unit,
    onPlayCatCafe: (Long) -> Unit = {},
    onPlayParkour: (Long) -> Unit = {},
    onPlayKittenMatch: (Long) -> Unit = {},
    onPlayTarsier: (Long) -> Unit = {},
    consumeOnBack: Boolean = false,
    onBack: () -> Unit,
    onReturnToVillage: () -> Unit,
    viewModel: RewardBreakViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }

    LaunchedEffect(childId, rewardBreakId) {
        viewModel.load(childId, rewardBreakId)
    }

    fun beginGame(launch: (Long) -> Unit) {
        if (starting) return
        starting = true
        scope.launch {
            val remaining = viewModel.begin(childId, rewardBreakId)
            starting = false
            remaining?.let(launch)
        }
    }

    fun finishBreak() {
        if (returning) return
        if ((state as? RewardBreakUiState.Ready)?.started != true) {
            onReturnToVillage()
            return
        }
        returning = true
        scope.launch {
            viewModel.consume(childId, rewardBreakId)
            onReturnToVillage()
        }
    }

    BackHandler(enabled = !returning) {
        if (consumeOnBack) finishBreak() else onBack()
    }

    when (val current = state) {
        RewardBreakUiState.Loading -> MiniGameLibraryLoading()
        is RewardBreakUiState.Unavailable -> MiniGameLibraryUnavailable(
            message = current.message,
            onReturnToVillage = onReturnToVillage,
        )
        is RewardBreakUiState.Ready -> {
            val breakExpired = current.remainingMillis <= 0L
            val minutes = current.remainingMillis / 60_000L
            val seconds = (current.remainingMillis % 60_000L) / 1_000L
            val backdrop = Brush.verticalGradient(
                0f to PlayroomColors.GoldTop,
                0.40f to PlayroomColors.GoldMid,
                1f to PlayroomColors.SunsetBottom,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backdrop),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 16.dp),
                ) {
                    PlayTopBar(
                        title = "Mini Games",
                        eyebrow = "Reward Break",
                        onBack = { if (consumeOnBack) finishBreak() else onBack() },
                        backContentDescription = if (consumeOnBack) "Return to Playroom" else "Back to reward break",
                        right = {
                            Row(
                                modifier = Modifier
                                    .bottomLip(999.dp, 3.dp, Color(0x215C2E00))
                                    .clip(CircleShape)
                                    .background(Cream)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = "Time remaining", tint = if (breakExpired) ReviewText else VillageTeal)
                                Text(
                                    "$minutes:${seconds.toString().padStart(2, '0')}",
                                    modifier = Modifier.padding(start = 6.dp),
                                    style = PlayType.Label,
                                    color = if (breakExpired) ReviewText else Ink,
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(16.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 190.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LibraryHeader(
                                durationMillis = current.durationMillis,
                                breakExpired = breakExpired,
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                PlaySecondaryButton(
                                    text = "Return to Playroom",
                                    onClick = ::finishBreak,
                                    enabled = !returning,
                                    leading = {
                                        Icon(Icons.Default.Home, contentDescription = "Playroom", tint = VillageTeal, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                    },
                                )
                            }
                        }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MenuSectionHeader(
                            title = "Maxine's World games",
                            subtitle = "Friendly games made for your reward break",
                        )
                    }
                    items(BuiltInMiniGames, key = { "built-in-${it.id}" }) { game ->
                        MiniGameChoiceCard(
                            title = game.title,
                            category = game.category,
                            description = game.description,
                            accent = game.accent,
                            enabled = !breakExpired && !starting,
                            onClick = {
                                beginGame { duration ->
                                    when (game.id) {
                                        "cat-cafe" -> onPlayCatCafe(duration)
                                        "pawprint-parkour" -> onPlayParkour(duration)
                                        "kitten-match" -> onPlayKittenMatch(duration)
                                        "tarsier-canopy" -> onPlayTarsier(duration)
                                    }
                                }
                            },
                        ) {
                            ArtworkThumbnail(game.thumbnailRes, game.accent)
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MenuSectionHeader(
                            title = "Friendly favorites",
                            subtitle = "Picked for Maxine — quick and playful",
                        )
                    }
                    items(
                        MiniGameShelf.shelfOrder(MiniGameCatalog.games).take(MiniGameShelf.kidFriendlyCount(MiniGameCatalog.games)),
                        key = EmbeddedMiniGame::slug,
                    ) { game ->
                        val accent = categoryAccent(game.category)
                        MiniGameChoiceCard(
                            title = game.title,
                            category = game.category.label,
                            description = game.description,
                            accent = accent,
                            titleColor = categoryTextColor(game.category),
                            enabled = !breakExpired && !starting,
                            onClick = { beginGame { duration -> onPlay(game.slug, duration) } },
                        ) {
                            ArtworkThumbnail(game.thumbnailRes, accent)
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MenuSectionHeader(
                            title = "Puzzle & classic games",
                            subtitle = "${MiniGameCatalog.games.size} more games, bundled for offline play",
                        )
                    }
                    items(
                        MiniGameShelf.shelfOrder(MiniGameCatalog.games).drop(MiniGameShelf.kidFriendlyCount(MiniGameCatalog.games)),
                        key = EmbeddedMiniGame::slug,
                    ) { game ->
                        val accent = categoryAccent(game.category)
                        MiniGameChoiceCard(
                            title = game.title,
                            category = game.category.label,
                            description = game.description,
                            accent = accent,
                            titleColor = categoryTextColor(game.category),
                            enabled = !breakExpired && !starting,
                            onClick = { beginGame { duration -> onPlay(game.slug, duration) } },
                        ) {
                            ArtworkThumbnail(game.thumbnailRes, accent)
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        AttributionCard()
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeader(durationMillis: Long, breakExpired: Boolean) {
    val durationMinutes = ((durationMillis + 59_999L) / 60_000L).coerceAtLeast(1L)
    CreamCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.SportsEsports, contentDescription = null, tint = VillageTeal, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                "Choose a game for your $durationMinutes-minute reward break.",
                style = PlayType.CardTitleS,
                color = Ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (breakExpired) {
                    "This reward break has finished."
                } else {
                    "All games work offline and are fun-only. They do not award stickers or tokens."
                },
                style = PlayType.BodyS,
                color = if (breakExpired) ReviewText else PlayroomColors.Muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MenuSectionHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)) {
        Text(title, style = PlayType.CardTitle, color = Ink)
        Text(subtitle, style = PlayType.BodyS, color = Ink)
    }
}

@Composable
private fun MiniGameChoiceCard(
    title: String,
    category: String,
    description: String,
    accent: Color,
    titleColor: Color = Ink,
    enabled: Boolean,
    onClick: () -> Unit,
    thumbnail: @Composable () -> Unit,
) {
    WhiteCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(256.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "$title. $description"
                role = Role.Button
                if (!enabled) disabled()
            },
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
            ) {
                thumbnail()
            }
            Column(Modifier.padding(14.dp)) {
                Text(
                    title,
                    style = PlayType.CardTitleS,
                    color = titleColor,
                    maxLines = 2,
                )
                Spacer(Modifier.height(4.dp))
                StatusChip(text = category, kind = StatusChipKind.Neutral, compact = true)
                Spacer(Modifier.height(6.dp))
                Text(
                    description,
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    maxLines = 3,
                )
            }
        }
    }
}

@Composable
private fun ArtworkThumbnail(@DrawableRes imageRes: Int, accent: Color) {
    Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.2f))) {
        Image(
            painter = painterResource(imageRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = 0.35f)))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(White.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.SportsEsports, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
        }
    }
}


@Composable
private fun AttributionCard() {
    CreamCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            "Offline game collection",
            style = PlayType.CardTitleS,
            color = Ink,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${BuiltInMiniGames.size + MiniGameCatalog.games.size} games are bundled locally. No account, analytics, or network access is used.",
            style = PlayType.BodyS,
            color = PlayroomColors.Muted,
        )
    }
}

private fun categoryAccent(category: EmbeddedMiniGameCategory): Color = when (category) {
    EmbeddedMiniGameCategory.ARCADE -> Coral
    EmbeddedMiniGameCategory.PUZZLE -> LeafGreen
    EmbeddedMiniGameCategory.BOARD -> SunshineGold
    EmbeddedMiniGameCategory.WORD -> SkyBlue
}

private fun categoryTextColor(category: EmbeddedMiniGameCategory): Color = when (category) {
    EmbeddedMiniGameCategory.ARCADE -> com.maxinesworld.coredesignsystem.theme.OnCoral
    EmbeddedMiniGameCategory.PUZZLE -> com.maxinesworld.coredesignsystem.theme.OnLeafGreen
    EmbeddedMiniGameCategory.BOARD -> com.maxinesworld.coredesignsystem.theme.OnGold
    EmbeddedMiniGameCategory.WORD -> com.maxinesworld.coredesignsystem.theme.OnSkyBlue
}

@Composable
private fun MiniGameLibraryLoading() {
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
private fun MiniGameLibraryUnavailable(
    message: String,
    onReturnToVillage: () -> Unit,
) {
    val backdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )
    Box(
        modifier = Modifier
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
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(message, textAlign = TextAlign.Center, style = PlayType.CardTitleS, color = Ink)
                Spacer(Modifier.height(20.dp))
                PlayPrimaryButton(text = "Back to Playroom", onClick = onReturnToVillage)
            }
        }
    }
}
