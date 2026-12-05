package com.maxinesworld.featureparent

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlayProgressBar
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.ReviewText
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import java.time.LocalDate

/**
 * Caregiver-gated progress backup: export the household's data to a file the owner chooses,
 * and restore it later. Restore replaces the whole database, so it always goes through a
 * confirmation dialog.
 */
@Composable
internal fun ProgressRecoveryCard(viewModel: ProgressRecoveryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(viewModel::exportTo) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) pendingImport = uri }

    WhiteCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(
                    background = PlayroomColors.TealTile,
                    tint = VillageTeal,
                    icon = Icons.Filled.SettingsBackupRestore,
                    contentDescription = null,
                    size = 48.dp,
                )
                Column {
                    Text("Progress backup", style = PlayType.CardTitleS, color = Ink)
                    Text(
                        "Keep a copy of this tablet's progress, or move it to a replacement tablet.",
                        style = PlayType.BodyS,
                        color = PlayroomColors.Muted,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayPrimaryButton(
                    text = "Export",
                    onClick = { exportLauncher.launch(exportFileName()) },
                    enabled = !state.busy,
                    leading = {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    },
                )
                PlaySecondaryButton(
                    text = "Restore",
                    onClick = { importLauncher.launch(arrayOf("application/json")) },
                    enabled = !state.busy,
                    leading = {
                        Icon(Icons.Filled.SettingsBackupRestore, contentDescription = null, tint = VillageTeal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    },
                )
            }

            if (state.busy) {
                PlayProgressBar(progress = 0.5f, accent = VillageTeal, height = 8.dp)
            }

            state.message?.let { message ->
                Text(
                    message,
                    style = PlayType.BodyS,
                    color = if (state.isError) ReviewText else Ink,
                )
            }
        }
    }

    pendingImport?.let { uri ->
        RestoreConfirmDialog(
            onConfirm = {
                pendingImport = null
                viewModel.importFrom(uri)
            },
            onDismiss = { pendingImport = null },
        )
    }
}

/** Extracted so the wording and both actions can be tested without the system file picker. */
@Composable
internal fun RestoreConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = White,
        title = { Text("Replace current progress?", style = PlayType.CardTitle, color = Ink) },
        text = {
            Text(
                "Restoring replaces all progress on this tablet with the contents of the file. " +
                    "The current data is kept as a backup copy on this device.",
                style = PlayType.Body,
                color = PlayroomColors.Muted,
            )
        },
        confirmButton = { PlayPrimaryButton(text = "Restore", onClick = onConfirm) },
        dismissButton = { PlaySecondaryButton(text = "Cancel", onClick = onDismiss) },
    )
}

private fun exportFileName(): String = "maxines-world-progress-${LocalDate.now()}.json"