package io.github.zzeehhqo59.yt.feature.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticEvent
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode

@Composable
fun DiagnosticsScreen(events: List<DiagnosticEvent>, buildLabel: String, onBack: () -> Unit, onClear: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
        item {
            TextButton(onClick = onBack) { Text(stringResource(R.string.profile_back)) }
            Text(stringResource(R.string.profile_diag_title), style = MaterialTheme.typography.headlineSmall)
            Text(buildLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (events.isEmpty()) item { Text(stringResource(R.string.profile_diag_empty)) }
        else {
            item {
                OutlinedButton(onClick = onClear) { Text(stringResource(R.string.profile_clear)) }
            }
            items(events, key = { it.traceId }) { event ->
                Column {
                    Text(event.code.id, color = if (event.code == ErrorCode.TIMING) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                    Text(event.operation.name)
                    event.durationMillis?.let { elapsed ->
                        val bytes = event.byteCount
                        Text("$elapsed ms" + if (bytes != null) " · $bytes B" else "", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(event.traceId, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
