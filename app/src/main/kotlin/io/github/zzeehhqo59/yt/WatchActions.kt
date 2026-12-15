package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.database.SavedKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
internal fun WatchActions(video: VideoSummary, local: LibrarySnapshot, library: LocalLibrary, download: () -> Unit = {},
                          queue: () -> Unit = {}, audioOnly: Boolean = false,
                          audioAvailable: Boolean = false, toggleAudio: () -> Unit = {}) {
    var pickerOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    var menuOpen by remember(video.id) { mutableStateOf(false) }
    LibraryStatus(local, library)
    val liked = local.contains(video.id, SavedKind.LIKE)
    val disliked = local.contains(video.id, SavedKind.DISLIKE)
    val later = local.contains(video.id, SavedKind.WATCH_LATER)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WatchRatingButton(liked, local.loaded, R.drawable.you_like, R.string.local_like) {
                    library.setSaved(video, SavedKind.LIKE, !liked)
                }
                VerticalDivider(Modifier.height(22.dp), color = MaterialTheme.colorScheme.outlineVariant)
                WatchRatingButton(disliked, local.loaded, R.drawable.you_dislike, R.string.local_dislike) {
                    library.setSaved(video, SavedKind.DISLIKE, !disliked)
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.playlist_more),
                    contentDescription = stringResource(R.string.watch_action_more))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.offline_download)) },
                    enabled = !video.membersOnly,
                    onClick = { menuOpen = false; download() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.watch_action_add_playlist)) },
                    enabled = local.loaded,
                    onClick = { menuOpen = false; pickerOpen = true }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (later) R.string.watch_action_remove_later else R.string.local_later)) },
                    enabled = local.loaded,
                    onClick = { menuOpen = false; library.setSaved(video, SavedKind.WATCH_LATER, !later) }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.watch_action_queue)) },
                    onClick = { menuOpen = false; queue() }
                )
                if (audioAvailable) DropdownMenuItem(
                    text = { Text(stringResource(if (audioOnly) R.string.watch_action_video else R.string.watch_action_audio)) },
                    onClick = { menuOpen = false; toggleAudio() }
                )
            }
        }
    }
    if (pickerOpen) PlaylistPicker(video, local, library) { pickerOpen = false }
}

@Composable
private fun WatchRatingButton(checked: Boolean, enabled: Boolean, drawable: Int, label: Int, onClick: () -> Unit) {
    IconToggleButton(
        checked = checked, enabled = enabled, onCheckedChange = { onClick() },
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Icon(painterResource(drawable), contentDescription = stringResource(label), modifier = Modifier.size(20.dp))
    }
}
