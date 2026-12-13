package io.github.zzeehhqo59.yt

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TakeoutMessage { EMPTY, INDEX_ONLY, INVALID, IMPORTED, FAILED }
internal data class TakeoutUiState(val busy: Boolean = false, val preview: TakeoutPreview? = null, val message: TakeoutMessage? = null, val report: TakeoutPreview? = null)

internal class TakeoutViewModel(application: Application) : AndroidViewModel(application) {
    private val library = AppGraph.library(application)
    private val mutable = MutableStateFlow(TakeoutUiState())
    val state = mutable.asStateFlow()

    fun inspect(uris: List<Uri>) {
        if (mutable.value.busy || uris.isEmpty()) return
        mutable.value = TakeoutUiState(busy = true)
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { TakeoutImporter.read(getApplication<Application>(), uris) }
                mutable.value = if (result.library.count == 0) TakeoutUiState(message = when {
                    result.indexOnly -> TakeoutMessage.INDEX_ONLY
                    result.failedFiles + result.failedArchives > 0 -> TakeoutMessage.INVALID
                    else -> TakeoutMessage.EMPTY
                }, report = result) else TakeoutUiState(preview = result)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.value = TakeoutUiState(message = TakeoutMessage.INVALID) }
        }
    }

    fun confirm() {
        val preview = mutable.value.preview ?: return
        mutable.value = TakeoutUiState(busy = true)
        viewModelScope.launch {
            try {
                library.importTakeout(preview.library)
                mutable.value = TakeoutUiState(message = TakeoutMessage.IMPORTED)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.value = TakeoutUiState(message = TakeoutMessage.FAILED) }
        }
    }

    fun dismiss() { if (!mutable.value.busy) mutable.value = TakeoutUiState() }
}

@Composable
internal fun TakeoutControls(loaded: Boolean, vm: TakeoutViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::inspect)
    HorizontalDivider()
    Text(stringResource(R.string.takeout_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.takeout_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(enabled = loaded && !state.busy, onClick = {
        picker.launch(arrayOf("*/*"))
    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.takeout_select)) }
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.preview?.let { preview ->
        val backup = preview.library
        AlertDialog(onDismissRequest = vm::dismiss, title = { Text(stringResource(R.string.takeout_confirm)) },
            text = { Column {
                Text(stringResource(R.string.backup_counts, backup.history.size, backup.saved.size, backup.subscriptions.size, backup.searches.size))
                Text(stringResource(R.string.backup_playlist_counts, backup.playlists.size, backup.playlists.sumOf { it.videos.size }))
                Text(stringResource(R.string.takeout_skipped, preview.files, preview.skippedFiles, preview.skippedRows))
                if (preview.failedFiles + preview.failedArchives > 0) Text(stringResource(R.string.takeout_failures, preview.failedFiles, preview.failedArchives), color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.takeout_merge), style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = vm::confirm) { Text(stringResource(R.string.backup_import)) } },
            dismissButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.local_cancel)) } })
    }
    state.report?.let { report ->
        Text(stringResource(R.string.takeout_skipped, report.files, report.skippedFiles, report.skippedRows), style = MaterialTheme.typography.bodySmall)
        if (report.failedFiles + report.failedArchives > 0) Text(stringResource(R.string.takeout_failures, report.failedFiles, report.failedArchives), color = MaterialTheme.colorScheme.error)
    }
    state.message?.let { message ->
        Text(stringResource(when (message) {
            TakeoutMessage.EMPTY -> R.string.takeout_empty
            TakeoutMessage.INDEX_ONLY -> R.string.takeout_index_only
            TakeoutMessage.INVALID -> R.string.takeout_invalid
            TakeoutMessage.IMPORTED -> R.string.takeout_imported
            TakeoutMessage.FAILED -> R.string.backup_import_failed
        }), color = if (message == TakeoutMessage.IMPORTED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    }
}
