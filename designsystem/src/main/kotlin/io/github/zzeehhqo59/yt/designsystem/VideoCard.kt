package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.NumberFormat
import java.util.Locale
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
fun VideoCard(video: VideoSummary, onChannel: (String) -> Unit, open: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clickable(onClick = open).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(model = video.thumbnailUrl, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            video.durationSeconds?.takeIf { it > 0 }?.let { seconds ->
                Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), color = Color.Black.copy(alpha = 0.82f),
                    shape = MaterialTheme.shapes.extraSmall) {
                    Text(formatDuration(seconds), Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ChannelAvatar(video.channelAvatarUrl, video.channelName, video.channelUrl?.let { url -> { onChannel(url) } })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(video.title, modifier = Modifier.clickable(onClick = open), style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val views = video.viewCount?.let { stringResource(R.string.video_card_views, NumberFormat.getIntegerInstance().format(it)) }
            Text(video.channelName, modifier = if (video.channelUrl != null) Modifier.clickable { video.channelUrl?.let(onChannel) } else Modifier,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(listOfNotNull(views, video.publishedLabel?.takeIf { it.isNotBlank() }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60)
}

@Composable
fun ChannelAvatar(url: String?, name: String, onClick: (() -> Unit)? = null) {
    val modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
    Box(if (onClick != null) modifier.clickable(onClick = onClick) else modifier, contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(Locale.ROOT), style = MaterialTheme.typography.titleMedium)
        if (!url.isNullOrBlank()) AsyncImage(model = url, contentDescription = name,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
