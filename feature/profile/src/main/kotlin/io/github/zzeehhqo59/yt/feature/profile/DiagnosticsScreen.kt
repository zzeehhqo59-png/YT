package io.github.zzeehhqo59.yt.feature.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.diagnostics.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(events: List<DiagnosticEvent>, buildLabel: String, onBack: () -> Unit, onClear: () -> Unit,
                      storage: DiagnosticStorage = DiagnosticStorage.MEMORY_ONLY) {
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf(0) }
    var preview by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var copyStatus by remember { mutableStateOf<Boolean?>(null) }
    val visible = remember(events, filter) {
        when (filter) {
            1 -> events.filter { it.outcome == DiagnosticOutcome.ERROR || it.outcome == DiagnosticOutcome.RETRY }
            2 -> events.filter { it.code == ErrorCode.TIMING || it.code == ErrorCode.OBSERVATION }
            3 -> events.filter { it.code == ErrorCode.INCIDENT }
            else -> events
        }
    }
    val copiedMessage = stringResource(R.string.diag_copied)
    val failedMessage = stringResource(R.string.diag_copy_failed)
    fun copy(text: String) {
        copyStatus = runCatching {
            val clipboard = requireNotNull(context.getSystemService(ClipboardManager::class.java))
            val clip = ClipData.newPlainText("YT Research Report", text)
            // Suppress sensitive clipboard previews on Android 13+, without transmitting anything.
            clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
            clipboard.setPrimaryClip(clip)
        }.isSuccess
        Toast.makeText(context, if (copyStatus == true) copiedMessage else failedMessage, Toast.LENGTH_SHORT).show()
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text(stringResource(R.string.profile_clear)) },
        text = { Text(stringResource(R.string.diag_clear_confirm)) },
        confirmButton = { TextButton(onClick = { onClear(); confirmClear = false; copyStatus = null }) { Text(stringResource(R.string.profile_clear)) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.diag_cancel)) } })
    preview?.let { report ->
        AlertDialog(onDismissRequest = { preview = null }, title = { Text(stringResource(R.string.diag_preview)) },
            text = { LazyColumn(Modifier.heightIn(max = 380.dp)) {
                item { SelectionContainer { Text(report, style = MaterialTheme.typography.bodySmall) } }
            } },
            confirmButton = { TextButton(onClick = { copy(report); preview = null }) { Text(stringResource(R.string.diag_copy)) } },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.diag_cancel)) } })
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.profile_back))
            }
            Text(stringResource(R.string.profile_diag_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        item {
            Text(buildLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(when (storage) {
                DiagnosticStorage.LOADING, DiagnosticStorage.PENDING -> R.string.diag_saving
                DiagnosticStorage.SAVED -> R.string.diag_saved
                DiagnosticStorage.UNAVAILABLE -> R.string.diag_save_failed
                DiagnosticStorage.MEMORY_ONLY -> R.string.diag_memory_only
            }), style = MaterialTheme.typography.bodySmall)
        }
        item {
            Button(onClick = { copy(DiagnosticReport.format(events, buildLabel)) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.diag_copy_all))
            }
            OutlinedButton(onClick = { preview = DiagnosticReport.format(events, buildLabel) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.diag_preview))
            }
            copyStatus?.let { Text(stringResource(if (it) R.string.diag_copied else R.string.diag_copy_failed),
                color = if (it) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
            Text(stringResource(R.string.diag_privacy), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text(stringResource(R.string.diag_all)) })
                FilterChip(selected = filter == 3, onClick = { filter = 3 }, label = {
                    Text(stringResource(R.string.research_incidents, events.count { it.code == ErrorCode.INCIDENT }))
                })
                FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text(stringResource(R.string.diag_errors)) })
                FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text(stringResource(R.string.diag_performance)) })
            }
            Text(stringResource(R.string.research_incident_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (filter == 3 && visible.isNotEmpty()) OutlinedButton(
                onClick = { preview = DiagnosticReport.format(visible, buildLabel) }, modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.research_only)) }
            Text(stringResource(R.string.diag_count, visible.size, events.size), style = MaterialTheme.typography.labelMedium)
            if (events.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.profile_clear)) }
        }
        if (visible.isEmpty()) item { Text(stringResource(if (events.isEmpty()) R.string.profile_diag_empty else R.string.diag_no_matching)) }
        items(visible, key = { it.traceId }) { event ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(event.code.id + " · " + event.outcome.name,
                        color = if (event.outcome == DiagnosticOutcome.ERROR || event.outcome == DiagnosticOutcome.RETRY)
                            MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium)
                    Text(event.operation.name)
                    event.incident?.let { info ->
                        Text(stringResource(when (event.operation) {
                            Operation.APP_CRASH -> R.string.research_crash
                            Operation.APP_ANR -> R.string.research_anr
                            Operation.NATIVE_CRASH -> R.string.research_native
                            else -> R.string.research_memory
                        }), style = MaterialTheme.typography.titleSmall)
                        SelectionContainer { Text(info.summary(), style = MaterialTheme.typography.bodySmall) }
                    }
                    Text(java.time.Instant.ofEpochMilli(event.timestampMillis).toString() + " · " + event.build,
                        style = MaterialTheme.typography.bodySmall)
                    event.reason?.let { Text(it.name) }
                    event.durationMillis?.let { elapsed -> Text("$elapsed ms", style = MaterialTheme.typography.bodySmall) }
                    event.byteCount?.let { Text("$it B", style = MaterialTheme.typography.bodySmall) }
                    event.itemCount?.let { Text(stringResource(R.string.diag_items, it), style = MaterialTheme.typography.bodySmall) }
                    Text(event.traceId, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { copy(DiagnosticReport.format(listOf(event), buildLabel)) }) { Text(stringResource(R.string.diag_copy)) }
                }
            }
        }
    }
}
}
