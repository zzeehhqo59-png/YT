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
import io.github.zzeehhqo59.yt.designsystem.PlaylistDetail
import io.github.zzeehhqo59.yt.designsystem.VideoCardAction

@Composable
internal fun PlaylistMenu(snapshot: LibrarySnapshot, open: () -> Unit) {
    OutlinedButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.playlist_title), Modifier.weight(1f))
        Text(if (snapshot.loaded) snapshot.playlists.size.toString() else "—")
    }
}

@Composable
internal fun PlaylistScreen(snapshot: LibrarySnapshot, library: LocalLibrary, close: () -> Unit,
                           open: (VideoSummary) -> Unit, channel: (String) -> Unit, initialSelection: String? = null,
                           playAll: (List<VideoSummary>) -> Unit, downloadAll: (List<VideoSummary>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initialSelection) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val bundle = snapshot.playlists.firstOrNull { it.playlist.id == selected }
    BackHandler(selected != null) { if (initialSelection != null) close() else selected = null }
    LaunchedEffect(snapshot.loaded, bundle, selected) {
        if (snapshot.loaded && selected != null && bundle == null) selected = null
    }
    if (creating) PlaylistNameDialog(title = stringResource(R.string.playlist_create),
        close = { creating = false }, save = { library.createPlaylist(it) })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (selected == null || initialSelection != null) close() else selected = null }) { Text(stringResource(R.string.local_back)) }
            Text(bundle?.playlist?.name ?: stringResource(R.string.playlist_title),
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (bundle == null) PlaylistAddButton(snapshot.loaded) { creating = true }
            else PlaylistOptions(bundle.playlist, library) { selected = null }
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
                        PlaylistOptions(item.playlist, library)
                    }
                }
            }
        } else {
            val videos = bundle.orderedVideos.map { it.video.summary() }
            val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
            val watched = snapshot.history.associateBy { it.video.id }
            val up = stringResource(R.string.playlist_up)
            val down = stringResource(R.string.playlist_down)
            val remove = stringResource(R.string.local_remove)
            PlaylistDetail(bundle.playlist.name,
                (if (thai) "เพลย์ลิสต์ · ส่วนตัว · " else "Playlist · Private · ") + stringResource(R.string.playlist_count, videos.size),
                videos.firstOrNull()?.thumbnailUrl, videos, open, channel,
                playAll = { playAll(videos) }, downloadAll = { downloadAll(videos) },
                progress = { id -> watched[id]?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } },
                rowActions = { video ->
                    val index = videos.indexOfFirst { it.id == video.id }
                    listOf(VideoCardAction(up, index > 0) { library.movePlaylistVideo(bundle.playlist.id, video.id, -1) },
                        VideoCardAction(down, index in 0 until videos.lastIndex) { library.movePlaylistVideo(bundle.playlist.id, video.id, 1) },
                        VideoCardAction(remove) { library.setPlaylistVideo(bundle.playlist.id, video, false) })
                }, swipeRemove = { video -> library.setPlaylistVideo(bundle.playlist.id, video, false) })
        }
    }
}
