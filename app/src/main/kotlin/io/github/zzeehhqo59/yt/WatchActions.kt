package io.github.zzeehhqo59.yt

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.database.SavedKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WatchActions(
    video: VideoSummary, local: LibrarySnapshot, library: LocalLibrary,
    download: () -> Unit = {}, queue: () -> Unit = {}, audioOnly: Boolean = false,
    audioAvailable: Boolean = false, toggleAudio: () -> Unit = {}
) {
    var pickerOpen by rememberSaveable(video.id) { mutableStateOf(false) }
    var menuOpen by remember(video.id) { mutableStateOf(false) }
    val liked = local.contains(video.id, SavedKind.LIKE)
    val disliked = local.contains(video.id, SavedKind.DISLIKE)
    val later = local.contains(video.id, SavedKind.WATCH_LATER)
    Row(
        Modifier.wrapContentWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(13.dp)),
            verticalAlignment = Alignment.CenterVertically) {
            RatingAction(liked, local.loaded, R.drawable.you_like, R.string.local_like) {
                library.setSaved(video, SavedKind.LIKE, !liked)
            }
            VerticalDivider(Modifier.height(20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            RatingAction(disliked, local.loaded, R.drawable.you_dislike, R.string.local_dislike) {
                library.setSaved(video, SavedKind.DISLIKE, !disliked)
            }
        }
        Spacer(Modifier.width(6.dp))
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.playlist_more), stringResource(R.string.yt_watch_more),
                        modifier = Modifier.size(22.dp))
                }
            }
        }
    }
    if (menuOpen) {
        ModalBottomSheet(onDismissRequest = { menuOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(io.github.zzeehhqo59.yt.feature.watch.R.string.watch_video_options_title),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { menuOpen = false }) {
                        Icon(painterResource(io.github.zzeehhqo59.yt.feature.watch.R.drawable.mini_close),
                            stringResource(io.github.zzeehhqo59.yt.feature.watch.R.string.watch_done))
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                DropdownMenuItem(text = { Text(stringResource(R.string.offline_download)) },
                    enabled = !video.membersOnly, onClick = { menuOpen = false; download() },
                    leadingIcon = { Icon(painterResource(R.drawable.yt_action_download), null) })
                DropdownMenuItem(text = { Text(stringResource(R.string.playlist_add)) },
                    enabled = local.loaded, onClick = { menuOpen = false; pickerOpen = true },
                    leadingIcon = { Icon(painterResource(R.drawable.playlist_plus), null) })
                DropdownMenuItem(text = { Text(stringResource(if (later) R.string.local_saved_later else R.string.local_later)) },
                    enabled = local.loaded,
                    leadingIcon = { Icon(painterResource(R.drawable.you_later), null) },
                    trailingIcon = { if (later) Text("✓") },
                    onClick = { menuOpen = false; library.setSaved(video, SavedKind.WATCH_LATER, !later) })
                DropdownMenuItem(text = { Text(stringResource(R.string.yt_watch_queue)) },
                    leadingIcon = { Icon(painterResource(R.drawable.yt_action_queue), null) },
                    onClick = { menuOpen = false; queue() })
                if (audioAvailable) DropdownMenuItem(
                    text = { Text(stringResource(if (audioOnly) R.string.yt_watch_video else R.string.yt_watch_audio)) },
                    leadingIcon = { Icon(painterResource(R.drawable.yt_action_audio), null) },
                    onClick = { menuOpen = false; toggleAudio() })
            }
        }
    }
    if (pickerOpen) PlaylistPicker(video, local, library) { pickerOpen = false }
}

@Composable
private fun RatingAction(selected: Boolean, enabled: Boolean, icon: Int, label: Int, toggle: () -> Unit) {
    val tint = animateColorAsState(
        if (selected) androidx.compose.ui.graphics.Color(0xFFFF765F) else MaterialTheme.colorScheme.onSurface,
        tween(160), label = "rating color")
    val scale = animateFloatAsState(if (selected) 1.09f else 1f, androidx.compose.animation.core.spring(dampingRatio = .52f, stiffness = 560f), label = "rating scale")
    IconToggleButton(checked = selected, onCheckedChange = { toggle() }, enabled = enabled,
        modifier = Modifier.size(48.dp)) {
        Icon(painterResource(icon), stringResource(label),
            tint = if (enabled) tint.value else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f),
            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value })
    }
}
