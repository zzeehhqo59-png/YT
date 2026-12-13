package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.designsystem.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionFeedScreen(snapshot: LibrarySnapshot, library: LocalLibrary, vm: SubscriptionFeedViewModel,
                           open: (VideoSummary) -> Unit, channel: (String) -> Unit) {
    var groupId by rememberSaveable { mutableStateOf<String?>(null) }
    var directory by rememberSaveable { mutableStateOf(false) }
    var groupsOpen by rememberSaveable { mutableStateOf(false) }
    val group = snapshot.groups.firstOrNull { it.group.id == groupId }
    val channels = if (group == null) snapshot.subscriptions else snapshot.subscriptions.filter { it.id in group.channelIds }
    val ids = channels.map { it.id }.sorted()
    val rawFeed by vm.state.collectAsStateWithLifecycle()
    val feed = if (rawFeed.channelIds == ids) rawFeed else SubscriptionFeedState(total = ids.size, loading = ids.isNotEmpty())
    LaunchedEffect(snapshot.loaded, ids) { if (snapshot.loaded) vm.open(ids) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sub_feed_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { groupsOpen = true }, enabled = snapshot.loaded) { Text(stringResource(R.string.sub_groups)) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = group == null, onClick = { groupId = null }, label = { Text(stringResource(R.string.sub_all)) })
            snapshot.groups.forEach { entry ->
                FilterChip(selected = group?.group?.id == entry.group.id, onClick = { groupId = entry.group.id },
                    label = { Text(entry.group.name, maxLines = 1) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !directory, onClick = { directory = false }, label = { Text(stringResource(R.string.sub_videos)) })
            FilterChip(selected = directory, onClick = { directory = true }, label = { Text(stringResource(R.string.sub_channels)) })
        }
        if (!snapshot.loaded && snapshot.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        snapshot.error?.let {
            Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = library::retry) { Text(stringResource(R.string.sub_retry)) }
        }
        if (directory) LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (channels.isEmpty()) item { Text(stringResource(R.string.sub_empty), Modifier.padding(20.dp)) }
            items(channels, key = { it.id }) { item ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChannelAvatar(item.avatarUrl, item.name) { channel(item.url) }
                    Text(item.name, Modifier.weight(1f).clickable { channel(item.url) }, style = MaterialTheme.typography.titleMedium)
                    var confirm by remember { mutableStateOf(false) }
                    TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.sub_unsubscribe)) }
                    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                        title = { Text(stringResource(R.string.sub_unsubscribe)) },
                        text = { Text(item.name) },
                        confirmButton = { TextButton(onClick = { library.unsubscribe(item.id); confirm = false }) { Text(stringResource(R.string.sub_unsubscribe)) } },
                        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.sub_cancel)) } })
                }
            }
        } else PullToRefreshBox(isRefreshing = feed.loading && feed.items.isNotEmpty(), onRefresh = vm::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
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
                items(feed.items, key = { it.id }) { video -> VideoCard(video, channel) { open(video) } }
                if (feed.hasMore) item {
                    OutlinedButton(onClick = vm::more, enabled = !feed.loading,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text(stringResource(R.string.sub_more)) }
                }
            }
        }
    }
    if (groupsOpen) GroupManager(snapshot, library) { groupsOpen = false }
}
