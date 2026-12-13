package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.res.painterResource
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
internal fun WatchActions(video: VideoSummary, local: LibrarySnapshot, library: LocalLibrary, download: () -> Unit = {}, queue: () -> Unit = {}, audioOnly: Boolean = false,
                          audioAvailable: Boolean = false, toggleAudio: () -> Unit = {}) {
    var pickerOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    LibraryStatus(local, library)
    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
    val liked = local.contains(video.id, SavedKind.LIKE)
    val disliked = local.contains(video.id, SavedKind.DISLIKE)
    val later = local.contains(video.id, SavedKind.WATCH_LATER)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = liked, enabled = local.loaded,
            onClick = { library.setSaved(video, SavedKind.LIKE, !liked) },
            label = { Text(stringResource(if (liked) R.string.local_liked else R.string.local_like)) },
            leadingIcon = { Icon(painterResource(R.drawable.you_like), contentDescription = null, modifier = Modifier.size(18.dp)) })
        FilterChip(selected = disliked, enabled = local.loaded,
            onClick = { library.setSaved(video, SavedKind.DISLIKE, !disliked) },
            label = { Text(stringResource(R.string.local_dislike)) },
            leadingIcon = { Icon(painterResource(R.drawable.you_dislike), contentDescription = null, modifier = Modifier.size(18.dp)) })
        FilterChip(selected = later, enabled = local.loaded,
            onClick = { library.setSaved(video, SavedKind.WATCH_LATER, !later) },
            label = { Text(stringResource(if (later) R.string.local_saved_later else R.string.local_later)) },
            leadingIcon = { Icon(painterResource(R.drawable.you_later), contentDescription = null, modifier = Modifier.size(18.dp)) })
        AssistChip(onClick = queue, label = { Text(if (thai) "คิวการเล่น" else "Queue") })
        if (audioAvailable) FilterChip(selected = audioOnly, onClick = toggleAudio,
            label = { Text(if (thai) "เฉพาะเสียง" else "Audio only") })
        AssistChip(onClick = download, enabled = !video.membersOnly, label = { Text(stringResource(R.string.offline_download)) })
        AssistChip(onClick = { pickerOpen = true }, enabled = local.loaded,
            label = { Text(stringResource(R.string.watch_action_save)) })
    }
    if (pickerOpen) PlaylistPicker(video, local, library) { pickerOpen = false }
}
