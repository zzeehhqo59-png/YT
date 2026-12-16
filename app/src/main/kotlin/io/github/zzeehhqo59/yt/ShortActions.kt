package io.github.zzeehhqo59.yt

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
internal fun ShortActions(video: VideoSummary, local: LibrarySnapshot, library: LocalLibrary,
                          save: () -> Unit, download: () -> Unit = {}) {
    val liked = local.contains(video.id, SavedKind.LIKE)
    val disliked = local.contains(video.id, SavedKind.DISLIKE)
    val later = local.contains(video.id, SavedKind.WATCH_LATER)
    ShortAction(R.drawable.you_like, stringResource(R.string.local_like), liked, local.loaded) {
        library.setSaved(video, SavedKind.LIKE, !liked)
    }
    ShortAction(R.drawable.you_dislike, stringResource(R.string.local_dislike), disliked, local.loaded) {
        library.setSaved(video, SavedKind.DISLIKE, !disliked)
    }
    var menu by remember(video.id) { mutableStateOf(false) }
    Box {
        ShortAction(R.drawable.playlist_plus, stringResource(R.string.playlist_add), later, local.loaded) { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.local_later)) },
                leadingIcon = { Icon(painterResource(R.drawable.you_later), contentDescription = null) },
                trailingIcon = { if (later) Text("✓") }, onClick = {
                    menu = false
                    library.setSaved(video, SavedKind.WATCH_LATER, !later)
                })
            DropdownMenuItem(text = { Text(stringResource(R.string.offline_download)) }, enabled = !video.membersOnly,
                onClick = { menu = false; download() })
            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_add)) }, onClick = {
                menu = false
                save()
            })
        }
    }
}

@Composable
private fun ShortAction(icon: Int, label: String, selected: Boolean, enabled: Boolean, action: () -> Unit) {
    val scale by animateFloatAsState(if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = .65f), label = "short action selection")
    IconButton(onClick = action, enabled = enabled, modifier = Modifier.size(48.dp)
        .background(Color.Black.copy(alpha = .30f), CircleShape)) {
        Icon(painterResource(icon), contentDescription = label,
            modifier = Modifier.size(25.dp).graphicsLayer { scaleX = scale; scaleY = scale },
            tint = if (selected) Color(0xFFFF4060) else Color.White.copy(alpha = if (enabled) 1f else .45f))
    }
}
