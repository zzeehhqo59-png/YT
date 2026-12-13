package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar

@Composable
internal fun ShortActions(video: VideoSummary, local: LibrarySnapshot, library: LocalLibrary,
                          channel: () -> Unit, save: () -> Unit) {
    val liked = local.contains(video.id, SavedKind.LIKE)
    val disliked = local.contains(video.id, SavedKind.DISLIKE)
    val later = local.contains(video.id, SavedKind.WATCH_LATER)
    ShortAction(R.drawable.you_like, stringResource(R.string.local_like), liked, local.loaded) {
        library.setSaved(video, SavedKind.LIKE, !liked)
    }
    ShortAction(R.drawable.you_dislike, stringResource(R.string.local_dislike), disliked, local.loaded) {
        library.setSaved(video, SavedKind.DISLIKE, !disliked)
    }
    ShortAction(R.drawable.you_later, stringResource(R.string.local_later), later, local.loaded) {
        library.setSaved(video, SavedKind.WATCH_LATER, !later)
    }
    ShortAction(R.drawable.playlist_plus, stringResource(R.string.playlist_add), false, local.loaded, save)
    ChannelAvatar(video.channelAvatarUrl, video.channelName, if (video.channelUrl == null) null else channel)
}

@Composable
private fun ShortAction(icon: Int, label: String, selected: Boolean, enabled: Boolean, action: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = action, enabled = enabled,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (selected) Color.White else Color.Black.copy(alpha = .45f),
                contentColor = if (selected) Color.Black else Color.White)) {
            Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(24.dp))
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
