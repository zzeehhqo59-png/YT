package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.feature.home.FeedCacheClearState
import io.github.zzeehhqo59.yt.feature.home.HomeViewModel

@Composable
internal fun FeedCacheControls(home: HomeViewModel) {
    val state by home.cacheClear.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    HorizontalDivider()
    Text(stringResource(R.string.cache_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.cache_description), color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { confirm = true }, enabled = state != FeedCacheClearState.CLEARING,
        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cache_clear)) }
    if (state == FeedCacheClearState.CLEARING) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state == FeedCacheClearState.CLEARED || state == FeedCacheClearState.FAILED) Text(
        stringResource(if (state == FeedCacheClearState.CLEARED) R.string.cache_cleared else R.string.cache_failed),
        color = if (state == FeedCacheClearState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.cache_clear)) },
        text = { Text(stringResource(R.string.cache_confirm)) },
        confirmButton = { TextButton(onClick = { confirm = false; home.clearCache() }) {
            Text(stringResource(R.string.local_clear)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.local_cancel)) } })
}
