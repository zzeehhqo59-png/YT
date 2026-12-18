package io.github.zzeehhqo59.yt

import io.github.zzeehhqo59.yt.designsystem.SwipeRemovalRow
import io.github.zzeehhqo59.yt.designsystem.UndoableRemovalHost
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.designsystem.VideoCard
import io.github.zzeehhqo59.yt.designsystem.PlaylistDetail
import io.github.zzeehhqo59.yt.designsystem.VideoCardAction

@Composable
private fun sectionTitle(section: LibrarySection): String = stringResource(when (section) {
    LibrarySection.HISTORY -> R.string.local_history
    LibrarySection.LIKES -> R.string.local_likes
    LibrarySection.LATER -> R.string.local_later
})

@Composable
fun LibraryMenu(snapshot: LibrarySnapshot, open: (LibrarySection) -> Unit) {
    LibrarySection.entries.forEach { section ->
        val count = when (section) {
            LibrarySection.HISTORY -> snapshot.history.size
            LibrarySection.LIKES -> snapshot.saved.count { it.kind == SavedKind.LIKE.name }
            LibrarySection.LATER -> snapshot.saved.count { it.kind == SavedKind.WATCH_LATER.name }
        }
        OutlinedButton(onClick = { open(section) }, modifier = Modifier.fillMaxWidth()) {
            Text(sectionTitle(section), Modifier.weight(1f))
            Text(if (snapshot.loaded) count.toString() else "—")
        }
    }
}

@Composable
fun LibraryStatus(snapshot: LibrarySnapshot, library: LocalLibrary) {
    if (!snapshot.loaded && snapshot.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    snapshot.error?.let {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(stringResource(R.string.local_error), color = MaterialTheme.colorScheme.error)
            Text(it, style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = library::retry) { Text(stringResource(R.string.local_retry)) }
        }
    }
}

@Composable
fun LibraryScreen(section: LibrarySection, snapshot: LibrarySnapshot, library: LocalLibrary,
                  close: () -> Unit, open: (VideoSummary) -> Unit, channel: (String) -> Unit,
                  playAll: (List<VideoSummary>) -> Unit = {}, downloadAll: (List<VideoSummary>) -> Unit = {}) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.local_clear_history)) },
        text = { Text(stringResource(R.string.local_clear_confirm)) },
        confirmButton = { TextButton(onClick = { library.clearHistory(); confirm = false }) { Text(stringResource(R.string.local_clear)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.local_cancel)) } })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close) { Text(stringResource(R.string.local_back)) }
            Text(sectionTitle(section), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (section == LibrarySection.HISTORY && snapshot.history.isNotEmpty())
                TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.local_clear)) }
        }
        LibraryStatus(snapshot, library)
        val kind = if (section == LibrarySection.LIKES) SavedKind.LIKE else SavedKind.WATCH_LATER
        val saved = remember(snapshot.saved, kind) { snapshot.saved.filter { it.kind == kind.name } }
        if (section != LibrarySection.HISTORY) {
            val videos = remember(saved) { saved.map { it.video.summary() } }
            val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
            val remove = stringResource(R.string.local_remove)
            val watched = remember(snapshot.history) { snapshot.history.associateBy { it.video.id } }
            PlaylistDetail(sectionTitle(section),
                (if (thai) "เพลย์ลิสต์ · ส่วนตัว · " else "Playlist · Private · ") + stringResource(R.string.playlist_count, videos.size),
                videos.firstOrNull()?.thumbnailUrl, videos, open, channel,
                playAll = { playAll(videos) }, downloadAll = { downloadAll(videos) },
                progress = { id -> watched[id]?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } },
                rowActions = { video -> listOf(VideoCardAction(remove) { library.removeSaved(video.id, kind) }) },
                swipeRemove = { video -> library.removeSaved(video.id, kind) })
            return@Column
        }
        UndoableRemovalHost { pendingId, requestRemoval ->
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (section == LibrarySection.HISTORY) {
                if (snapshot.loaded && snapshot.history.isEmpty()) item { Text(stringResource(R.string.local_empty), Modifier.padding(20.dp)) }
                items(snapshot.history.filterNot { it.video.id == pendingId }, key = { it.video.id }) { row ->
                    SwipeRemovalRow(enabled = pendingId == null, request = {
                        requestRemoval(row.video.id) { library.removeHistory(row.video.id) }
                    }) {
                    Column {
                        VideoCard(row.video.summary(), channel) { open(row.video.summary()) }
                        if (row.durationMs > 0) {
                            LinearProgressIndicator(progress = { (row.positionMs.toDouble() / row.durationMs).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (row.completed) stringResource(R.string.local_completed) else stringResource(R.string.local_resume),
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { requestRemoval(row.video.id) { library.removeHistory(row.video.id) } },
                                enabled = pendingId == null) { Text(stringResource(R.string.local_remove)) }
                        }
                    }
                    }
                }
            } else {
                if (snapshot.loaded && saved.isEmpty()) item { Text(stringResource(R.string.local_empty), Modifier.padding(20.dp)) }
                items(saved, key = { it.video.id }) { row ->
                    Column {
                        VideoCard(row.video.summary(), channel) { open(row.video.summary()) }
                        TextButton(onClick = { library.removeSaved(row.video.id, kind) }, modifier = Modifier.align(Alignment.End)) {
                            Text(stringResource(R.string.local_remove))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun SubscriptionLibrary(snapshot: LibrarySnapshot, library: LocalLibrary, open: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.local_subscriptions), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        LibraryStatus(snapshot, library)
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (snapshot.loaded && snapshot.subscriptions.isEmpty()) item {
                Text(stringResource(R.string.local_no_subscriptions), Modifier.padding(20.dp))
            }
            items(snapshot.subscriptions, key = { it.id }) { channel ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChannelAvatar(channel.avatarUrl, channel.name) { open(channel.url) }
                    Text(channel.name, Modifier.weight(1f).clickable { open(channel.url) }, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { library.unsubscribe(channel.id) }) { Text(stringResource(R.string.local_unsubscribe)) }
                }
            }
        }
    }
}
