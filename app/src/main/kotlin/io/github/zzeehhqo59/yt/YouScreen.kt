package io.github.zzeehhqo59.yt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.PlaylistCover

/** Local-first library dashboard. Settings are no longer mixed with saved content. */
@Composable
internal fun YouScreen(snapshot: LibrarySnapshot, library: LocalLibrary, settings: () -> Unit,
                       section: (LibrarySection) -> Unit, playlists: (String?) -> Unit,
                       open: (VideoSummary) -> Unit, offline: OfflineStore, downloads: () -> Unit = {}) {
    val downloadRows by offline.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) PlaylistNameDialog(title = stringResource(R.string.playlist_create),
        close = { creating = false }, save = { library.createPlaylist(it) })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(key = "you-header") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.nav_profile), contentDescription = null, modifier = Modifier.size(28.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.you_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.you_local), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = settings) {
                    Icon(painterResource(R.drawable.you_settings), contentDescription = stringResource(R.string.you_settings))
                }
            }
            LibraryStatus(snapshot, library)
        }
        item(key = "history") {
            YouSectionHeader(R.string.local_history) { section(LibrarySection.HISTORY) }
            if (snapshot.history.isEmpty()) {
                if (snapshot.loaded) Text(stringResource(R.string.you_empty_history), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(snapshot.history.take(8), key = { it.video.id }) { row ->
                        Column(Modifier.width(156.dp).clickable { open(row.video.summary()) },
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Column {
                                PlaylistCover(row.video.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                                if (row.durationMs > 0) LinearProgressIndicator(
                                    progress = { (row.positionMs.toDouble() / row.durationMs).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(2.dp))
                            }
                            Text(row.video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(row.video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item(key = "playlist-heading") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.playlist_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                PlaylistAddButton(snapshot.loaded) { creating = true }
            }
        }
        item(key = "builtin-downloads") {
            val complete = downloadRows.filter { it.status == OfflineStatus.COMPLETE }
            Row(Modifier.fillMaxWidth().clickable(onClick = downloads).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val cover = Modifier.width(104.dp).aspectRatio(16f / 9f)
                val thumbnail = complete.firstOrNull()?.video?.thumbnailUrl
                if (thumbnail != null) PlaylistCover(thumbnail, cover)
                else Surface(cover, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Box(contentAlignment = Alignment.Center) { Text("↓", style = MaterialTheme.typography.headlineMedium) }
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.offline_downloads), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.playlist_count, complete.size), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(48.dp))
            }
        }
        item(key = "builtin-later") {
            BuiltinPlaylist(snapshot, SavedKind.WATCH_LATER, R.string.local_later, R.drawable.you_later) { section(LibrarySection.LATER) }
        }
        item(key = "builtin-likes") {
            BuiltinPlaylist(snapshot, SavedKind.LIKE, R.string.local_likes, R.drawable.you_like) { section(LibrarySection.LIKES) }
        }
        items(snapshot.playlists, key = { "playlist:" + it.playlist.id }) { item ->
            Row(Modifier.fillMaxWidth().clickable { playlists(item.playlist.id) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaylistCover(item.orderedVideos.firstOrNull()?.video?.thumbnailUrl, Modifier.width(104.dp).aspectRatio(16f / 9f))
                Column(Modifier.weight(1f)) {
                    Text(item.playlist.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.playlist_count, item.videos.size), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PlaylistOptions(item.playlist, library)
            }
        }
    }
}

@Composable
private fun YouSectionHeader(title: Int, all: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = all) { Text(stringResource(R.string.you_view_all)) }
    }
}

@Composable
private fun BuiltinPlaylist(snapshot: LibrarySnapshot, kind: SavedKind, title: Int, icon: Int, open: () -> Unit) {
    val videos = snapshot.saved.filter { it.kind == kind.name }
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val cover = Modifier.width(104.dp).aspectRatio(16f / 9f)
        val url = videos.firstOrNull()?.video?.thumbnailUrl
        if (url != null) PlaylistCover(url, cover)
        else Surface(cover, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = Alignment.Center) { Icon(painterResource(icon), contentDescription = null) }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(if (snapshot.loaded) stringResource(R.string.playlist_count, videos.size) else "—",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(48.dp))
    }
}
