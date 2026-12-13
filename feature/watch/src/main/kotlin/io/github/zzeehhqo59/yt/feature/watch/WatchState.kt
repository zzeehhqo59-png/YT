package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.SourceKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.VideoDescription
import io.github.zzeehhqo59.yt.core.settings.CaptionAppearance

enum class WatchPhase { RESOLVING, PREPARING, READY, FAILED }
enum class WatchFailure { NETWORK, LIMITED, EXTRACTOR, NO_STREAM, PLAYBACK }
enum class AccessRestriction { MEMBERS, PAID, PRIVATE, AGE, REGION, UNAVAILABLE }
data class WatchError(val kind: WatchFailure, val code: String, val traceId: String, val restriction: AccessRestriction? = null)
data class QualityChoice(val id: String, val height: Int?, val kind: SourceKind)
data class LanguageChoice(val id: String, val label: String, val automatic: Boolean = false, val original: Boolean = false)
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
    val related: List<VideoSummary> = emptyList(),
    val audioChoices: List<LanguageChoice> = emptyList(),
    val captionChoices: List<LanguageChoice> = emptyList(),
    val selectedAudioId: String? = null,
    val selectedCaptionId: String? = null,
    val languageSaveFailed: Boolean = false,
    val description: VideoDescription? = null,
    val captionAppearance: CaptionAppearance = CaptionAppearance(),
    val audioOnly: Boolean = false,
    val audioOnlyAvailable: Boolean = false,
    val audioOnlyUnavailable: Boolean = false
)

/** Only explicit provider exceptions establish an access restriction; never infer from a title. */
internal fun accessRestriction(error: Throwable): AccessRestriction? =
    generateSequence(error) { it.cause }.take(12).firstNotNullOfOrNull { cause ->
        when (cause.javaClass.name) {
            "org.schabi.newpipe.extractor.exceptions.PaidContentException" ->
                if (cause.message.orEmpty().contains("only available for members", ignoreCase = true))
                    AccessRestriction.MEMBERS else AccessRestriction.PAID
            "org.schabi.newpipe.extractor.exceptions.PrivateContentException" -> AccessRestriction.PRIVATE
            "org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException" -> AccessRestriction.AGE
            "org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException",
            "org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException" -> AccessRestriction.REGION
            "org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException" -> AccessRestriction.UNAVAILABLE
            else -> null
        }
    }

fun WatchError.messageResource(): Int = when (restriction) {
    AccessRestriction.MEMBERS -> R.string.watch_members_only
    AccessRestriction.PAID -> R.string.watch_paid_content
    AccessRestriction.PRIVATE -> R.string.watch_private
    AccessRestriction.AGE -> R.string.watch_age_restricted
    AccessRestriction.REGION -> R.string.watch_region_restricted
    AccessRestriction.UNAVAILABLE -> R.string.watch_unavailable
    null -> when (kind) {
        WatchFailure.NETWORK -> R.string.watch_network
        WatchFailure.LIMITED -> R.string.watch_limited
        WatchFailure.EXTRACTOR -> R.string.watch_extract
        WatchFailure.NO_STREAM -> R.string.watch_no_stream
        WatchFailure.PLAYBACK -> R.string.watch_play_error
    }
}
