package io.github.zzeehhqo59.yt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.PlaylistCover

/** Local-first library dashboard. Settings are no longer mixed with saved content. */
@Composable
internal fun YouScreen(snapshot: LibrarySnapshot, library: LocalLibrary, settings: () -> Unit,
                       section: (LibrarySection) -> Unit, playlists: (String?) -> Unit,
                       open: (VideoSummary) -> Unit) {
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
        item(key = "quick-actions") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YouShortcut(R.string.local_later, R.drawable.you_later,
                    snapshot.saved.count { it.kind == SavedKind.WATCH_LATER.name }, snapshot.loaded,
                    Modifier.weight(1f)) { section(LibrarySection.LATER) }
                YouShortcut(R.string.local_likes, R.drawable.you_like,
                    snapshot.saved.count { it.kind == SavedKind.LIKE.name }, snapshot.loaded,
                    Modifier.weight(1f)) { section(LibrarySection.LIKES) }
            }
        }
        item(key = "playlist-heading") { YouSectionHeader(R.string.playlist_title) { playlists(null) } }
        if (snapshot.loaded && snapshot.playlists.isEmpty()) item(key = "empty-playlists") {
            OutlinedButton(onClick = { playlists(null) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.playlist_create))
            }
        }
        items(snapshot.playlists.take(4), key = { "playlist:" + it.playlist.id }) { item ->
            Row(Modifier.fillMaxWidth().clickable { playlists(item.playlist.id) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaylistCover(item.orderedVideos.firstOrNull()?.video?.thumbnailUrl, Modifier.width(104.dp).aspectRatio(16f / 9f))
                Column(Modifier.weight(1f)) {
                    Text(item.playlist.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.playlist_count, item.videos.size), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(painterResource(R.drawable.you_forward), contentDescription = null)
            }
        }
        item(key = "settings-entry") {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            TextButton(onClick = settings, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Icon(painterResource(R.drawable.you_settings), contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.you_settings), Modifier.weight(1f))
                Icon(painterResource(R.drawable.you_forward), contentDescription = null)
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
private fun YouShortcut(title: Int, icon: Int, count: Int, loaded: Boolean, modifier: Modifier, open: () -> Unit) {
    Surface(onClick = open, modifier = modifier, shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(14.dp).heightIn(min = 80.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(icon), contentDescription = null)
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (loaded) stringResource(R.string.playlist_count, count) else "—",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
