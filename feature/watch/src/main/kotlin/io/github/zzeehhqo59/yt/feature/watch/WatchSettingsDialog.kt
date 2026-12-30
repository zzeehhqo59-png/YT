package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.model.SourceKind

@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun WatchSettingsDialog(state: WatchState, player: Player, close: () -> Unit,
                                 quality: (Int?) -> Unit, speed: (Float) -> Unit,
                                 audio: (String?) -> Unit = {}, caption: (String?) -> Unit = {}, initialPage: Int = 0) {
    var page by remember(state.activeId, initialPage) { mutableIntStateOf(initialPage) }
    var manifestHeights by remember { mutableStateOf(emptyList<Int>()) }
    var nativeAudio by remember { mutableStateOf(emptyList<NativeAudioChoice>()) }
    var nativeCaptions by remember { mutableStateOf(emptyList<NativeAudioChoice>()) }
    DisposableEffect(player) {
        fun updateTracks() {
            nativeAudio = nativeAudioChoices(player)
            nativeCaptions = nativeCaptionChoices(player)
            manifestHeights = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                .flatMap { group -> (0 until group.length).filter { group.isTrackSupported(it) }
                    .map { group.getTrackFormat(it).height } }.filter { it > 0 }.distinct()
        }
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { updateTracks() }
        }
        player.addListener(listener)
        updateTracks()
        onDispose { player.removeListener(listener) }
    }
    val current = state.choices.firstOrNull { it.id == state.selectedId }
    val adaptive = current?.kind in setOf(SourceKind.DASH, SourceKind.HLS)
    val manifestCaptions = nativeCaptions.takeIf { state.captionChoices.isEmpty() }.orEmpty()
    val manifestAudio = nativeAudio.takeIf { adaptive && it.size > 1 }.orEmpty()
    val heights = (state.choices.mapNotNull { it.height } + if (adaptive) manifestHeights else emptyList())
        .distinct().sortedDescending()
    val preferredLabel = state.preferredHeight?.let { "${it}p" } ?: stringResource(R.string.watch_auto)
    val actual = state.actualHeight ?: current?.height
    val actualLabel = actual?.let { "${it}p" } ?: "—"
    val canSelect = !state.audioOnly && state.choices.isNotEmpty() && state.phase != WatchPhase.RESOLVING
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(when (page) {
                    1 -> R.string.watch_quality
                    2 -> R.string.watch_speed
                    3 -> R.string.watch_audio_tracks
                    4 -> R.string.watch_captions
                    else -> R.string.watch_settings
                }), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { if (page == initialPage) close() else page = 0 }) {
                    Text(stringResource(if (page == initialPage) R.string.watch_done else R.string.watch_back))
                }
            }
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(key(page) { rememberScrollState() })) {
                when (page) {
                    0 -> {
                        SettingsRow(stringResource(R.string.watch_quality), preferredLabel, canSelect) { page = 1 }
                        SettingsRow(stringResource(R.string.watch_speed), "${state.speed}×", true) { page = 2 }
                        if (state.audioChoices.size > 1 || manifestAudio.isNotEmpty()) SettingsRow(stringResource(R.string.watch_audio_tracks),
                            manifestAudio.firstOrNull { it.selected }?.label ?: state.audioChoices.firstOrNull { it.id == state.selectedAudioId }?.label ?: stringResource(R.string.watch_audio_default),
                            state.phase == WatchPhase.READY) { page = 3 }
                        if (!state.audioOnly && (state.captionChoices.isNotEmpty() || manifestCaptions.isNotEmpty())) SettingsRow(stringResource(R.string.watch_captions),
                            manifestCaptions.firstOrNull { it.selected }?.label ?: state.captionChoices.firstOrNull { it.id == state.selectedCaptionId }?.label ?: stringResource(R.string.watch_cc_off),
                            state.phase == WatchPhase.READY) { page = 4 }
                        Text(if (state.audioOnly) stringResource(R.string.watch_audio_only) else stringResource(R.string.watch_current_quality, actualLabel),
                            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!state.audioOnly && state.preferredHeight != null && actual != null && actual != state.preferredHeight) Text(
                            stringResource(R.string.watch_quality_fallback, preferredLabel), style = MaterialTheme.typography.bodySmall)
                        if (!state.audioOnly && state.preferredHeight == null && !adaptive && current != null) Text(
                            stringResource(R.string.watch_auto_fixed), style = MaterialTheme.typography.bodySmall)
                    }
                    1 -> {
                        QualityRadio(stringResource(R.string.watch_auto), state.preferredHeight == null) { if (canSelect) { quality(null); close() } }
                        if (state.preferredHeight != null && state.preferredHeight !in heights) Text(
                            stringResource(R.string.watch_quality_fallback, preferredLabel), Modifier.padding(vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall)
                        heights.forEach { height ->
                            QualityRadio("${height}p", state.preferredHeight == height) { if (canSelect) { quality(height); close() } }
                        }
                        Text(stringResource(R.string.watch_quality_remember), Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    2 -> listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { value ->
                        QualityRadio("${value}×", state.speed == value) { speed(value); close() }
                    }
                    3 -> {
                        if (state.audioChoices.none { it.original } && manifestAudio.none { it.original })
                            QualityRadio(stringResource(R.string.watch_audio_default), state.selectedAudioId == null && player.trackSelectionParameters.overrides.isEmpty()) { audio(null); close() }
                        manifestAudio.forEach { track -> QualityRadio(track.label, track.selected) { audio(track.id); close() } }
                        if (manifestAudio.isEmpty()) state.audioChoices.forEach { track ->
                            val label = if (track.original) stringResource(R.string.watch_track_original, track.label) else track.label
                            QualityRadio(label, state.selectedAudioId == track.id) { audio(track.id); close() }
                        }
                    }
                    4 -> {
                        QualityRadio(stringResource(R.string.watch_cc_off), state.selectedCaptionId == null && manifestCaptions.none { it.selected }) { caption(null); close() }
                        manifestCaptions.forEach { track -> QualityRadio(track.label, track.selected) { caption(track.id); close() } }
                        state.captionChoices.forEach { track ->
                            val label = if (track.automatic) stringResource(R.string.watch_track_automatic, track.label) else track.label
                            QualityRadio(label, state.selectedCaptionId == track.id) { caption(track.id); close() }
                        }
                    }
                }
                if (state.languageSaveFailed) Text(stringResource(R.string.watch_language_save_failed), color = MaterialTheme.colorScheme.error)
                if (state.qualitySaveFailed) Text(stringResource(R.string.watch_quality_save_failed), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String, enabled: Boolean, select: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, onClick = select),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.widthIn(max = 150.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun QualityRadio(label: String, selected: Boolean, select: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = select),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}
