package io.github.zzeehhqo59.yt

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.zzeehhqo59.yt.feature.home.FeedCacheClearState
import io.github.zzeehhqo59.yt.feature.home.HomeViewModel
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionFeedViewModel
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CacheSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow(FeedCacheClearState.IDLE)
    val state = mutable.asStateFlow()
    fun clear(home: HomeViewModel, subscriptions: SubscriptionFeedViewModel) {
        if (mutable.value == FeedCacheClearState.CLEARING) return
        mutable.value = FeedCacheClearState.CLEARING
        viewModelScope.launch {
            try {
                home.clearCacheAndAwait()
                subscriptions.clearCache()
                getApplication<YtApplication>().clearImages()
                mutable.value = FeedCacheClearState.CLEARED
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                AppGraph.diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE)
                mutable.value = FeedCacheClearState.FAILED
            }
        }
    }
}

@Composable
internal fun FeedCacheControls(home: HomeViewModel, subscriptions: SubscriptionFeedViewModel,
                               vm: CacheSettingsViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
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
        confirmButton = { TextButton(onClick = { confirm = false; vm.clear(home, subscriptions) }) {
            Text(stringResource(R.string.local_clear)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.local_cancel)) } })
}
