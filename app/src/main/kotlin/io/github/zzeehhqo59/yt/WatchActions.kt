package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.database.SavedKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
internal fun WatchActions(video: VideoSummary, local: LibrarySnapshot, library: LocalLibrary) {
    var pickerOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    LibraryStatus(local, library)
    val liked = local.contains(video.id, SavedKind.LIKE)
    val later = local.contains(video.id, SavedKind.WATCH_LATER)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = liked, enabled = local.loaded,
            onClick = { library.setSaved(video, SavedKind.LIKE, !liked) },
            label = { Text(stringResource(if (liked) R.string.local_liked else R.string.local_like)) })
        FilterChip(selected = later, enabled = local.loaded,
            onClick = { library.setSaved(video, SavedKind.WATCH_LATER, !later) },
            label = { Text(stringResource(if (later) R.string.local_saved_later else R.string.local_later)) })
    }
    OutlinedButton(enabled = local.loaded, onClick = { pickerOpen = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.playlist_add))
    }
    if (pickerOpen) PlaylistPicker(video, local, library) { pickerOpen = false }
}
