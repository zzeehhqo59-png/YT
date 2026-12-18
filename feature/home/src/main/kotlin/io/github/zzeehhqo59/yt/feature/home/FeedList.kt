package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.designsystem.LoadingVideoPlaceholders
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.VideoCard
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedList(state: FeedState, list: LazyListState, refresh: () -> Unit, more: () -> Unit,
                      retry: () -> Unit, open: (VideoSummary) -> Unit, channel: (String) -> Unit,
                      modifier: Modifier = Modifier, shortGrid: Boolean = false, emptyMessage: String? = null, header: LazyListScope.() -> Unit = {}) {
    val nearEnd by remember(list) {
        derivedStateOf {
            val info = list.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 4
        }
    }
    var autoToken by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(nearEnd, state.next, state.loading, state.loadingMore, state.error) {
        val token = state.next
        if (nearEnd && token != null && token != autoToken && !state.loading && !state.loadingMore && state.error == null && state.items.isNotEmpty() && state.autoLoadAllowed) {
            autoToken = token
            more()
        }
    }
    PullToRefreshBox(isRefreshing = state.loading && state.items.isNotEmpty(), onRefresh = refresh, modifier = modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)) {
            header()
            if (state.fromDisk) item(key = "disk-cache-status") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (state.loading) R.string.feed_cache_refreshing else R.string.feed_cache_saved),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!state.loading) TextButton(onClick = retry) { Text(stringResource(R.string.feed_retry)) }
                }
            }
            if (state.loading && state.items.isEmpty() && state.error == null) item(key = "initial-placeholder") {
                LoadingVideoPlaceholders(shortsGrid = shortGrid)
            }
            if (shortGrid) {
                items(state.items.chunked(3), key = { "short-row:" + it.first().id }) { group ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        group.forEach { video -> Box(Modifier.weight(1f)) { ChannelShortTile(video) { open(video) } } }
                        repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else items(state.items, key = { it.id }) { video -> VideoCard(video, channel) { open(video) } }
            if (state.loaded && state.items.isEmpty() && state.error == null && !state.loading) item {
                Text(emptyMessage ?: stringResource(R.string.feed_empty), Modifier.padding(20.dp))
            }
            state.error?.let { error ->
                item {
                    val message = when (error.kind) {
                        FailureKind.NETWORK -> R.string.feed_network
                        FailureKind.RATE_LIMITED -> R.string.feed_limited
                        FailureKind.EXPIRED_PAGE -> R.string.feed_expired
                        FailureKind.PROVIDER -> R.string.feed_failed
                    }
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                        Text(error.code + " · " + error.traceId.take(8), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = retry) { Text(stringResource(R.string.feed_retry)) }
                    }
                }
            }
            if (state.fromDisk && !state.loading && state.error == null) item {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    OutlinedButton(onClick = refresh) { Text(stringResource(R.string.feed_more)) }
                }
            }
            if (state.next != null && state.error == null && !state.loading) item {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    if (state.loadingMore) CircularProgressIndicator()
                    else OutlinedButton(onClick = more) { Text(stringResource(R.string.feed_more)) }
                }
            }
        }
    }
}
