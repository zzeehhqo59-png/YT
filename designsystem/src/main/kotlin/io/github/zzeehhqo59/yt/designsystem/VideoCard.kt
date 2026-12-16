package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.util.Locale
import io.github.zzeehhqo59.yt.core.model.VideoSummary

data class VideoCardAction(val label: String, val enabled: Boolean = true, val run: () -> Unit)
val LocalVideoCardActions = staticCompositionLocalOf<(VideoSummary) -> List<VideoCardAction>> { { emptyList() } }

@Composable
fun VideoCard(video: VideoSummary, onChannel: (String) -> Unit, open: () -> Unit) =
    VideoCard(video, onChannel, compact = false, open = open)

@Composable
fun VideoCard(video: VideoSummary, onChannel: (String) -> Unit, compact: Boolean, progress: Float? = null, open: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).then(if (compact) Modifier.clip(MaterialTheme.shapes.medium) else Modifier).clickable(onClick = open)
                .background(MaterialTheme.colorScheme.surfaceVariant)) {
                AsyncImage(model = video.thumbnailUrl, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                progress?.takeIf { it > 0f }?.let { fraction ->
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = .4f))) {
                        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                    }
                }
                video.durationSeconds?.takeIf { it > 0 }?.let { seconds ->
                    Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp),
                        color = Color.Black.copy(alpha = 0.82f), shape = MaterialTheme.shapes.extraSmall) {
                        Text(formatDuration(seconds), Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = if (compact) 0.dp else 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                ChannelAvatar(video.channelAvatarUrl, video.channelName,
                    size = if (compact) 28.dp else 36.dp, onClick = video.channelUrl?.let { url -> { onChannel(url) } })
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(video.title, Modifier.clickable(onClick = open),
                        style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (video.membersOnly) Text(stringResource(R.string.video_members_only),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
                    val views = video.viewCount?.takeIf { it >= 0 }?.let {
                        stringResource(R.string.video_card_views, compactViews(it, locale))
                    }
                    val published = publishedText(video)
                    val metadata = listOfNotNull(video.channelName.takeIf { it.isNotBlank() }, views, published)
                        .joinToString(" · ")
                    if (metadata.isNotBlank()) Text(metadata,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                VideoCardMenu(video, onChannel, open)
            }
        }
    }
}

@Composable
private fun VideoCardMenu(video: VideoSummary, onChannel: (String) -> Unit, open: () -> Unit) {
    var expanded by remember(video.id) { mutableStateOf(false) }
    val actions = LocalVideoCardActions.current(video)
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.video_more), contentDescription = stringResource(R.string.video_card_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.video_card_play)) },
                onClick = { expanded = false; open() })
            video.channelUrl?.let { url ->
                DropdownMenuItem(text = { Text(stringResource(R.string.video_card_channel)) },
                    onClick = { expanded = false; onChannel(url) })
            }
            actions.forEach { action ->
                DropdownMenuItem(text = { Text(action.label) }, enabled = action.enabled,
                    onClick = { expanded = false; action.run() })
            }
        }
    }
}

@Composable
private fun publishedText(video: VideoSummary): String? {
    val age = relativeAgeMillis(video.publishedAtMillis, System.currentTimeMillis())
        ?: return video.publishedLabel?.takeIf { it.isNotBlank() }
    val minutes = age / 60_000
    if (minutes < 1) return stringResource(R.string.video_card_just_now)
    val (unit, amount) = when {
        minutes < 60 -> R.plurals.video_card_minutes to minutes
        minutes < 1440 -> R.plurals.video_card_hours to minutes / 60
        minutes < 10080 -> R.plurals.video_card_days to minutes / 1440
        minutes < 43200 -> R.plurals.video_card_weeks to minutes / 10080
        minutes < 525600 -> R.plurals.video_card_months to minutes / 43200
        else -> R.plurals.video_card_years to minutes / 525600
    }
    val count = amount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return pluralStringResource(unit, count, count)
}

private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60)
}

@Composable
fun ChannelAvatar(url: String?, name: String, onClick: (() -> Unit)? = null) =
    ChannelAvatar(url, name, size = 42.dp, onClick = onClick)

@Composable
fun ChannelAvatar(url: String?, name: String, size: Dp, onClick: (() -> Unit)? = null) {
    val modifier = Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
    Box(if (onClick != null) modifier.clickable(onClick = onClick) else modifier, contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(Locale.ROOT), style = MaterialTheme.typography.titleMedium)
        if (!url.isNullOrBlank()) AsyncImage(model = url, contentDescription = name,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
