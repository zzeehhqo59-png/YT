package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
internal fun PlaylistNameDialog(initial: String = "", title: String, close: () -> Unit, save: (String) -> Unit) {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = close, title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { if (it.length <= 100) name = it },
                label = { Text(stringResource(R.string.playlist_name)) }, singleLine = true,
                supportingText = { Text("${name.length}/100") })
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { save(name.trim()); close() }) {
            Text(stringResource(R.string.playlist_save)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.local_cancel)) } })
}

@Composable
internal fun PlaylistPicker(video: VideoSummary, snapshot: LibrarySnapshot, library: LocalLibrary, close: () -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        PlaylistNameDialog(title = stringResource(R.string.playlist_create), close = { creating = false },
            save = { library.createPlaylist(it, video) })
    } else AlertDialog(onDismissRequest = close,
        title = { Text(stringResource(R.string.playlist_add)) },
        text = {
            Column {
                LibraryStatus(snapshot, library)
                TextButton(enabled = snapshot.loaded, onClick = { creating = true }) {
                    Text(stringResource(R.string.playlist_create))
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(snapshot.playlists, key = { it.playlist.id }) { bundle ->
                        val checked = bundle.videos.any { it.video.id == video.id }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, enabled = snapshot.loaded,
                                onCheckedChange = { library.setPlaylistVideo(bundle.playlist.id, video, it) })
                            Text(bundle.playlist.name, Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.playlist_done)) } })
}
