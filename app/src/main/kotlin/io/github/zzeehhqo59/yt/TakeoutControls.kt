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

internal data class TakeoutUiState(val busy: Boolean = false, val result: TakeoutResult? = null, val failed: Boolean = false)

internal class TakeoutViewModel(application: Application) : AndroidViewModel(application) {
    private val library = AppGraph.library(application)
    private val mutable = MutableStateFlow(TakeoutUiState())
    val state = mutable.asStateFlow()

    fun importSelected(uris: List<Uri>) {
        if (mutable.value.busy || uris.isEmpty()) return
        mutable.value = TakeoutUiState(busy = true)
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    TakeoutImporter.importFiles(getApplication<Application>(), uris) { batch ->
                        library.importTakeout(batch)
                    }
                }
                mutable.value = TakeoutUiState(result = result)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.value = TakeoutUiState(failed = true) }
        }
    }
}

@Composable
internal fun TakeoutControls(loaded: Boolean, vm: TakeoutViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::importSelected)
    HorizontalDivider()
    Text(stringResource(R.string.takeout_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.takeout_auto_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(enabled = loaded && !state.busy, onClick = {
        picker.launch(arrayOf("*/*"))
    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.takeout_select)) }
    if (state.busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(stringResource(R.string.takeout_auto_busy), style = MaterialTheme.typography.bodySmall)
    }
    state.result?.let { result ->
        Text(when {
            result.imported > 0 -> stringResource(R.string.takeout_auto_done, result.imported)
            result.readable > 0 -> stringResource(R.string.takeout_auto_existing)
            result.indexOnly -> stringResource(R.string.takeout_index_only)
            else -> stringResource(R.string.takeout_empty)
        }, color = if (result.imported > 0 || result.readable > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (state.failed) Text(stringResource(R.string.backup_import_failed), color = MaterialTheme.colorScheme.error)
}
