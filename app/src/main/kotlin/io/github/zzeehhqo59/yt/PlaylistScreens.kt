package io.github.zzeehhqo59.yt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.PlaylistCover
import io.github.zzeehhqo59.yt.designsystem.VideoCard

@Composable
internal fun PlaylistMenu(snapshot: LibrarySnapshot, open: () -> Unit) {
    OutlinedButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.playlist_title), Modifier.weight(1f))
        Text(if (snapshot.loaded) snapshot.playlists.size.toString() else "—")
    }
}

@Composable
internal fun PlaylistScreen(snapshot: LibrarySnapshot, library: LocalLibrary, close: () -> Unit,
                           open: (VideoSummary) -> Unit, channel: (String) -> Unit, initialSelection: String? = null) {
    var selected by rememberSaveable { mutableStateOf(initialSelection) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val bundle = snapshot.playlists.firstOrNull { it.playlist.id == selected }
    BackHandler(selected != null) { selected = null }
    LaunchedEffect(snapshot.loaded, bundle, selected) {
        if (snapshot.loaded && selected != null && bundle == null) selected = null
    }
    if (creating) PlaylistNameDialog(title = stringResource(R.string.playlist_create),
        close = { creating = false }, save = { library.createPlaylist(it) })
    if (renaming && bundle != null) PlaylistNameDialog(initial = bundle.playlist.name,
        title = stringResource(R.string.playlist_rename), close = { renaming = false },
        save = { library.renamePlaylist(bundle.playlist.id, it) })
    if (deleting && bundle != null) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.playlist_delete)) },
        text = { Text(stringResource(R.string.playlist_delete_confirm, bundle.playlist.name)) },
        confirmButton = { TextButton(onClick = {
            library.deletePlaylist(bundle.playlist.id); deleting = false; selected = null
        }) { Text(stringResource(R.string.playlist_delete)) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.local_cancel)) } })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (selected == null) close() else selected = null }) { Text(stringResource(R.string.local_back)) }
            Text(bundle?.playlist?.name ?: stringResource(R.string.playlist_title),
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (bundle == null) TextButton(enabled = snapshot.loaded, onClick = { creating = true }) {
                Text(stringResource(R.string.playlist_create))
            }
        }
        LibraryStatus(snapshot, library)
        if (bundle == null) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (snapshot.loaded && snapshot.playlists.isEmpty()) item {
                    Text(stringResource(R.string.playlist_empty), Modifier.padding(20.dp))
                }
                items(snapshot.playlists, key = { it.playlist.id }) { item ->
                    Row(Modifier.fillMaxWidth().clickable { selected = item.playlist.id }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlaylistCover(item.orderedVideos.firstOrNull()?.video?.thumbnailUrl,
                            Modifier.width(116.dp).aspectRatio(16f / 9f))
                        Column(Modifier.weight(1f)) {
                            Text(item.playlist.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(R.string.playlist_count, item.videos.size), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            val videos = bundle.orderedVideos
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.playlist_count, videos.size), Modifier.weight(1f))
                TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.playlist_rename)) }
                TextButton(onClick = { deleting = true }) { Text(stringResource(R.string.playlist_delete)) }
            }
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (videos.isEmpty()) item { Text(stringResource(R.string.playlist_empty_videos), Modifier.padding(20.dp)) }
                itemsIndexed(videos, key = { _, item -> item.video.id }) { index, item ->
                    Column {
                        VideoCard(item.video.summary(), channel) { open(item.video.summary()) }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((index + 1).toString(), Modifier.weight(1f))
                            TextButton(enabled = index > 0, onClick = { library.movePlaylistVideo(bundle.playlist.id, item.video.id, -1) }) {
                                Text(stringResource(R.string.playlist_up))
                            }
                            TextButton(enabled = index < videos.lastIndex, onClick = { library.movePlaylistVideo(bundle.playlist.id, item.video.id, 1) }) {
                                Text(stringResource(R.string.playlist_down))
                            }
                            TextButton(onClick = { library.setPlaylistVideo(bundle.playlist.id, item.video.summary(), false) }) {
                                Text(stringResource(R.string.local_remove))
                            }
                        }
                    }
                }
            }
        }
    }
}
