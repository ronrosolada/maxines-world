package com.maxinesworld.featurerangerjournal

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayStaleBanner
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun rangerJournalViewModel(childId: String): RangerJournalViewModel {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { DataStoreJournalStore(context) }
    return viewModel(factory = RangerJournalViewModelFactory(childId, store))
}

@Composable
fun RangerJournalScreen(
    childId: String,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    modifier: Modifier = Modifier,
    /** Re-checked at dispatch so an expired session cannot open the share chooser. */
    isExportAuthorized: () -> Boolean = { false },
    /** Called when an export ends (chooser launched or selection cancelled). */
    onExportFinished: () -> Unit = {},
    /**
     * Opens the caregiver PIN gate. The callback must only run after a correct
     * PIN has started a live [com.maxinesworld.featureauth.ParentSession].
     */
    onRequestExportAuthorization: ((() -> Unit) -> Unit) = {},
    viewModel: RangerJournalViewModel = rangerJournalViewModel(childId),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var deleteCandidate by remember { mutableStateOf<JournalEntry?>(null) }
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var includeCaptions by remember { mutableStateOf(false) }

    // Re-sync when the screen re-enters composition (e.g. returning from the camera).
    LaunchedEffect(Unit) { viewModel.refresh() }
    val sceneNames = JournalScenes.all.associate { scene -> scene.id to sceneDisplayName(scene.id) }
    val totalLabel = stringResource(R.string.ranger_export_section_total)
    val takenLabel = stringResource(R.string.ranger_export_field_taken)
    val noteLabel = stringResource(R.string.ranger_export_field_note)
    val favoriteLabel = stringResource(R.string.ranger_export_field_favorite)
    val shareTitle = stringResource(R.string.ranger_share_intent_title)
    val backLabel = stringResource(R.string.ranger_back)
    val takePhotoLabel = stringResource(R.string.ranger_take_photo)
    val markFavoriteLabel = stringResource(R.string.ranger_mark_favorite)
    val unmarkFavoriteLabel = stringResource(R.string.ranger_unmark_favorite)
    val removePhotoLabel = stringResource(R.string.ranger_remove_photo)

    fun dispatchExport() {
        val entries = state.entries.filter { selected[it.id] == true }
        if (entries.isEmpty()) return
        if (!isExportAuthorized()) {
            // Keep the selection while the caregiver unlocks; the callback
            // re-enters this function only after a correct PIN.
            onRequestExportAuthorization { dispatchExport() }
            return
        }
        val markdown = RangerJournalExporter.exportMarkdown(
            entries = entries,
            sceneName = { sceneNames[it] ?: it },
            totalLabel = totalLabel,
            takenLabel = takenLabel,
            noteLabel = noteLabel,
            favoriteLabel = favoriteLabel,
            includeCaptions = includeCaptions,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_TEXT, markdown)
        }
        runCatching { context.startActivity(Intent.createChooser(send, shareTitle)) }
        selecting = false
        selected.clear()
        onExportFinished()
    }

    val playroomBackdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to PlayroomColors.SunsetBottom,
    )

    Box(modifier.fillMaxSize().background(playroomBackdrop)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 16.dp),
        ) {
            JournalHeader(
                photoCount = state.entries.size,
                onBack = onBack,
                onTakePhoto = onTakePhoto,
                // Selection needs no PIN: only the final Share asks the caregiver.
                onStartExport = { selecting = true },
                backLabel = backLabel,
                takePhotoLabel = takePhotoLabel,
                shareLabel = stringResource(R.string.ranger_share),
            )
            Spacer(Modifier.height(16.dp))
            if (selecting) {
                ExportSelectionBar(
                    selectedCount = selected.count { it.value },
                    includeCaptions = includeCaptions,
                    onToggleCaptions = { includeCaptions = !includeCaptions },
                    onCancel = {
                        selecting = false
                        selected.clear()
                        onExportFinished()
                    },
                    onShare = { dispatchExport() },
                )
                Spacer(Modifier.height(12.dp))
            }
            if (state.needsRepair) {
                PlayStaleBanner(
                    text = stringResource(R.string.ranger_journal_needs_repair),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            when {
                state.loading && state.entries.isEmpty() -> JournalEmptyLoading()
                state.entries.isEmpty() -> JournalEmptyState(onTakePhoto)
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 230.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.entries, key = JournalEntry::id) { entry ->
                        PolaroidJournalCard(
                            entry = entry,
                            sceneName = sceneNames[entry.sceneId] ?: entry.sceneId,
                            markFavoriteLabel = markFavoriteLabel,
                            unmarkFavoriteLabel = unmarkFavoriteLabel,
                            removePhotoLabel = removePhotoLabel,
                            selecting = selecting,
                            selected = selected[entry.id] == true,
                            onToggleSelected = { selected[entry.id] = selected[entry.id] != true },
                            onToggleFavorite = { viewModel.toggleFavorite(entry.id) },
                            onDelete = { deleteCandidate = entry },
                        )
                    }
                }
            }
        }
    }

    deleteCandidate?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = White,
            title = { Text(stringResource(R.string.ranger_remove_confirm_title), style = PlayType.CardTitle, color = Ink) },
            text = { Text(stringResource(R.string.ranger_remove_confirm_body), style = PlayType.Body, color = PlayroomColors.Muted) },
            confirmButton = {
                PlayPrimaryButton(
                    text = stringResource(R.string.ranger_remove_confirm),
                    onClick = {
                        viewModel.delete(entry.id)
                        deleteCandidate = null
                    },
                )
            },
            dismissButton = {
                PlaySecondaryButton(
                    text = stringResource(R.string.ranger_cancel),
                    onClick = { deleteCandidate = null },
                )
            },
        )
    }
}

@Composable
private fun JournalHeader(
    photoCount: Int,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onStartExport: (() -> Unit)?,
    backLabel: String,
    takePhotoLabel: String,
    shareLabel: String,
) {
    PlayTopBar(
        title = stringResource(R.string.ranger_journal_title),
        eyebrow = stringResource(R.string.ranger_photo_count, photoCount),
        onBack = onBack,
        backContentDescription = backLabel,
        right = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onStartExport != null) {
                    PlaySecondaryButton(
                        text = shareLabel,
                        onClick = onStartExport,
                        leading = {
                            Icon(Icons.Filled.Share, null, tint = VillageTeal, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Cream)
                        .clickable(role = Role.Button, onClick = onTakePhoto)
                        .semantics { contentDescription = takePhotoLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = VillageTeal, modifier = Modifier.size(26.dp))
                }
            }
        },
    )
}

@Composable
private fun ExportSelectionBar(
    selectedCount: Int,
    includeCaptions: Boolean,
    onToggleCaptions: () -> Unit,
    onCancel: () -> Unit,
    onShare: () -> Unit,
) {
    WhiteCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (selectedCount == 0) stringResource(R.string.ranger_export_select_prompt)
                    else stringResource(R.string.ranger_export_selected_count, selectedCount),
                    style = PlayType.Label,
                    color = Ink,
                    modifier = Modifier.weight(1f),
                )
                PlayPrimaryButton(
                    text = stringResource(R.string.ranger_export_share_action),
                    onClick = onShare,
                    enabled = selectedCount > 0,
                )
                PlaySecondaryButton(
                    text = stringResource(R.string.ranger_export_cancel_action),
                    onClick = onCancel,
                )
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggleCaptions),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = includeCaptions, onCheckedChange = { onToggleCaptions() })
                Text(
                    stringResource(R.string.ranger_export_include_notes),
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                )
            }
        }
    }
}

@Composable
private fun PolaroidJournalCard(
    entry: JournalEntry,
    sceneName: String,
    markFavoriteLabel: String,
    unmarkFavoriteLabel: String,
    removePhotoLabel: String,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
    onToggleSelected: () -> Unit = {},
) {
    val scene = JournalScenes.byId(entry.sceneId) ?: JournalScenes.tarsier
    val date = remember(entry.takenAtEpochMillis) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(entry.takenAtEpochMillis))
    }
    WhiteCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selecting) Modifier.clickable(onClick = onToggleSelected) else Modifier
            )
            .semantics(mergeDescendants = true) {
                contentDescription = if (selecting) {
                    (if (selected) "Selected" else "Not selected") + ", photo of $sceneName, $date"
                } else {
                    "Polaroid photo of $sceneName, $date${entry.caption.takeIf { it.isNotBlank() }?.let { ". $it" } ?: ""}"
                }
                role = Role.Image
            },
        contentPadding = PaddingValues(0.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                JournalSceneArtwork(scene, Modifier.fillMaxSize())
                if (entry.isFavorite) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = CircleShape,
                        color = SunshineGold.copy(alpha = 0.95f),
                    ) {
                        Icon(Icons.Filled.Star, stringResource(R.string.ranger_favorite), tint = White, modifier = Modifier.padding(8.dp).size(18.dp))
                    }
                }
                if (selecting) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        shape = CircleShape,
                        color = if (selected) VillageTeal else White.copy(alpha = 0.92f),
                    ) {
                        Icon(
                            if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) White else VillageTeal,
                            modifier = Modifier.padding(6.dp).size(26.dp),
                        )
                    }
                }
            }
            Column(Modifier.padding(16.dp)) {
                Text(sceneName, style = PlayType.CardTitleS, color = Ink)
                Text(date, style = PlayType.BodyS, color = PlayroomColors.Muted)
                if (entry.caption.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(entry.caption, style = PlayType.BodyS, color = Ink, maxLines = 3)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                            .clip(RoundedCornerShape(18.dp))
                            .background(Cream)
                            .clickable(role = Role.Button, onClick = { if (!selecting) onToggleFavorite() })
                            .semantics {
                                contentDescription = if (entry.isFavorite) unmarkFavoriteLabel else markFavoriteLabel
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (entry.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            null,
                            tint = if (entry.isFavorite) SunshineGold else PlayroomColors.Muted,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                            .clip(RoundedCornerShape(18.dp))
                            .background(Cream)
                            .clickable(role = Role.Button, onClick = { if (!selecting) onDelete() })
                            .semantics { contentDescription = removePhotoLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Delete, null, tint = Coral, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalEmptyState(onTakePhoto: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        HeroCard(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentPadding = PaddingValues(32.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.MenuBook, null, tint = VillageTeal, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.ranger_empty_title),
                    style = PlayType.CardTitle,
                    color = Ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.ranger_empty_body),
                    style = PlayType.Body,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                PlayPrimaryButton(
                    text = stringResource(R.string.ranger_take_photo),
                    onClick = onTakePhoto,
                    leading = {
                        Icon(Icons.Filled.CameraAlt, null, tint = White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                    },
                )
            }
        }
    }
}

@Composable
private fun JournalEmptyLoading() {
    Box(Modifier.fillMaxSize().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        PlayLoadingPanel()
    }
}

@Composable
internal fun sceneDisplayName(sceneId: String): String = when (sceneId) {
    "eagle" -> stringResource(R.string.ranger_scene_eagle)
    "tamaraw" -> stringResource(R.string.ranger_scene_tamaraw)
    "pawikan" -> stringResource(R.string.ranger_scene_pawikan)
    else -> stringResource(R.string.ranger_scene_tarsier)
}