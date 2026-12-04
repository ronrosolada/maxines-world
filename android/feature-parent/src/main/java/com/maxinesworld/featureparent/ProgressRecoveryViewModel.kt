package com.maxinesworld.featureparent

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.coredatabase.snapshot.ProgressSnapshotStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Drives the caregiver-gated progress export/import card. */
@HiltViewModel
class ProgressRecoveryViewModel @Inject constructor(
    private val store: ProgressSnapshotStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    data class UiState(
        val busy: Boolean = false,
        val message: String? = null,
        val isError: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun exportTo(uri: Uri) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.value = UiState(busy = true)
            val outcome = runCatching {
                val stream = context.contentResolver.openOutputStream(uri, "wt")
                    ?: error("That location cannot be written")
                stream.use { store.export(it) }
            }
            _state.value = outcome.fold(
                onSuccess = {
                    UiState(
                        message = "Saved ${it.rowCount} rows from ${it.tableCount} tables " +
                            "(check ${it.sha256.take(8)}). Keep this file somewhere safe.",
                    )
                },
                onFailure = { UiState(message = it.message ?: "Export failed", isError = true) },
            )
        }
    }

    fun importFrom(uri: Uri) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.value = UiState(busy = true)
            val outcome = runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("That file cannot be read")
                stream.use { store.importFrom(it) }
            }
            _state.value = outcome.fold(
                onSuccess = {
                    UiState(
                        message = "Restored ${it.rowCount} rows across ${it.tableCount} tables " +
                            "(check ${it.sha256.take(8)}). A copy of the previous progress is kept.",
                    )
                },
                onFailure = { UiState(message = it.message ?: "Restore failed", isError = true) },
            )
        }
    }
}