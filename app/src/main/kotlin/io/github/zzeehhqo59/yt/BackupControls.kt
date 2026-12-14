package io.github.zzeehhqo59.yt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
internal fun BackupControls(loaded: Boolean, vm: BackupViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::export)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::inspect)
    }
    Text(stringResource(R.string.backup_privacy), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(enabled = loaded && !state.busy, onClick = { export.launch("YT-library-" + System.currentTimeMillis() + ".json") },
        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.backup_export)) }
    OutlinedButton(enabled = loaded && !state.busy, onClick = { importLauncher.launch(arrayOf("*/*")) },
        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.backup_import)) }
    Text(stringResource(R.string.takeout_auto_help), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.takeout?.let { result ->
        Text(when {
            result.imported > 0 -> stringResource(R.string.takeout_auto_done, result.imported)
            result.writeFailures > 0 -> stringResource(R.string.takeout_write_failed, result.writeFailures)
            result.readable > 0 -> stringResource(R.string.takeout_auto_existing)
            result.archiveFailed -> stringResource(R.string.takeout_invalid)
            result.indexOnly -> stringResource(R.string.takeout_index_only)
            else -> stringResource(R.string.takeout_empty)
        }, color = if (result.imported > 0 || result.readable > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        if (result.imported > 0 && result.writeFailures > 0) Text(
            stringResource(R.string.takeout_write_failed, result.writeFailures), color = MaterialTheme.colorScheme.error)
    }
    state.preview?.let { backup ->
        AlertDialog(onDismissRequest = vm::dismiss,
            title = { Text(stringResource(R.string.backup_confirm)) },
            text = { Column {
                Text(stringResource(R.string.backup_counts, backup.history.size, backup.saved.size, backup.subscriptions.size, backup.searches.size))
                Text(stringResource(R.string.backup_playlist_counts, backup.playlists.size, backup.playlists.sumOf { it.videos.size }))
                Text(stringResource(R.string.backup_group_counts, backup.groups.size, backup.groups.sumOf { it.members.size }))
                Text(stringResource(R.string.backup_merge))
            } },
            confirmButton = { TextButton(onClick = vm::confirm) { Text(stringResource(R.string.backup_import)) } },
            dismissButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.local_cancel)) } })
    }
    state.message?.let { message ->
        Text(stringResource(when (message) {
            BackupMessage.EXPORTED -> R.string.backup_exported
            BackupMessage.IMPORTED -> R.string.backup_imported
            BackupMessage.EXPORT_FAILED -> R.string.backup_export_failed
            BackupMessage.EXPORT_LIMIT -> R.string.backup_export_limit
            BackupMessage.INVALID_FILE -> R.string.backup_invalid
            BackupMessage.IMPORT_FAILED -> R.string.backup_import_failed
        }), color = if (message in setOf(BackupMessage.EXPORTED, BackupMessage.IMPORTED))
            MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    }
}
