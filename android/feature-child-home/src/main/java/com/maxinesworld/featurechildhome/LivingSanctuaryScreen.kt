package com.maxinesworld.featurechildhome

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LeafGreen
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.SkyBlue
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import com.maxinesworld.featurerewards.HabitatAnchor
import com.maxinesworld.featurerewards.SanctuaryCareEngine
import com.maxinesworld.featurerewards.SanctuaryCatalog
import com.maxinesworld.featurerewards.SanctuaryResident
import com.maxinesworld.featurerewards.SanctuaryScene
import com.maxinesworld.featurerewards.SanctuaryTimePeriod
import com.maxinesworld.featurerewards.SanctuaryTreat
import com.maxinesworld.featurerewards.TreatShopItem
import com.maxinesworld.featurerewards.WildlifeHabitatAffinity
import java.util.Calendar
import java.util.Locale

private val SanctuaryOverlayLip = Color(0x215C2E00)
private val SanctuaryOverlayCream = Cream.copy(alpha = 0.94f)
private val SanctuaryTreatUnselectedBorder = Color(0xFFE9DFC8)
private val SanctuaryWildFigsDot = Color(0xFF8E5A9E)
private val SanctuaryHeartColor = Color(0xFFE84A67)
private val SanctuaryGroundShadowColor = Color(0x471E3214)

@Composable
fun LivingSanctuaryRoute(
    onBack: () -> Unit,
    viewModel: LivingSanctuaryViewModel,
    onOpenJournal: () -> Unit = {},
    onTreatShopClick: () -> Unit = {},
    // F12: the quest lives on Home, which is where Back returns to.
    onOpenQuest: () -> Unit = onBack,
) {
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val decorations by viewModel.decorations.collectAsStateWithLifecycle()
    LivingSanctuaryScreen(
        scene = scene,
        onBack = onBack,
        onOpenJournal = onOpenJournal,
        decorations = decorations,
        onTreatShopClick = onTreatShopClick,
        onOpenQuest = onOpenQuest,
    )
}

@Composable
fun LivingSanctuaryScreen(
    scene: SanctuaryScene,
    onBack: () -> Unit,
    onOpenJournal: () -> Unit = {},
    decorations: List<TreatShopItem> = emptyList(),
    onTreatShopClick: () -> Unit = {},
    earnedPieces: Int? = null,
    totalPieces: Int = SanctuaryCatalog.pieces.size,
    onOpenQuest: () -> Unit = onBack,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalAnimationsDisabled.current
    val audio = remember { SanctuaryAudioEngine(context) }
    var filipino by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<WildlifeHabitatAffinity?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var chosenTreat by remember { mutableStateOf<SanctuaryTreat?>(null) }
    var fedBadge by remember { mutableStateOf<String?>(null) }
    val timePeriod = remember { SanctuaryCareEngine.timePeriod(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        tts = TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS }
        onDispose { tts?.shutdown(); audio.close() }
    }
    LaunchedEffect(timePeriod) { audio.ambientCue(timePeriod == SanctuaryTimePeriod.NIGHT) }
    // G-A4: name a just-bought decoration once, the first time she sees it here.
    LaunchedEffect(decorations) {
        if (decorations.isEmpty()) return@LaunchedEffect
        val prefs = context.getSharedPreferences("sanctuary_decorations", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        val fresh = decorations.filterNot { it.id in seen }
        if (fresh.isNotEmpty()) {
            val names = fresh.joinToString(", ") { it.name }
            statusMessage = if (filipino) {
                "Bago sa santuwaryo: $names!"
            } else {
                "New in the sanctuary: $names!"
            }
            prefs.edit().putStringSet("seen", seen + fresh.map { it.id }).apply()
        }
    }

    val defaultStatusMessage = if (scene.residents.isEmpty()) {
        stringResource(
            if (filipino) R.string.sanctuary_milo_welcome_empty_filipino
            else R.string.sanctuary_milo_welcome_empty,
        )
    } else if (filipino) {
        stringResource(R.string.sanctuary_milo_welcome_visiting_filipino, scene.residents.size)
    } else {
        pluralStringResource(R.plurals.sanctuary_milo_welcome_visiting, scene.residents.size, scene.residents.size)
    }
    val treatReadyTemplate = stringResource(
        if (filipino) R.string.sanctuary_treat_ready_filipino else R.string.sanctuary_treat_ready,
        "%1\$s",
    )

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val safeBottomInset = safeInsets.calculateBottomPadding()
    val safeTopInset = safeInsets.calculateTopPadding()
    val careBarBottomPadding = 24.dp + safeBottomInset
    var careBarHeight by remember { mutableStateOf(116.dp) }
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize().background(Color(0xFF9CCB6B))) {
        Image(
            painter = painterResource(R.drawable.sanctuary_backdrop),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(atmosphereColor(timePeriod)))

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compactHeight = maxHeight < 520.dp
            val compactWidth = maxWidth < 900.dp
            val twoRowTopBar = maxWidth < 600.dp
            val topBarExtra = if (twoRowTopBar) TwoRowTopBarExtra else 0.dp

            scene.residents.sortedBy { it.anchor.zIndex }.forEach { resident ->
                val awake = SanctuaryCareEngine.isAwake(resident.species.activityPeriod, timePeriod)
                val layout = sanctuaryResidentLayout(
                    anchor = resident.anchor,
                    width = maxWidth,
                    height = maxHeight,
                    careBarHeight = careBarHeight,
                    topBarHeight = 96.dp + topBarExtra + safeTopInset,
                    careBarBottomPadding = careBarBottomPadding,
                )
                ResidentAnimal(
                    r = resident,
                    reduced = reduceMotion,
                    awake = awake,
                    happy = fedBadge == resident.species.badgeId,
                    modifier = Modifier
                        .offset(layout.left, layout.top)
                        .size(layout.size)
                        .clickable {
                            val treat = chosenTreat
                            if (treat != null) {
                                val result = SanctuaryCareEngine.feed(resident.species, treat)
                                statusMessage = if (filipino) result.messageFilipino else result.messageEnglish
                                if (result.accepted) {
                                    fedBadge = resident.species.badgeId
                                    audio.feedingMunch()
                                } else {
                                    audio.discovery()
                                }
                                chosenTreat = null
                            } else {
                                selected = resident.species
                                audio.discovery()
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                )
            }

            val empty = scene.residents.isEmpty()
            // F12 / V15: on a short screen the floating banner covered the scene, so the
            // status line moves into the CareBar header instead.
            val foldStatusIntoCareBar = compactHeight
            if (!empty && !foldStatusIntoCareBar) {
                // Informational feedback banner (bottom-start, above care bar)
                SanctuaryStatusBanner(
                    message = statusMessage ?: defaultStatusMessage,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        // Sits on the measured bar: the 2x2 compact bar is taller than 150 dp.
                        .padding(start = 28.dp, bottom = careBarHeight + careBarBottomPadding + 8.dp),
                )
            }

            // Top bar overlay
            SanctuaryTopBar(
                residentCount = scene.residents.size,
                earnedPieces = earnedPieces,
                totalPieces = totalPieces,
                filipino = filipino,
                compactWidth = compactWidth,
                twoRows = twoRowTopBar,
                onBack = onBack,
                onSelectLanguage = { isFilipino -> filipino = isFilipino },
                onTreatShopClick = onTreatShopClick,
                onOpenJournal = onOpenJournal,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = 20.dp, start = 24.dp, end = 24.dp),
            )

            // Decorations strip under the top bar (right-aligned)
            if (decorations.isNotEmpty()) {
                DecorationsStrip(
                    decorations = decorations,
                    filipino = filipino,
                    onDecorationClick = { item ->
                        statusMessage = if (filipino) {
                            "${item.name}. Palamuti para sa santuwaryo."
                        } else {
                            "${item.name}. ${item.description}"
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(top = 92.dp + topBarExtra, end = 24.dp),
                )
            }

            if (empty) {
                // F12 / L20: no residents means nothing to feed, so one compact invitation
                // pill replaces the CareBar and the floating banner.
                SanctuaryInvitationPill(
                    message = statusMessage ?: defaultStatusMessage,
                    filipino = filipino,
                    onOpenQuest = onOpenQuest,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(bottom = careBarBottomPadding, start = 16.dp, end = 16.dp),
                )
            } else CareBar(
                selected = chosenTreat,
                filipino = filipino,
                reduceMotion = reduceMotion,
                compactWidth = maxWidth < 600.dp,
                statusLine = if (foldStatusIntoCareBar) statusMessage else null,
                onSelect = { treat ->
                    if (chosenTreat == treat) {
                        chosenTreat = null
                        statusMessage = null
                    } else {
                        chosenTreat = treat
                        val label = if (filipino) treat.labelFilipino else treat.labelEnglish
                        statusMessage = String.format(treatReadyTemplate, label)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = careBarBottomPadding, start = 16.dp, end = 16.dp)
                    .onSizeChanged { careBarHeight = density.run { it.height.toDp() } },
            )
        }
    }

    selected?.let { animal ->
        ResidentDetailDialog(
            animal = animal,
            filipino = filipino,
            onDismiss = { selected = null },
            onListen = {
                val text = if (filipino) animal.factFilipino else animal.factEnglish
                val locale = if (filipino) Locale.Builder().setLanguage("fil").setRegion("PH").build() else Locale.US
                val voice = tts
                val unavailable = if (filipino) {
                    "Walang boses na naka-install para sa Filipino. Basahin natin nang sabay!"
                } else {
                    "No voice is installed for this language. Let's read it together!"
                }
                val languageResult = voice?.setLanguage(locale)
                val spoke = voice != null && ttsReady &&
                    hasInstalledVoice(voice, locale, isOnline(context)) &&
                    languageResult != TextToSpeech.LANG_MISSING_DATA &&
                    languageResult != TextToSpeech.LANG_NOT_SUPPORTED &&
                    voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, animal.badgeId) != TextToSpeech.ERROR
                if (!spoke) statusMessage = unavailable
            },
        )
    }
}

@Composable
private fun SanctuaryTopBar(
    residentCount: Int,
    earnedPieces: Int?,
    totalPieces: Int,
    filipino: Boolean,
    compactWidth: Boolean,
    twoRows: Boolean,
    onBack: () -> Unit,
    onSelectLanguage: (Boolean) -> Unit,
    onTreatShopClick: () -> Unit,
    onOpenJournal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val exitDescription = stringResource(R.string.sanctuary_exit_description)
    val journalDescription = stringResource(R.string.sanctuary_journal_description)
    val languageGroupDescription = stringResource(R.string.sanctuary_language_group)
    val title = stringResource(if (filipino) R.string.sanctuary_title_filipino else R.string.sanctuary_title)
    val friendsText = if (filipino) {
        stringResource(R.string.sanctuary_friends_visiting_filipino, residentCount)
    } else {
        pluralStringResource(R.plurals.sanctuary_friends_visiting, residentCount, residentCount)
    }
    val subtitle = if (earnedPieces != null) {
        val piecesText = stringResource(
            if (filipino) R.string.sanctuary_pieces_built_filipino else R.string.sanctuary_pieces_built,
            earnedPieces,
            totalPieces,
        )
        stringResource(R.string.sanctuary_subtitle_joined, friendsText, piecesText)
    } else {
        friendsText
    }
    val treatShopLabel = stringResource(R.string.sanctuary_treat_shop)
    val rangerJournalLabel = stringResource(R.string.sanctuary_ranger_journal)

    val backButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(56.dp)
                .bottomLip(18.dp, 3.dp, SanctuaryOverlayLip)
                .clip(RoundedCornerShape(18.dp))
                .background(SanctuaryOverlayCream)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = exitDescription },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(28.dp),
            )
        }
    }
    val titlePill: @Composable (Modifier, Int) -> Unit = { pillModifier, titleSp ->
        Column(
            modifier = pillModifier
                .bottomLip(20.dp, 3.dp, SanctuaryOverlayLip)
                .clip(RoundedCornerShape(20.dp))
                .background(SanctuaryOverlayCream)
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = titleSp.sp,
                    lineHeight = (titleSp + 6).sp,
                ),
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = subtitle,
                style = PlayType.LabelS,
                color = PlayroomColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val languageToggle: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .bottomLip(18.dp, 3.dp, SanctuaryOverlayLip)
                .clip(RoundedCornerShape(18.dp))
                .background(SanctuaryOverlayCream)
                .padding(horizontal = 2.dp)
                .selectableGroup()
                .semantics { contentDescription = languageGroupDescription },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LanguageSegmentButton(
                label = stringResource(R.string.sanctuary_language_english),
                isSelected = !filipino,
                onClick = { onSelectLanguage(false) },
            )
            LanguageSegmentButton(
                label = stringResource(R.string.sanctuary_language_filipino),
                isSelected = filipino,
                onClick = { onSelectLanguage(true) },
            )
        }
    }
    val treatShopButton: @Composable () -> Unit = {
        SanctuaryTopBarActionButton(
            icon = Icons.Outlined.ShoppingBag,
            label = treatShopLabel,
            showLabel = !compactWidth,
            contentDescription = if (compactWidth) treatShopLabel else null,
            onClick = onTreatShopClick,
        )
    }
    val journalButton: @Composable () -> Unit = {
        SanctuaryTopBarActionButton(
            icon = Icons.Outlined.PhotoCamera,
            label = rangerJournalLabel,
            showLabel = !compactWidth,
            contentDescription = journalDescription,
            onClick = onOpenJournal,
        )
    }

    if (twoRows) {
        // F27 / L07: below 600 dp a single row squeezed the language toggle unreadable
        // and pushed Treat Shop and Ranger Journal out of the window.
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(TopBarRowGap),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                backButton()
                titlePill(Modifier.weight(1f), 20)
                treatShopButton()
                journalButton()
            }
            Box(Modifier.align(Alignment.End)) { languageToggle() }
        }
        return
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Back button
        backButton()

        // 2. Title pill
        titlePill(Modifier, 26)

        Spacer(Modifier.weight(1f))

        // 4. Language segmented control
        languageToggle()

        // 5. Treat Shop button
        treatShopButton()

        // 6. Ranger Journal button
        journalButton()
    }
}

private val TopBarRowGap = 8.dp

/** Extra height of the two-row top bar: the 56 dp language row plus the row gap. */
private val TwoRowTopBarExtra = 56.dp + TopBarRowGap

@Composable
private fun LanguageSegmentButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (isSelected) VillageTeal else Color.Transparent)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = PlayType.Label.copy(fontSize = 15.sp),
                color = if (isSelected) White else Ink,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SanctuaryTopBarActionButton(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
            .bottomLip(18.dp, 3.dp, SanctuaryOverlayLip)
            .clip(RoundedCornerShape(18.dp))
            .background(SanctuaryOverlayCream)
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = if (showLabel) 18.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Ink,
            modifier = Modifier.size(24.dp),
        )
        if (showLabel) {
            Text(
                text = label,
                style = PlayType.Label.copy(fontSize = 15.sp),
                color = Ink,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DecorationsStrip(
    decorations: List<TreatShopItem>,
    filipino: Boolean,
    onDecorationClick: (TreatShopItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val heading = stringResource(
        if (filipino) R.string.sanctuary_decorations_heading_filipino
        else R.string.sanctuary_decorations_heading,
    )
    Row(
        modifier = modifier
            .bottomLip(18.dp, 3.dp, SanctuaryOverlayLip)
            .clip(RoundedCornerShape(18.dp))
            .background(SanctuaryOverlayCream)
            .horizontalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = heading,
            style = PlayType.LabelS,
            color = PlayroomColors.Muted,
            modifier = Modifier.padding(end = 4.dp),
        )
        decorations.forEach { item ->
            val description = stringResource(
                if (filipino) R.string.sanctuary_decoration_description_filipino
                else R.string.sanctuary_decoration_description,
                item.name,
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clickable(role = Role.Button) { onDecorationClick(item) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = description
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PlayroomColors.NavSelected),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pets,
                        contentDescription = null,
                        tint = VillageTeal,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SanctuaryStatusBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .widthIn(max = 300.dp)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Ink.copy(alpha = 0.20f),
                spotColor = Ink.copy(alpha = 0.20f),
            )
            .clip(shape)
            .background(White)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = message,
            style = PlayType.Label,
            color = Ink,
        )
    }
}

@Composable
private fun SanctuaryInvitationPill(
    message: String,
    filipino: Boolean,
    onOpenQuest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    val action = stringResource(
        if (filipino) R.string.sanctuary_open_quest_filipino else R.string.sanctuary_open_quest,
    )
    Row(
        modifier = modifier
            .widthIn(max = 560.dp)
            .testTag("sanctuary-invitation-pill")
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Ink.copy(alpha = 0.20f),
                spotColor = Ink.copy(alpha = 0.20f),
            )
            .clip(shape)
            .background(White.copy(alpha = 0.94f))
            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = PlayType.Label,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(VillageTeal)
                .clickable(role = Role.Button, onClick = onOpenQuest)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = action,
                style = PlayType.Label,
                color = White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ResidentDetailDialog(
    animal: WildlifeHabitatAffinity,
    filipino: Boolean,
    onDismiss: () -> Unit,
    onListen: () -> Unit,
) {
    val context = LocalContext.current
    val drawable = remember(animal.badgeId) { residentDrawable(context, animal.badgeId) }
    val name = if (filipino) animal.nameFilipino else animal.nameEnglish
    val habitat = if (filipino) animal.habitatFilipino else animal.habitatEnglish
    val fact = if (filipino) animal.factFilipino else animal.factEnglish
    val listenText = stringResource(if (filipino) R.string.sanctuary_listen_filipino else R.string.sanctuary_listen)
    val closeText = stringResource(if (filipino) R.string.sanctuary_close_filipino else R.string.sanctuary_close)

    Dialog(onDismissRequest = onDismiss) {
        HeroCard(
            modifier = Modifier.widthIn(max = 520.dp),
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(PlayroomColors.StickerWonStart)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(drawable),
                        contentDescription = name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                    ),
                    color = Ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = habitat,
                    style = PlayType.Label,
                    color = VillageTeal,
                )
                Text(
                    text = fact,
                    style = PlayType.BodyL,
                    color = Ink,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = animal.signatureBehavior,
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlayPrimaryButton(
                        text = listenText,
                        onClick = onListen,
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = White,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(22.dp),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PlaySecondaryButton(
                        text = closeText,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

internal fun hasInstalledVoice(tts: TextToSpeech, locale: Locale, online: Boolean): Boolean {
    val voices = tts.voices ?: return true
    val exact = voices.firstOrNull {
        it.locale.language == locale.language &&
            (locale.country.isEmpty() || it.locale.country == locale.country)
    }
    val voice = exact ?: voices.firstOrNull { it.locale.language == locale.language } ?: return false
    if (voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) return false
    return !voice.isNetworkConnectionRequired || online
}

internal fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

internal data class SanctuaryResidentLayout(val left: Dp, val top: Dp, val size: Dp)

/**
 * T3.11: residents are laid out in the band between the top controls and the
 * treat bar, and sized from the smaller screen dimension. A percentage of the
 * full window put animals underneath the bar on 640x360dp or landscape.
 */
internal fun sanctuaryResidentLayout(
    anchor: HabitatAnchor,
    width: Dp,
    height: Dp,
    careBarHeight: Dp,
    topBarHeight: Dp = 96.dp,
    careBarBottomPadding: Dp = 74.dp,
    verticalGap: Dp = 8.dp,
): SanctuaryResidentLayout {
    val usableHeight = (height - topBarHeight - careBarHeight - careBarBottomPadding - verticalGap)
        .coerceAtLeast(80.dp)
    val size = (anchor.scale * minOf(width.value, height.value)).dp
        .coerceIn(72.dp, minOf(420.dp, usableHeight))
    val maxLeft = (width - size).coerceAtLeast(0.dp)
    val maxTop = (topBarHeight + usableHeight - size).coerceAtLeast(topBarHeight)
    val left = (width * anchor.x - size / 2f).coerceIn(0.dp, maxLeft)
    val top = (topBarHeight + usableHeight * anchor.y - size / 2f).coerceIn(topBarHeight, maxTop)
    return SanctuaryResidentLayout(left = left, top = top, size = size)
}

private fun atmosphereColor(period: SanctuaryTimePeriod) = when (period) {
    SanctuaryTimePeriod.MORNING_DAY -> Color.White.copy(alpha = .03f)
    SanctuaryTimePeriod.DUSK -> Color(0xFFFF9D45).copy(alpha = .12f)
    SanctuaryTimePeriod.NIGHT -> Color(0xFF17204F).copy(alpha = .26f)
}

private fun treatDotColor(treat: SanctuaryTreat): Color = when (treat) {
    SanctuaryTreat.WILD_FIGS -> SanctuaryWildFigsDot
    SanctuaryTreat.SWEET_NECTAR -> SunshineGold
    SanctuaryTreat.RIVER_MINNOW -> SkyBlue
    SanctuaryTreat.FRESH_LEAVES -> LeafGreen
}

@Composable
private fun CareBar(
    selected: SanctuaryTreat?,
    filipino: Boolean,
    reduceMotion: Boolean,
    compactWidth: Boolean,
    statusLine: String?,
    onSelect: (SanctuaryTreat) -> Unit,
    modifier: Modifier,
) {
    val prompt = stringResource(
        if (filipino) R.string.sanctuary_care_prompt_filipino else R.string.sanctuary_care_prompt,
    )
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .widthIn(max = 692.dp)
            .fillMaxWidth()
            .testTag("sanctuary-care-bar")
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Ink.copy(alpha = 0.22f),
                spotColor = Ink.copy(alpha = 0.22f),
            )
            .clip(shape)
            .background(White.copy(alpha = 0.94f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = statusLine ?: prompt,
            style = PlayType.Label,
            color = Ink,
            modifier = if (statusLine != null) {
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            } else {
                Modifier
            },
        )
        if (compactWidth) {
            // F32 / L21: a sideways-scrolling row clipped River Minnow and hid Fresh
            // Leaves at 411 dp; two rows of two keep every treat on screen.
            SanctuaryTreat.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { treat ->
                        TreatButton(
                            treat = treat,
                            isSelected = selected == treat,
                            filipino = filipino,
                            reduceMotion = reduceMotion,
                            onClick = { onSelect(treat) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SanctuaryTreat.entries.forEach { treat ->
                    TreatButton(
                        treat = treat,
                        isSelected = selected == treat,
                        filipino = filipino,
                        reduceMotion = reduceMotion,
                        onClick = { onSelect(treat) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Static Canvas art: no motion even when LocalAnimationsDisabled is true. */
@Composable
private fun TreatGlyph(treat: SanctuaryTreat) {
    val compact = LocalDensity.current.fontScale >= 1.3f
    val ink = treatDotColor(treat)
    Canvas(Modifier.size(if (compact) 24.dp else 32.dp).testTag("treat-glyph-${treat.name}")) {
        drawCircle(ink.copy(alpha = .16f))
        val u = size.width / 32f
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        fun path(block: Path.() -> Unit) = Path().apply(block)
        when (treat) {
            SanctuaryTreat.WILD_FIGS -> {
                drawPath(path {
                    moveTo(16*u, 6*u)
                    cubicTo(13*u, 13*u, 7*u, 13*u, 8*u, 21*u)
                    cubicTo(9*u, 29*u, 24*u, 29*u, 24*u, 20*u)
                    cubicTo(24*u, 13*u, 18*u, 12*u, 16*u, 6*u)
                    close()
                }, ink)
                drawOval(White.copy(alpha = .8f), point(13f, 15f), Size(6*u, 10*u))
                drawLine(ink, point(16f, 18f), point(16f, 23f), 1.5f*u)
            }
            SanctuaryTreat.SWEET_NECTAR -> {
                drawPath(path {
                    moveTo(16*u, 5*u)
                    cubicTo(14*u, 11*u, 8*u, 16*u, 8*u, 21*u)
                    cubicTo(8*u, 30*u, 24*u, 30*u, 24*u, 21*u)
                    cubicTo(24*u, 16*u, 18*u, 11*u, 16*u, 5*u)
                    close()
                }, ink)
                drawLine(White.copy(alpha = .85f), point(12f, 19f), point(12f, 23f), 3*u)
            }
            SanctuaryTreat.RIVER_MINNOW -> {
                drawPath(path {
                    moveTo(11*u, 16*u); lineTo(5*u, 10*u); lineTo(5*u, 22*u); close()
                }, ink)
                drawOval(ink, point(9f, 10f), Size(18*u, 12*u))
                drawPath(path {
                    moveTo(13*u, 16*u); lineTo(18*u, 12*u); lineTo(18*u, 20*u); close()
                }, White.copy(alpha = .8f))
                drawCircle(Ink, 1.3f*u, point(23f, 15f))
            }
            SanctuaryTreat.FRESH_LEAVES -> {
                drawPath(path {
                    moveTo(6*u, 26*u)
                    cubicTo(4*u, 10*u, 15*u, 5*u, 27*u, 6*u)
                    cubicTo(27*u, 20*u, 20*u, 28*u, 6*u, 26*u)
                    close()
                }, ink)
                drawLine(White.copy(alpha = .85f), point(8f, 24f), point(23f, 10f), 2*u)
                drawLine(White.copy(alpha = .85f), point(15f, 17f), point(15f, 11f), 1.5f*u)
            }
        }
    }
}

@Composable
private fun TreatButton(
    treat: SanctuaryTreat,
    isSelected: Boolean,
    filipino: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val background by animateColorAsState(
        targetValue = if (isSelected) VillageTeal else Cream,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "treatBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) PlayroomColors.TealPressed else SanctuaryTreatUnselectedBorder,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "treatBorder",
    )
    val textColor = if (isSelected) White else Ink
    val label = if (filipino) treat.labelFilipino else treat.labelEnglish

    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(background)
            .border(2.dp, borderColor, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { selected = isSelected }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TreatGlyph(treat)
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = PlayType.Label.copy(fontSize = 15.sp),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Badge ids map 1:1 onto bundled art: `bird_eagle` -> `animal_bird_eagle`
 * (H3). Resolution is by name because the drawables live in another module.
 */
@android.annotation.SuppressLint("DiscouragedApi")
internal fun residentDrawable(context: Context, badgeId: String): Int {
    val name = "animal_$badgeId"
    val id = context.resources.getIdentifier(name, "drawable", context.packageName)
    return if (id != 0) id else R.drawable.animal_philippine_crocodile
}

@Composable
private fun ResidentAnimal(
    r: SanctuaryResident,
    reduced: Boolean,
    awake: Boolean,
    happy: Boolean,
    modifier: Modifier,
) {
    val transition = rememberInfiniteTransition(label = "animalIdle")
    val motion by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (reduced || !awake) 0f else if (happy) 9f else 4f,
        animationSpec = infiniteRepeatable(tween(if (happy) 260 else 1400), RepeatMode.Reverse),
        label = "idle",
    )
    val context = LocalContext.current
    val drawable = remember(r.species.badgeId) { residentDrawable(context, r.species.badgeId) }
    val painter = painterResource(drawable)

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = motion
                alpha = if (awake) 1f else .68f
            }
            .testTag("resident_${r.species.badgeId}"),
    ) {
        // Soft ground shadow (70% x 12% ellipse)
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
                .fillMaxWidth(0.70f)
                .fillMaxHeight(0.12f),
        ) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(SanctuaryGroundShadowColor, Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = (size.width / 2f).coerceAtLeast(1f),
                ),
            )
        }

        // Die-cut white sticker outline (DESIGN.md §2.4)
        val outlineOffsets = listOf(
            Offset(3f, 0f),
            Offset(-3f, 0f),
            Offset(0f, 3f),
            Offset(0f, -3f),
        )
        outlineOffsets.forEach { delta ->
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(White),
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = delta.x.dp, y = delta.y.dp),
            )
        }

        Image(
            painter = painter,
            contentDescription = r.species.nameEnglish,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )

        if (happy) {
            Text(
                text = "♥",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-6).dp),
                color = SanctuaryHeartColor,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
