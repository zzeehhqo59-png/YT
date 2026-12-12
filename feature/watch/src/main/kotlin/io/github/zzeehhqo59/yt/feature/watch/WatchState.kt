package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.SourceKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary

enum class WatchPhase { RESOLVING, PREPARING, READY, FAILED }
enum class WatchFailure { NETWORK, LIMITED, EXTRACTOR, NO_STREAM, PLAYBACK }
data class WatchError(val kind: WatchFailure, val code: String, val traceId: String)
data class QualityChoice(val id: String, val height: Int?, val kind: SourceKind)
data class WatchState(
    val activeId: String? = null,
    val video: VideoSummary? = null,
    val phase: WatchPhase = WatchPhase.RESOLVING,
    val choices: List<QualityChoice> = emptyList(),
    val selectedId: String? = null,
    val preferredHeight: Int? = null,
    val actualHeight: Int? = null,
    val qualitySaveFailed: Boolean = false,
    val speed: Float = 1f,
    val error: WatchError? = null,
    val playing: Boolean = false,
    val playRequested: Boolean = false,
    val related: List<VideoSummary> = emptyList()
)
