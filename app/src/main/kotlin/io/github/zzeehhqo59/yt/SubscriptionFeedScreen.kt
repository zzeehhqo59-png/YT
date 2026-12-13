package io.github.zzeehhqo59.yt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.designsystem.VideoCard
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionFeedViewModel
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionFeedState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionFeedScreen(local: LibrarySnapshot, library: LocalLibrary,
                                    vm: SubscriptionFeedViewModel, open: (VideoSummary) -> Unit,
                                    openChannel: (String) -> Unit) {
    var groupId by rememberSaveable { mutableStateOf<String?>(null) }
    var channelsOpen by rememberSaveable { mutableStateOf(false) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = local.groups.firstOrNull { it.group.id == groupId }
    val channels = local.subscriptions.filter { selected == null || it.id in selected.channelIds }
    val ids = channels.map { it.id }
    val state by vm.state.collectAsStateWithLifecycle()
    val feed = if (state.channelIds == ids) state else SubscriptionFeedState(channelIds = ids, loading = true)
    LaunchedEffect(local.loaded, ids) { if (local.loaded) vm.open(ids) }
    LaunchedEffect(local.loaded, local.groups) {
        if (local.loaded && groupId != null && local.groups.none { it.group.id == groupId }) groupId = null
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.local_subscriptions), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { channelsOpen = !channelsOpen }) {
                Text(stringResource(if (channelsOpen) R.string.sub_feed else R.string.sub_channels))
            }
        }
        LibraryStatus(local, library)
        if (local.loaded) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selected == null, onClick = { groupId = null; channelsOpen = false },
                    label = { Text(stringResource(R.string.sub_all)) })
                local.groups.forEach { group ->
                    FilterChip(selected = selected?.group?.id == group.group.id,
                        onClick = { groupId = group.group.id; channelsOpen = false },
                        label = { Text(group.group.name, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                }
                AssistChip(onClick = { editingId = null; editorOpen = true },
                    label = { Text(stringResource(R.string.sub_new_group)) })
                if (selected != null) AssistChip(onClick = { editingId = selected.group.id; editorOpen = true },
                    label = { Text(stringResource(R.string.sub_edit_group)) })
            }
        }
        if (channelsOpen) {
            SubscriptionLibrary(local, library, openChannel)
        } else if (local.loaded) {
            if (channels.isNotEmpty()) LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(channels, key = { it.id }) { row ->
                    Column(Modifier.width(72.dp).clickable { openChannel(row.url) }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        ChannelAvatar(row.avatarUrl, row.name) { openChannel(row.url) }
                        Text(row.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            PullToRefreshBox(isRefreshing = feed.loading, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(key = "status") {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            if (channels.isEmpty()) Text(stringResource(R.string.sub_empty), Modifier.padding(vertical = 16.dp))
                            else {
                                Text(stringResource(R.string.sub_checked, feed.checked, channels.size),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (feed.fromCache) Text(stringResource(R.string.sub_cached), style = MaterialTheme.typography.bodySmall)
                                if (feed.failures > 0) {
                                    Text(stringResource(R.string.sub_failed, feed.failures), color = MaterialTheme.colorScheme.error)
                                    TextButton(onClick = vm::refresh, enabled = !feed.loading) { Text(stringResource(R.string.local_retry)) }
                                }
                                if (!feed.loading && feed.items.isEmpty() && feed.loaded) Text(stringResource(R.string.sub_no_videos))
                            }
                        }
                    }
                    items(feed.items, key = { "video:" + it.id }) { video ->
                        VideoCard(video, openChannel) { open(video) }
                    }
                    if (feed.hasMore && !feed.loading) item(key = "more") {
                        OutlinedButton(onClick = vm::more, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Text(stringResource(R.string.sub_more))
                        }
                    }
                }
            }
        }
    }
    if (editorOpen) SubscriptionGroupEditor(local, editingId, library) { editorOpen = false }
}

@Composable
private fun SubscriptionGroupEditor(local: LibrarySnapshot, editingId: String?, library: LocalLibrary, close: () -> Unit) {
    val existing = local.groups.firstOrNull { it.group.id == editingId }
    var name by rememberSaveable(editingId) { mutableStateOf(existing?.group?.name.orEmpty()) }
    var selected by remember(editingId) { mutableStateOf(existing?.channelIds.orEmpty().toSet()) }
    var deleteConfirm by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close,
        title = { Text(stringResource(if (editingId == null) R.string.sub_new_group else R.string.sub_edit_group)) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it.take(100) },
                    label = { Text(stringResource(R.string.sub_group_name)) }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(local.subscriptions, key = { it.id }) { row ->
                        Row(Modifier.fillMaxWidth().clickable {
                            selected = if (row.id in selected) selected - row.id else selected + row.id
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = row.id in selected, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                            Text(row.name, maxLines = 2)
                        }
                    }
                }
                if (existing != null) TextButton(onClick = { deleteConfirm = true }) {
                    Text(stringResource(R.string.sub_delete_group), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { library.saveGroup(editingId, name, selected); close() }) {
                Text(stringResource(R.string.sub_save_group))
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.local_cancel)) } })
    if (deleteConfirm && existing != null) AlertDialog(onDismissRequest = { deleteConfirm = false },
        title = { Text(stringResource(R.string.sub_delete_group)) },
        text = { Text(stringResource(R.string.sub_delete_confirm)) },
        confirmButton = { TextButton(onClick = { library.deleteGroup(existing.group.id); close() }) {
            Text(stringResource(R.string.sub_delete_group))
        } },
        dismissButton = { TextButton(onClick = { deleteConfirm = false }) { Text(stringResource(R.string.local_cancel)) } })
}
