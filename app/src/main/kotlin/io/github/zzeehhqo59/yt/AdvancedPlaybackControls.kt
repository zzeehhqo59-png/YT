package io.github.zzeehhqo59.yt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.PlaylistCover
import io.github.zzeehhqo59.yt.feature.watch.WatchViewModel

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun PipPlayer(player: Player) {
    AndroidView(factory = { context ->
        PlayerView(context).apply {
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            this.player = player
        }
    }, update = { it.player = player }, onReset = null, onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize().background(Color.Black))
}

@Composable
internal fun AdvancedPlaybackControls(watch: WatchViewModel, pipSupported: Boolean) {
    val prefs by watch.advanced.collectAsStateWithLifecycle()
    val failed by watch.advancedError.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    HorizontalDivider()
    PlaybackSwitch(if (thai) "เล่นเบื้องหลัง" else "Background playback",
        if (thai) "เล่นต่อเมื่อออกจากแอปหรือปิดหน้าจอ ยกเว้น Shorts" else "Continue when leaving the app or turning off the screen, except Shorts",
        prefs.background) { watch.setAdvanced(prefs.copy(background = it)) }
    if (pipSupported) PlaybackSwitch(if (thai) "หน้าต่างลอยอัตโนมัติ" else "Automatic picture-in-picture",
        if (thai) "ย่อวิดีโอเป็นหน้าต่างลอยเมื่อออกจากหน้าตัวเล่น" else "Enter PiP when leaving the expanded video player",
        prefs.autoPip) { watch.setAdvanced(prefs.copy(autoPip = it)) }
    PlaybackSwitch(if (thai) "เล่นคลิปถัดไปอัตโนมัติ" else "Autoplay related videos",
        if (thai) "เล่นคิวที่จัดไว้ก่อน แล้วจึงเล่นวิดีโอที่เกี่ยวข้อง" else "Play the explicit queue first, then related videos",
        prefs.autoplay) { watch.setAdvanced(prefs.copy(autoplay = it)) }
    if (failed) Text(if (thai) "บันทึกการตั้งค่าไม่สำเร็จ" else "Could not save playback preferences", color = MaterialTheme.colorScheme.error)
}

@Composable
private fun PlaybackSwitch(title: String, description: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = value, onCheckedChange = change)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackQueueSheet(watch: WatchViewModel, close: () -> Unit) {
    val rows by watch.queue.collectAsStateWithLifecycle()
    val state by watch.state.collectAsStateWithLifecycle()
    val prefs by watch.advanced.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.82f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (thai) "คิวการเล่น" else "Playback queue", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = watch::clearUpcoming, enabled = rows.isNotEmpty()) { Text(if (thai) "ล้างคิว" else "Clear") }
            }
            state.video?.let { video ->
                Text(if (thai) "กำลังเล่น" else "Now playing", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlaylistCover(video.thumbnailUrl, Modifier.width(100.dp).aspectRatio(16f / 9f))
                    Column(Modifier.weight(1f)) {
                        Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(video.channelName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            PlaybackSwitch(if (thai) "เล่นคลิปถัดไปอัตโนมัติ" else "Autoplay",
                if (thai) "แนะนำคลิปถัดไปเมื่อคิวหมด" else "Related videos after the queue ends",
                prefs.autoplay) { watch.setAdvanced(prefs.copy(autoplay = it)) }
            HorizontalDivider()
            val next = watch.upcoming()
            if (rows.isEmpty()) {
                if (next == null) Text(if (thai) "ยังไม่มีคลิปในคิว" else "No upcoming videos", style = MaterialTheme.typography.bodyMedium)
                else {
                    Text(if (thai) "คลิปถัดไปจากระบบแนะนำ" else "Suggested next", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlaylistCover(next.thumbnailUrl, Modifier.width(100.dp).aspectRatio(16f / 9f))
                        Text(next.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)) {
                itemsIndexed(rows, key = { _, video -> video.id }) { index, video ->
                    QueueRow(video, index, rows.lastIndex,
                        play = { watch.playQueued(video.id); close() },
                        move = { watch.moveInQueue(video.id, it) },
                        remove = { watch.removeFromQueue(video.id) })
                }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = close, modifier = Modifier.weight(1f)) { Text(if (thai) "ปิด" else "Close") }
                Button(onClick = { watch.next(); close() }, enabled = next != null,
                    modifier = Modifier.weight(1f)) { Text(if (thai) "เล่นถัดไป" else "Next") }
            }
        }
    }
}

@Composable
private fun QueueRow(video: VideoSummary, index: Int, lastIndex: Int,
                     play: () -> Unit, move: (Int) -> Unit, remove: () -> Unit) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaylistCover(video.thumbnailUrl, Modifier.width(90.dp).aspectRatio(16f / 9f))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.channelName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = play, contentPadding = PaddingValues(0.dp)) { Text(if (thai) "เล่นตอนนี้" else "Play now") }
        }
        Column {
            val up = if (thai) "เลื่อนขึ้น" else "Move up"
            val down = if (thai) "เลื่อนลง" else "Move down"
            IconButton(onClick = { move(-1) }, enabled = index > 0, modifier = Modifier.size(36.dp).semantics { contentDescription = up }) { Text("↑") }
            IconButton(onClick = { move(1) }, enabled = index < lastIndex, modifier = Modifier.size(36.dp).semantics { contentDescription = down }) { Text("↓") }
        }
        val delete = if (thai) "นำออกจากคิว" else "Remove from queue"
        IconButton(onClick = remove, modifier = Modifier.size(36.dp).semantics { contentDescription = delete }) { Text("×") }
    }
}
