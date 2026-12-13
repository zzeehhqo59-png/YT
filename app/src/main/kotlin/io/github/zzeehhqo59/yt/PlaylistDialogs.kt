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
import androidx.compose.ui.res.painterResource
import io.github.zzeehhqo59.yt.core.database.PlaylistRow
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistNameDialog(initial: String = "", title: String, close: () -> Unit, save: (String) -> Unit) {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text(stringResource(R.string.local_cancel)) }
            }
            OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.playlist_name)) }, singleLine = true)
            Button(enabled = name.isNotBlank(), onClick = { save(name.trim()); close() },
                modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.playlist_save)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistPicker(video: VideoSummary, snapshot: LibrarySnapshot, library: LocalLibrary, close: () -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        PlaylistNameDialog(title = stringResource(R.string.playlist_create), close = { creating = false },
            save = { library.createPlaylist(it, video) })
    } else ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.playlist_add), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                PlaylistAddButton(snapshot.loaded) { creating = true }
            }
            LibraryStatus(snapshot, library)
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(snapshot.playlists, key = { it.playlist.id }) { bundle ->
                    val checked = bundle.videos.any { it.video.id == video.id }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = checked, enabled = snapshot.loaded,
                            onCheckedChange = { library.setPlaylistVideo(bundle.playlist.id, video, it) })
                        Text(bundle.playlist.name, Modifier.weight(1f))
                    }
                }
            }
            Button(onClick = close, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.playlist_done)) }
        }
    }
}

@Composable
internal fun PlaylistAddButton(enabled: Boolean, create: () -> Unit) {
    IconButton(enabled = enabled, onClick = create) {
        Icon(painterResource(R.drawable.playlist_plus), contentDescription = stringResource(R.string.playlist_create))
    }
}

@Composable
internal fun PlaylistOptions(row: PlaylistRow, library: LocalLibrary, onDeleted: () -> Unit = {}) {
    var expanded by remember(row.id) { mutableStateOf(false) }
    var rename by rememberSaveable(row.id) { mutableStateOf(false) }
    var delete by rememberSaveable(row.id) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.playlist_more), contentDescription = stringResource(R.string.playlist_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_rename)) },
                onClick = { expanded = false; rename = true })
            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_delete)) },
                onClick = { expanded = false; delete = true })
        }
    }
    if (rename) PlaylistNameDialog(row.name, stringResource(R.string.playlist_rename),
        close = { rename = false }, save = { library.renamePlaylist(row.id, it) })
    if (delete) AlertDialog(onDismissRequest = { delete = false },
        title = { Text(stringResource(R.string.playlist_delete)) },
        text = { Text(stringResource(R.string.playlist_delete_confirm, row.name)) },
        confirmButton = { TextButton(onClick = { library.deletePlaylist(row.id); delete = false; onDeleted() }) {
            Text(stringResource(R.string.playlist_delete))
        } }, dismissButton = { TextButton(onClick = { delete = false }) { Text(stringResource(R.string.local_cancel)) } })
}

