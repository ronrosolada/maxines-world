package com.maxinesworld.featureparent

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.VillageTeal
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

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(VillageTeal.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.SettingsBackupRestore, contentDescription = null, tint = VillageTeal)
                }
                Column {
                    Text("Progress backup", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
                    Text(
                        "Keep a copy of this tablet's progress, or move it to a replacement tablet.",
                        fontSize = 13.sp,
                        color = Ink.copy(alpha = 0.65f),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { exportLauncher.launch(exportFileName()) },
                    enabled = !state.busy,
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Export", modifier = Modifier.padding(start = 6.dp))
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json")) },
                    enabled = !state.busy,
                ) {
                    Icon(Icons.Filled.SettingsBackupRestore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Restore", modifier = Modifier.padding(start = 6.dp))
                }
            }

            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = VillageTeal)
            }

            state.message?.let { message ->
                Text(
                    message,
                    fontSize = 13.sp,
                    color = if (state.isError) Color(0xFF8B1A1A) else Ink.copy(alpha = 0.8f),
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
        title = { Text("Replace current progress?") },
        text = {
            Text(
                "Restoring replaces all progress on this tablet with the contents of the file. " +
                    "The current data is kept as a backup copy on this device.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun exportFileName(): String = "maxines-world-progress-${LocalDate.now()}.json"