package io.github.zzeehhqo59.yt.feature.watch

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import java.util.Locale

internal data class NativeAudioChoice(val id: String, val label: String, val language: String?,
                                     val group: Tracks.Group, val index: Int, val original: Boolean = false) {
    val selected: Boolean get() = group.isTrackSelected(index)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun nativeAudioChoices(player: Player): List<NativeAudioChoice> =
    player.currentTracks.groups.flatMapIndexed { groupIndex, group ->
        if (group.type != C.TRACK_TYPE_AUDIO) emptyList() else
            (0 until group.length).filter { group.isTrackSupported(it) }.map { index ->
                val format = group.getTrackFormat(index)
                val language = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val label = format.label?.takeIf { it.isNotBlank() }
                    ?: language?.let { Locale.forLanguageTag(it).getDisplayName(Locale.getDefault()).ifBlank { it } }
                    ?: "Audio ${groupIndex + 1}"
                NativeAudioChoice("native:$groupIndex:$index", label, language, group, index,
                    original = format.label?.let { it.contains("(original)", true) || it.contains("ต้นฉบับ") || it.equals("original", true) } == true)
            }
    }.groupBy { it.language to it.label }.values.map { candidates ->
        candidates.firstOrNull { it.selected } ?: candidates.first()
    }

@androidx.annotation.OptIn(UnstableApi::class)
internal fun chooseNativeAudio(player: Player, choice: NativeAudioChoice?) {
    val builder = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .setPreferredAudioLanguage(choice?.language)
    if (choice != null) builder.setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
    player.trackSelectionParameters = builder.build()
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun nativeCaptionChoices(player: Player): List<NativeAudioChoice> =
    player.currentTracks.groups.flatMapIndexed { groupIndex, group ->
        if (group.type != C.TRACK_TYPE_TEXT) emptyList() else
            (0 until group.length).filter { group.isTrackSupported(it) }.map { index ->
                val format = group.getTrackFormat(index)
                val language = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val label = format.label?.takeIf { it.isNotBlank() }
                    ?: language?.let { Locale.forLanguageTag(it).getDisplayName(Locale.getDefault()).ifBlank { it } }
                    ?: "CC ${groupIndex + 1}"
                NativeAudioChoice("native-cc:$groupIndex:$index", label, language, group, index)
            }
    }

@androidx.annotation.OptIn(UnstableApi::class)
internal fun chooseNativeCaption(player: Player, choice: NativeAudioChoice?) {
    val builder = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, choice == null)
        .setPreferredTextLanguage(choice?.language)
    if (choice != null) builder.setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
    player.trackSelectionParameters = builder.build()
}
