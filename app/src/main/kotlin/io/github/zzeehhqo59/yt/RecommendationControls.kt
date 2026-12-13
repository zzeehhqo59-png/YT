package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore

@Composable
internal fun RecommendationControls(store: RecommendationStore) {
    val settings by store.state.collectAsStateWithLifecycle()
    val failed by store.failed.collectAsStateWithLifecycle()
    var reset by remember { mutableStateOf(false) }
    HorizontalDivider()
    Text(stringResource(R.string.rec_title), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.rec_enabled), Modifier.weight(1f))
        Switch(checked = settings?.enabled == true, enabled = settings != null, onCheckedChange = store::setEnabled)
    }
    Text(stringResource(R.string.rec_privacy), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(onClick = { reset = true }, enabled = settings != null, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.rec_reset))
    }
    if (failed) Text(stringResource(R.string.rec_failed), color = MaterialTheme.colorScheme.error)
    if (reset) AlertDialog(onDismissRequest = { reset = false },
        title = { Text(stringResource(R.string.rec_reset)) },
        text = { Text(stringResource(R.string.rec_reset_confirm)) },
        confirmButton = { TextButton(onClick = { store.resetLearning(); reset = false }) { Text(stringResource(R.string.rec_reset)) } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text(stringResource(R.string.local_cancel)) } })
}
