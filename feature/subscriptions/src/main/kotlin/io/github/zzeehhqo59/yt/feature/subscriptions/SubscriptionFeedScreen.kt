package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.designsystem.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionFeedScreen(snapshot: LibrarySnapshot, library: LocalLibrary, vm: SubscriptionFeedViewModel,
                           open: (VideoSummary) -> Unit, channel: (String) -> Unit, showMembers: Boolean = true, scrollRequest: Int = 0) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var manage by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    var handled by rememberSaveable { mutableIntStateOf(scrollRequest) }
    LaunchedEffect(scrollRequest) {
        if (handled != scrollRequest) {
            handled = scrollRequest
            list.animateScrollToItem(0)
        }
    }
    val channels = snapshot.subscriptions
    val selected = selectedId?.takeIf { id -> channels.any { it.id == id } }
    val ids = channels.filter { selected == null || it.id == selected }.map { it.id }.sorted()
    val rawFeed by vm.state.collectAsStateWithLifecycle()
    val matchingFeed = if (rawFeed.channelIds == ids) rawFeed else SubscriptionFeedState(total = ids.size, loading = ids.isNotEmpty())
    val feed = if (showMembers) matchingFeed else matchingFeed.copy(items = matchingFeed.items.filterNot { it.membersOnly })
    LaunchedEffect(snapshot.loaded, ids) { if (snapshot.loaded) vm.open(ids) }
    LaunchedEffect(snapshot.loaded, selected) { if (snapshot.loaded && selected == null) selectedId = null }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sub_feed_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { manage = true }, enabled = snapshot.loaded) { Text(stringResource(R.string.sub_manage)) }
        }
        if (channels.isNotEmpty()) LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(channels, key = { it.id }) { row ->
                val active = selected == row.id
                Column(Modifier.width(66.dp).semantics { this.selected = active }
                    .clickable { selectedId = if (active) null else row.id },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(60.dp).then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center) {
                        ChannelAvatar(row.avatarUrl, row.name, size = 54.dp)
                    }
                    Text(row.name, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (!snapshot.loaded && snapshot.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        snapshot.error?.let {
            Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = library::retry) { Text(stringResource(R.string.sub_retry)) }
        }
        PullToRefreshBox(isRefreshing = feed.loading && feed.items.isNotEmpty(), onRefresh = vm::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp)) {
                if (feed.loading || feed.cached || feed.failed > 0 || (feed.scanned < ids.size && feed.scanned > 0)) item {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Text(stringResource(R.string.sub_progress, feed.scanned, ids.size), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (feed.cached) Text(stringResource(R.string.sub_cached), style = MaterialTheme.typography.bodySmall)
                        if (feed.failed > 0) {
                            Text(stringResource(R.string.sub_failed, feed.failed), color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = vm::retry, enabled = !feed.loading) { Text(stringResource(R.string.sub_retry)) }
                        }
                    }
                }
                if (feed.items.isEmpty()) item {
                    if (feed.loading) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else Text(stringResource(if (ids.isEmpty()) R.string.sub_empty else R.string.sub_no_videos), Modifier.padding(16.dp))
                }
                items(feed.items, key = { it.id }) { video ->
                    val owner = channels.firstOrNull { row ->
                        video.channelUrl?.trimEnd('/')?.let { url ->
                            url.substringAfterLast('/') == row.id || url == row.url.trimEnd('/')
                        } == true
                    }
                    val enriched = if (video.channelAvatarUrl.isNullOrBlank() && owner != null)
                        video.copy(channelAvatarUrl = owner.avatarUrl) else video
                    VideoCard(enriched, channel) { open(enriched) }
                }
                if (feed.hasMore) item {
                    OutlinedButton(onClick = vm::more, enabled = !feed.loading,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text(stringResource(R.string.sub_more)) }
                }
            }
        }
    }
    if (manage) SubscriptionManager(snapshot, library, channel) { manage = false }
}
