package io.github.zzeehhqo59.yt.feature.watch

import android.content.Context
import android.os.SystemClock
import androidx.media3.exoplayer.analytics.AnalyticsListener
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticOutcome
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import androidx.media3.common.VideoSize
import io.github.zzeehhqo59.yt.core.settings.PlaybackPreferences
import io.github.zzeehhqo59.yt.core.settings.AdvancedPlaybackPreferences
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.settings.CaptionAppearance
import io.github.zzeehhqo59.yt.core.settings.CaptionDefaults
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.PlaybackAudioTrack
import io.github.zzeehhqo59.yt.core.model.PlaybackCaption
import io.github.zzeehhqo59.yt.core.model.SourceKind
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import io.github.zzeehhqo59.yt.engine.extractor_api.PlaybackExtractor
import io.github.zzeehhqo59.yt.engine.playback.PlaybackController
import io.github.zzeehhqo59.yt.engine.playback.QualitySelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class WatchViewModel(context: Context, private val extractor: PlaybackExtractor,
                     private val diagnostics: DiagnosticStore, private val library: LocalLibrary,
                     private val recommendations: RecommendationStore) : ViewModel() {
    private val controller = PlaybackController(context)
    private val network = context.applicationContext.getSystemService(android.net.ConnectivityManager::class.java)
    private fun wifi(): Boolean = runCatching {
        network?.let { manager -> manager.getNetworkCapabilities(manager.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) } == true
    }.getOrDefault(false)
    private var lastWifi = wifi()
    private var manualQuality = false
    private var qualityPolicy = 0
    private fun applyNetworkQuality() {
        if (manualQuality || offlinePlan != null) return
        qualityPolicy = mutableAdvanced.value.quality(shortMode, wifi())
        preferredHeight = PlaybackPreferences.qualityHeight(qualityPolicy, shortMode, wifi())
        mutable.update { it.copy(preferredHeight = if (qualityPolicy > 0) preferredHeight else null) }
    }
    val player: Player get() = controller.player
    private val history = PlaybackHistoryTracker(library, player, recommendations)
    private val prefetch = ShortPrefetch(viewModelScope, extractor, diagnostics)
    private val shortVisit = ShortVisit { android.os.SystemClock.elapsedRealtime() }
    private var shortMode = false
    val isShortSession: Boolean get() = shortMode
    private val mutable = MutableStateFlow(WatchState())
    val state = mutable.asStateFlow()
    private var videoId: String? = null
    private var knownShortForVideo = false
    private var offlinePlan: io.github.zzeehhqo59.yt.core.model.PlaybackPlan? = null
    private val playQueue = PlaybackQueue()
    private val offlineQueueOptions = mutableMapOf<String, PlaybackOption>()
    private val mutableQueue = MutableStateFlow<List<VideoSummary>>(emptyList())
    val queue = mutableQueue.asStateFlow()
    private val mutableAdvanced = MutableStateFlow(AdvancedPlaybackPreferences())
    val advanced = mutableAdvanced.asStateFlow()
    private val advancedWrites = Channel<AdvancedPlaybackPreferences>(Channel.CONFLATED)
    private var advancedEdited = false
    private var advancedLoaded = false
    private var speedEditedForVideo = false
    private val mutableAdvancedError = MutableStateFlow(false)
    val advancedError = mutableAdvancedError.asStateFlow()
    private var pip = false
    private var resumeAfterConfiguration = false
    private var audioMode = false
    private var directAudio = emptyList<PlaybackAudioTrack>()
    private fun mayPlay() = PlaybackPolicy.mayPlay(foreground, pip, mutableAdvanced.value.background, shortMode)
    private fun videoEnabled() = PlaybackPolicy.videoEnabled(foreground, pip, audioMode)
    private fun publishQueue() { mutableQueue.value = playQueue.items }
    private fun clearQueue() { playQueue.clear(); offlineQueueOptions.clear(); publishQueue(); prefetch.clear() }
    fun upcoming(): VideoSummary? = playQueue.items.firstOrNull()
        ?: if (mutableAdvanced.value.autoplay && offlinePlan == null && !shortMode)
            playQueue.suggested(mutable.value.related, videoId) { recommendations.state.value?.allows(it) != false }
        else null

    fun addToQueue(video: VideoSummary, next: Boolean = false) {
        if (shortMode || video.membersOnly) return
        if (videoId == null) { open(video.id, video.isShort); return }
        if (playQueue.add(video, videoId, next)) { publishQueue(); prefetch.clear() }
    }
    fun removeFromQueue(id: String) { playQueue.remove(id); offlineQueueOptions.remove(id); publishQueue(); prefetch.clear() }
    fun moveInQueue(id: String, delta: Int) { playQueue.move(id, delta); publishQueue(); prefetch.clear() }
    fun clearUpcoming() { playQueue.items.forEach { playQueue.remove(it.id) }; offlineQueueOptions.clear(); publishQueue(); prefetch.clear() }
    fun playQueued(id: String) {
        val target = playQueue.take(id) ?: return
        advance(target)
    }

    fun next() {
        if (shortMode || videoId == null) return
        val target = playQueue.pop() ?: upcoming() ?: return
        advance(target)
    }

    private fun advance(target: VideoSummary) {
        mutable.value.video?.let { playQueue.rememberCurrent(it, offlinePlan?.options?.firstOrNull()) }
        playTarget(target, offlineQueueOptions.remove(target.id))
    }

    val hasPrevious: Boolean get() = !shortMode && playQueue.hasPrevious

    fun previous() {
        if (shortMode) return
        val current = mutable.value.video ?: return
        val prior = playQueue.previous(current)
        if (prior == null) {
            if (controller.seekable) player.seekToDefaultPosition()
            return
        }
        offlineQueueOptions.remove(prior.video.id)
        offlinePlan?.options?.firstOrNull()?.let { offlineQueueOptions[current.id] = it }
        playTarget(prior.video, prior.local)
    }

    private fun playTarget(video: VideoSummary, offlineOption: PlaybackOption?) {
        publishQueue()
        if (offlineOption != null) {
            prefetch.clear()
            startVideo(video.id, null, offline = io.github.zzeehhqo59.yt.core.model.PlaybackPlan(video, listOf(offlineOption)), restore = false)
        } else {
            prefetch.retain(video.id)
            startVideo(video.id, null, restore = false, keepAudioMode = true, knownShort = video.isShort)
        }
    }

    fun setAdvanced(value: AdvancedPlaybackPreferences) {
        if (value.defaultSpeed !in PlaybackPreferences.PLAYBACK_SPEEDS || value.controlsTimeoutSeconds !in PlaybackPreferences.CONTROL_TIMEOUTS) return
        advancedEdited = true
        mutableAdvanced.value = value
        advancedWrites.trySend(value)
        if (videoId != null && !manualQuality && offlinePlan == null) {
            applyNetworkQuality()
            if (options.firstOrNull { it.id == mutable.value.selectedId }?.let(QualitySelector::adaptive) == true) controller.updateAdaptiveCap(preferredHeight, qualityPolicy > 0)
        }
        if (!mayPlay()) { pendingPlay = false; controller.pause() }
        prefetch.clear()
    }
    fun setPip(active: Boolean) {
        pip = active
        controller.setVideoEnabled(videoEnabled())
        if (!mayPlay()) { pendingPlay = false; controller.pause() }
    }
    fun selectAudioOnly(enabled: Boolean) {
        if (shortMode || mutable.value.phase != WatchPhase.READY || audioMode == enabled) return
        if (!mutable.value.audioOnlyAvailable || offlinePlan?.options?.firstOrNull()?.id == "offline-audio") return
        val option = options.firstOrNull { it.id == mutable.value.selectedId }
            ?: QualitySelector.choose(playableOptions(), preferredHeight) ?: return
        audioMode = enabled
        val available = if (enabled) directAudio else audioTracks
        val selected = available.firstOrNull { it.id == mutable.value.selectedAudioId }
            ?: available.firstOrNull { it.id == manualAudioId }
            ?: available.firstOrNull { it.original }
        if (selected != null) preferredAudioLanguage = selected.language
        if (!enabled && selected == null) manualAudioId = null
        mutable.update { it.copy(audioOnly = enabled, selectedAudioId = selected?.id,
            audioChoices = available.map { track -> LanguageChoice(track.id, track.label, original = track.original) }) }
        val chosen = if (enabled) option else QualitySelector.choose(playableOptions(), preferredHeight) ?: option
        restartTracks(chosen)
    }
    private var options = emptyList<PlaybackOption>()
    private var audioTracks = emptyList<PlaybackAudioTrack>()
    private var captions = emptyList<PlaybackCaption>()
    private var load: Job? = null
    private var prepareStartedAt = 0L
    private var foreground = false
    private var pendingPlay = true
    private var resumePosition = 0L
    private var refreshed = false
    private var released = false
    private val preferences = PlaybackPreferences(context, diagnostics)
    private val initialAdvanced = viewModelScope.async { preferences.readAdvanced() }
    private val initialQuality = viewModelScope.async { preferences.readQuality() }
    private val mutableDefaultQuality = MutableStateFlow<Int?>(null)
    val defaultQuality = mutableDefaultQuality.asStateFlow()
    private var qualityLoaded = false
    private var preferredHeight: Int? = null
    private val seekInterval = MutableStateFlow(10)
    val seekSeconds = seekInterval.asStateFlow()
    private val seekError = MutableStateFlow(false)
    val seekSaveFailed = seekError.asStateFlow()
    private val seekWrites = Channel<Int>(Channel.CONFLATED)
    private var seekEdited = false
    private val qualityWrites = Channel<Int>(Channel.CONFLATED)
    private var adaptiveFallback = false
    private val initialLanguages = viewModelScope.async { preferences.readLanguages() }
    private var languageLoaded = false
    private var preferredAudioLanguage: String? = null
    private var manualAudioId: String? = null
    private var preferredCaptionLanguage: String? = null
    private var captionsEnabledForVideo = false
    private val initialCaptionDefaults = viewModelScope.async { preferences.readCaptionDefaults() }
    private val mutableCaptionDefaults = MutableStateFlow(CaptionDefaults())
    val captionDefaults = mutableCaptionDefaults.asStateFlow()
    private val captionDefaultWrites = Channel<CaptionDefaults>(Channel.CONFLATED)
    private var captionDefaultsEdited = false
    private val appearanceWrites = Channel<CaptionAppearance>(Channel.CONFLATED)
    private var appearanceEdited = false
    private val languageWrites = Channel<Pair<String?, String?>>(Channel.CONFLATED)

    private var health = PlaybackHealth()
    private var recovery: Job? = null
    private var dropped = 0
    private var droppedWindowMs = 0L
    private var lastDropReport = 0L

    private val analytics = object : AnalyticsListener {
        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (released || !videoEnabled() || mutable.value.phase != WatchPhase.READY || droppedFrames <= 0) return
            if (eventTime.windowIndex !in 0 until eventTime.timeline.windowCount || eventTime.timeline.getWindow(eventTime.windowIndex,
                    androidx.media3.common.Timeline.Window()).mediaItem.mediaId != videoId) return
            dropped += droppedFrames
            droppedWindowMs += elapsedMs.coerceAtLeast(0)
            if (SystemClock.elapsedRealtime() - lastDropReport >= 10_000) flushDrops()
        }
    }

    private fun flushDrops() {
        if (dropped == 0) return
        diagnostics.observe(Operation.PLAY_DROPPED_FRAMES, droppedWindowMs, dropped, DiagnosticOutcome.OBSERVED)
        dropped = 0
        droppedWindowMs = 0L
        lastDropReport = SystemClock.elapsedRealtime()
    }

    private fun finishWait() {
        recovery?.cancel()
        recovery = null
        health.finishWait(SystemClock.elapsedRealtime())?.let {
            diagnostics.observe(Operation.PLAY_REBUFFER, it, 1, DiagnosticOutcome.OBSERVED)
        }
    }

    private fun resetTracking() {
        finishWait()
        health.resetSource()
        flushDrops()
    }

    private fun spareBandwidth() = player.isPlaying && PlaybackHealth.canPrefetch(
        player.totalBufferedDuration, player.duration - player.currentPosition, player.playbackParameters.speed, shortMode)

    fun canPreviewComments() = foreground && !shortMode && offlinePlan == null && mutableAdvanced.value.prefetch &&
        spareBandwidth() && wifi() && network?.isActiveNetworkMetered == false

    private fun mayReduce() = !manualQuality && qualityPolicy <= 0 && !shortMode && offlinePlan == null &&
        !audioMode && videoEnabled() && mayPlay() && controller.seekable && !player.isCurrentMediaItemLive

    private fun trackWait() {
        val timeout = health.beginWait(SystemClock.elapsedRealtime()) ?: return
        prefetch.clear()
        val current = options.firstOrNull { it.id == mutable.value.selectedId } ?: return
        // Media3 handles a manifest itself. Only a starving fixed stream needs a one-off replacement.
        if (!mayReduce() || QualitySelector.adaptive(current)) return
        recovery = viewModelScope.launch {
            delay(timeout)
            if (released || !player.playWhenReady || player.playbackState != Player.STATE_BUFFERING ||
                player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE ||
                player.totalBufferedDuration > 750L || current.id != mutable.value.selectedId) return@launch
            val now = SystemClock.elapsedRealtime()
            val next = health.lower(now, mayReduce(), current, playableOptions()) ?: return@launch
            val waited = now - (health.waitingSince ?: return@launch)
            recovery = null
            finishWait()
            health.switched(now)
            diagnostics.observe(Operation.PLAY_AUTO_STEP_DOWN, waited, requireNotNull(next.height), DiagnosticOutcome.OBSERVED)
            prepare(next, controller.position, true)
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (released) return
            when {
                player.isPlaying -> {
                    finishWait()
                    health.playing()
                }
                mutable.value.phase == WatchPhase.READY && player.playWhenReady &&
                    player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
                    player.playbackState == Player.STATE_BUFFERING -> trackWait()
                else -> {
                    finishWait()
                    health.resetSource()
                    if (player.playbackState == Player.STATE_ENDED || !player.playWhenReady) flushDrops()
                }
            }
        }

        @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            val current = options.firstOrNull { it.id == mutable.value.selectedId } ?: return
            if (audioMode || !QualitySelector.adaptive(current) || manualAudioId != null) return
            val original = nativeAudioChoices(player).firstOrNull { it.original } ?: return
            if (!original.selected) chooseNativeAudio(player, original)
        }
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            mutable.update { it.copy(actualHeight = videoSize.height.takeIf { height -> height > 0 }) }
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && mutable.value.phase == WatchPhase.PREPARING) {
                if (prepareStartedAt > 0) diagnostics.timing(Operation.PLAY_READY,
                    android.os.SystemClock.elapsedRealtime() - prepareStartedAt)
                prepareStartedAt = 0L
                mutable.update { it.copy(phase = WatchPhase.READY) }
            }
            mutable.update { it.copy(playRequested = player.playWhenReady && playbackState != Player.STATE_ENDED) }
            if (playbackState == Player.STATE_ENDED) {
                history.save(mutable.value.video)
                val endedId = videoId
                if (!shortMode && mayPlay() && upcoming() != null) viewModelScope.launch {
                    if (videoId == endedId && player.playbackState == Player.STATE_ENDED && mayPlay()) next()
                }
            }
        }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady && !mayPlay()) {
                viewModelScope.launch { if (!mayPlay() && player.playWhenReady) controller.pause() }
            }
            mutable.update { it.copy(playRequested = playWhenReady && player.playbackState != Player.STATE_ENDED) }
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mutable.update { it.copy(playing = isPlaying, audioOnlyUnavailable = it.audioOnlyUnavailable && !isPlaying) }
            history.playingChanged(isPlaying, mutable.value.video)
            if (shortMode) shortVisit.playing(isPlaying)
            if (mutable.value.phase == WatchPhase.READY) history.save(mutable.value.video)
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                finishWait()
                health.resetSource()
                prefetch.clear()
            }
            history.discontinuity()
        }
        override fun onPlayerError(error: PlaybackException) {
            if (released || videoId == null || mutable.value.phase == WatchPhase.RESOLVING) return
            if (shortMode) shortVisit.invalidate()
            prefetch.clear()
            resumePosition = controller.position
            val status = PlaybackController.httpStatus(error)
            if (!refreshed && status in setOf(403, 410) && mayPlay() && offlinePlan == null) {
                refreshed = true
                diagnostics.report(ErrorCode.STREAM_REFRESH, Operation.REFRESH_STREAM)
                resolve(resumePosition, play = player.playWhenReady, refresh = true)
            } else if (status == 429) {
                fail(WatchFailure.LIMITED, ErrorCode.RATE_LIMITED, Operation.PLAY)
            } else if (!tryAdaptiveFallback(resumePosition, player.playWhenReady)) {
                fail(WatchFailure.PLAYBACK, ErrorCode.PLAYBACK, Operation.PLAY)
            }
        }
    }

    private suspend fun loadAdvanced() {
        val saved = initialAdvanced.await()
        if (advancedLoaded) return
        advancedLoaded = true
        if (!advancedEdited) {
            mutableAdvanced.value = saved
            if (!speedEditedForVideo && (videoId == null || mutable.value.phase == WatchPhase.RESOLVING)) {
                mutable.update { it.copy(speed = saved.defaultSpeed) }
            }
            if (!mayPlay()) { pendingPlay = false; controller.pause() }
        }
    }

    private suspend fun loadQuality() {
        val saved = initialQuality.await()
        if (qualityLoaded) return
        qualityLoaded = true
        mutableDefaultQuality.value = saved
    }

    fun setDefaultQuality(height: Int?) {
        if (height != null && height !in 1..8640) return
        qualityLoaded = true
        preferredHeight = height
        mutableDefaultQuality.value = height
        mutable.update { it.copy(preferredHeight = height, qualitySaveFailed = false) }
        qualityWrites.trySend(height ?: 0)
    }

    init {
        controller.addAnalyticsListener(analytics)
        player.addListener(listener)
        viewModelScope.launch { loadQuality() }
        viewModelScope.launch {
            loadAdvanced()
            for (value in advancedWrites) {
                try { preferences.setAdvanced(value); mutableAdvancedError.value = false }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { mutableAdvancedError.value = true; diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_PLAYBACK_SETTINGS) }
            }
        }
        viewModelScope.launch {
            val saved = initialCaptionDefaults.await()
            if (!captionDefaultsEdited) mutableCaptionDefaults.value = saved
            for (value in captionDefaultWrites) {
                try { preferences.setCaptionDefaults(value); mutable.update { it.copy(languageSaveFailed = false) } }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_PLAYBACK_SETTINGS)
                    mutable.update { it.copy(languageSaveFailed = true) }
                }
            }
        }
        viewModelScope.launch {
            val saved = preferences.readCaptionAppearance()
            if (!appearanceEdited) mutable.update { it.copy(captionAppearance = saved) }
            for (value in appearanceWrites) {
                try { preferences.setCaptionAppearance(value) }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_PLAYBACK_SETTINGS)
                    mutable.update { it.copy(languageSaveFailed = true) }
                }
            }
        }
        viewModelScope.launch {
            val saved = preferences.readSeekSeconds()
            if (!seekEdited) seekInterval.value = saved
            for (seconds in seekWrites) {
                try {
                    preferences.setSeekSeconds(seconds)
                    seekError.value = false
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    seekError.value = true
                    diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_PLAYBACK_SETTINGS)
                }
            }
        }
        viewModelScope.launch {
            for (value in qualityWrites) {
                try {
                    preferences.setQuality(value.takeIf { it > 0 })
                    mutable.update { it.copy(qualitySaveFailed = false) }
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_PLAYBACK_SETTINGS)
                    mutable.update { it.copy(qualitySaveFailed = true) }
                }
            }
        }
        viewModelScope.launch {
            for ((audio, caption) in languageWrites) {
                try {
                    preferences.setLanguages(audio, caption)
                    mutable.update { it.copy(languageSaveFailed = false) }
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_PLAYBACK_SETTINGS)
                    mutable.update { it.copy(languageSaveFailed = true) }
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(5_000)
                val currentWifi = wifi()
                if (currentWifi != lastWifi) {
                    lastWifi = currentWifi
                    prefetch.clear()
                    if (videoId != null && !manualQuality && offlinePlan == null) {
                        applyNetworkQuality()
                        if (options.firstOrNull { it.id == mutable.value.selectedId }?.let(QualitySelector::adaptive) == true) controller.updateAdaptiveCap(preferredHeight, qualityPolicy > 0)
                    }
                }
                if (player.isPlaying && mutable.value.phase == WatchPhase.READY) {
                    history.save(mutable.value.video)
                    if (dropped > 0 && SystemClock.elapsedRealtime() - lastDropReport >= 10_000) flushDrops()
                    if (mutableAdvanced.value.prefetch && !shortMode && foreground && offlinePlan == null && player.duration > 0 &&
                        player.duration - controller.position in 1..30_000L && spareBandwidth()) {
                        upcoming()?.let { prefetch.schedule(it.id, Operation.RESOLVE_STREAM) }
                    }
                }
            }
        }
    }

    fun open(id: String) = open(id, false)

    fun open(id: String, knownShort: Boolean) {
        clearQueue()
        if (videoId == id && !shortMode && offlinePlan == null) {
            if (knownShort) { knownShortForVideo = true; mutable.update { it.copy(video = it.video?.copy(isShort = true)) } }
            return
        }
        prefetch.clear()
        startVideo(id, null, knownShort = knownShort)
    }

    fun playAll(videos: List<io.github.zzeehhqo59.yt.core.model.VideoSummary>) {
        val items = videos.distinctBy { it.id }.take(500)
        if (items.isEmpty()) return
        offlineQueueOptions.clear()
        playQueue.replace(items.drop(1))
        publishQueue()
        prefetch.clear()
        startVideo(items.first().id, null, restore = false, knownShort = items.first().isShort)
    }

    fun openOffline(video: io.github.zzeehhqo59.yt.core.model.VideoSummary, option: PlaybackOption) {
        require(localOfflineOption(option))
        clearQueue()
        startVideo(video.id, null, offline = io.github.zzeehhqo59.yt.core.model.PlaybackPlan(video, listOf(option)))
    }

    private fun localOfflineOption(option: PlaybackOption): Boolean {
        fun allowed(url: String) = url.startsWith("file:") || url.startsWith("content://com.android.externalstorage.documents/")
        return allowed(option.videoUrl) && option.audioUrl?.let(::allowed) != false
    }

    fun playAllOffline(videos: List<Pair<VideoSummary, PlaybackOption>>) {
        val items = videos.filter { localOfflineOption(it.second) }.distinctBy { it.first.id }.take(500)
        if (items.isEmpty()) return
        clearQueue()
        playQueue.replace(items.drop(1).map { it.first })
        items.drop(1).forEach { offlineQueueOptions[it.first.id] = it.second }
        publishQueue()
        val (first, option) = items.first()
        startVideo(first.id, null, offline = io.github.zzeehhqo59.yt.core.model.PlaybackPlan(first, listOf(option)), restore = false)
    }

    fun openShort(video: io.github.zzeehhqo59.yt.core.model.VideoSummary, deliberateSwipe: Boolean) {
        if (!video.isShort || (shortMode && videoId == video.id)) return
        if (!shortMode) clearQueue()
        if (shortMode && deliberateSwipe) {
            val previous = videoId
            val chosen = shortVisit.finish()
            if (previous != null && chosen != null)
                recommendations.recordShortVisit(previous, chosen, System.currentTimeMillis())
        }
        recommendations.markShortExposed(video.id)
        prefetch.retain(video.id)
        startVideo(video.id, video)
    }

    fun prefetchShort(ids: List<String>) {
        val onWifi = wifi()
        val mode = mutableAdvanced.value.preload(onWifi)
        if (mode < 0 || !shortMode || !foreground || mutable.value.phase != WatchPhase.READY || !player.isPlaying) return
        val height = PlaybackPreferences.qualityHeight(mutableAdvanced.value.quality(true, onWifi), true, onWifi)
        prefetch.scheduleWindow(ids.filter { it != videoId }, mode + 1, if (spareBandwidth()) mode else 0) { plan ->
            if (foreground && shortMode && spareBandwidth() && onWifi == wifi()) {
                // The warm option must match the option used in resolve, including the original audio track.
                val option = QualitySelector.choose(plan.options, height, preferAdaptive = false)
                if (option != null) {
                    val original = plan.audioTracks.firstOrNull { it.original }
                    val actual = if (original != null && option.kind == SourceKind.MERGED) PlaybackOption(option.id, option.height, option.kind, option.videoUrl, original.url) else option
                    controller.warmShort(actual)
                }
            }
        }
    }

    fun clearPrefetch() { prefetch.clear() }

    fun leaveShorts() { if (shortMode) close() else prefetch.clear() }

    private fun startVideo(id: String, short: io.github.zzeehhqo59.yt.core.model.VideoSummary?,
                           offline: io.github.zzeehhqo59.yt.core.model.PlaybackPlan? = null, restore: Boolean = short == null,
                           keepAudioMode: Boolean = false, knownShort: Boolean = false) {
        history.save(mutable.value.video)
        resetTracking()
        health = PlaybackHealth()
        // Stop old media before switching the history identity or collecting new visit evidence.
        load?.cancel()
        controller.stop()
        history.reset()
        shortVisit.reset()
        shortMode = short != null
        player.repeatMode = if (shortMode) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        videoId = id
        knownShortForVideo = knownShort || short?.isShort == true || offline?.video?.isShort == true
        manualQuality = false
        speedEditedForVideo = false
        resumeAfterConfiguration = false
        offlinePlan = offline
        audioMode = offline?.options?.firstOrNull()?.id == "offline-audio" || (keepAudioMode && audioMode && short == null)
        directAudio = emptyList()
        playQueue.played(id)
        preferredAudioLanguage = null
        manualAudioId = null
        options = emptyList()
        audioTracks = emptyList()
        captions = emptyList()
        mutable.value = WatchState(activeId = id, video = short, speed = mutableAdvanced.value.defaultSpeed,
            preferredHeight = preferredHeight, qualitySaveFailed = mutable.value.qualitySaveFailed, captionAppearance = mutable.value.captionAppearance)
        refreshed = false
        adaptiveFallback = false
        resolve(0, play = true, refresh = false, restore = restore)
    }

    /** Closing is different from minimizing: cancel resolution, checkpoint and release media items. */
    fun close() {
        resetTracking()
        history.save(mutable.value.video)
        history.reset()
        shortMode = false
        shortVisit.reset()
        prefetch.clear()
        player.repeatMode = Player.REPEAT_MODE_OFF
        videoId = null
        knownShortForVideo = false
        resumeAfterConfiguration = false
        offlinePlan = null
        clearQueue()
        audioMode = false
        directAudio = emptyList()
        load?.cancel()
        load = null
        options = emptyList()
        audioTracks = emptyList()
        captions = emptyList()
        pendingPlay = false
        resumePosition = 0L
        refreshed = false
        adaptiveFallback = false
        mutable.value = WatchState(speed = mutable.value.speed, preferredHeight = preferredHeight,
            qualitySaveFailed = mutable.value.qualitySaveFailed, captionAppearance = mutable.value.captionAppearance)
        controller.stop()
    }

    fun togglePlayback() {
        if (!mayPlay() || videoId == null) return
        if (mutable.value.phase == WatchPhase.FAILED) { retry(); return }
        if (mutable.value.phase == WatchPhase.RESOLVING) return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekToDefaultPosition()
            player.play()
        } else if (player.playWhenReady) player.pause() else player.play()
    }

    fun setForeground(active: Boolean, changingConfiguration: Boolean = false) {
        foreground = active
        if (!active) {
            prefetch.clear()
            history.save(mutable.value.video)
            if (!mayPlay()) {
                val resolving = mutable.value.phase == WatchPhase.RESOLVING
                resumeAfterConfiguration = changingConfiguration && (if (resolving) pendingPlay else player.playWhenReady)
                pendingPlay = resumeAfterConfiguration
                controller.pause()
            }
        } else if (resumeAfterConfiguration) {
            resumeAfterConfiguration = false
            if (mutable.value.phase in setOf(WatchPhase.PREPARING, WatchPhase.READY)) player.play()
        }
        controller.setVideoEnabled(videoEnabled())
    }

    fun retry() {
        prefetch.clear()
        if (mutable.value.phase == WatchPhase.RESOLVING) return
        refreshed = false
        adaptiveFallback = false
        resolve(resumePosition, play = true, refresh = true)
    }

    fun selectQuality(height: Int?) {
        if (audioMode || offlinePlan != null || (height != null && height !in 1..8640)) return
        if (!qualityLoaded || mutable.value.phase == WatchPhase.RESOLVING || options.isEmpty()) return
        resetTracking()
        if (player.isPlaying) health.playing()
        manualQuality = height != null
        if (manualQuality) { preferredHeight = height; qualityPolicy = height ?: 0; mutable.update { it.copy(preferredHeight = height) } }
        else applyNetworkQuality()
        adaptiveFallback = false
        val option = QualitySelector.choose(playableOptions(), preferredHeight, preferAdaptive = !shortMode && !manualQuality && qualityPolicy <= 0) ?: return
        val previous = options.firstOrNull { it.id == mutable.value.selectedId }
        if (previous?.id == option.id && mutable.value.error == null) {
            // Keep the existing decoder, position, buffer, audio and caption overrides.
            if (QualitySelector.adaptive(option)) controller.updateAdaptiveCap(preferredHeight, manualQuality || qualityPolicy > 0)
            return
        }
        history.save(mutable.value.video)
        val position = if (controller.seekable) controller.position else resumePosition
        val play = player.playWhenReady || mutable.value.phase == WatchPhase.FAILED
        refreshed = false
        prepare(option, position, play)
    }

    private fun tryAdaptiveFallback(position: Long, play: Boolean): Boolean {
        if (audioMode || adaptiveFallback) return false
        val current = options.firstOrNull { it.id == mutable.value.selectedId } ?: return false
        if (!QualitySelector.adaptive(current)) return false
        val fallback = QualitySelector.choose(playableOptions(), preferredHeight, allowAdaptive = false)
            ?: options.firstOrNull { QualitySelector.adaptive(it) && it.id != current.id }
            ?: return false
        adaptiveFallback = true
        diagnostics.report(ErrorCode.PLAYBACK, Operation.PLAY)
        prepare(fallback, position, play)
        return true
    }

    private fun playableOptions(): List<PlaybackOption> =
        QualitySelector.forAudio(options, mutable.value.selectedAudioId != null, manualAudioId != null)

    private fun restartTracks(option: PlaybackOption) {
        history.save(mutable.value.video)
        val position = if (controller.seekable) controller.position else resumePosition
        val play = player.playWhenReady
        refreshed = false
        adaptiveFallback = false
        prepare(option, position, play)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun selectAudio(id: String?) {
        if (!languageLoaded || mutable.value.phase != WatchPhase.READY || options.isEmpty()) return
        val current = options.firstOrNull { it.id == mutable.value.selectedId }
        if (!audioMode && current != null && QualitySelector.adaptive(current) && (id == null || id.startsWith("native:"))) {
            val choice = if (id == null) nativeAudioChoices(player).firstOrNull { it.original }
                else nativeAudioChoices(player).firstOrNull { it.id == id }
            if (id != null && choice == null) return
            chooseNativeAudio(player, choice)
            manualAudioId = id
            preferredAudioLanguage = choice?.language
            mutable.update { it.copy(selectedAudioId = null, languageSaveFailed = false) }
            return
        }
        val available = if (audioMode) directAudio else audioTracks
        val track = if (id == null) available.firstOrNull { it.original } else available.firstOrNull { it.id == id }
        if (id != null && track == null) return
        if (mutable.value.selectedAudioId == track?.id && manualAudioId == id) return
        val choices = if (audioMode || track == null) options else options.filter { it.kind == SourceKind.MERGED }
        val option = QualitySelector.choose(choices, mutable.value.preferredHeight ?: mutable.value.actualHeight) ?: return
        manualAudioId = id
        preferredAudioLanguage = track?.language
        mutable.update { it.copy(selectedAudioId = track?.id, languageSaveFailed = false) }
        restartTracks(option)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun selectCaption(id: String?) {
        if (audioMode || !languageLoaded || mutable.value.phase != WatchPhase.READY || options.isEmpty()) return
        if (captions.isEmpty() && (id == null || id.startsWith("native-cc:"))) {
            val choice = nativeCaptionChoices(player).firstOrNull { it.id == id }
            if (id != null && choice == null) return
            chooseNativeCaption(player, choice)
            preferredCaptionLanguage = choice?.language
            captionsEnabledForVideo = choice != null
            mutable.update { it.copy(selectedCaptionId = null, languageSaveFailed = false) }
            languageWrites.trySend(null to preferredCaptionLanguage)
            return
        }
        val track = captions.firstOrNull { it.id == id }
        if (id != null && track == null) return
        if (mutable.value.selectedCaptionId == id && captionsEnabledForVideo == (track != null)) return
        val option = options.firstOrNull { it.id == mutable.value.selectedId }
            ?: QualitySelector.choose(playableOptions(), preferredHeight) ?: return
        preferredCaptionLanguage = track?.language
        captionsEnabledForVideo = track != null
        mutable.update { it.copy(selectedCaptionId = id, languageSaveFailed = false) }
        languageWrites.trySend(null to preferredCaptionLanguage)
        restartTracks(option)
    }

    fun selectSeekSeconds(seconds: Int) {
        if (seconds !in PlaybackPreferences.SEEK_INTERVALS) return
        seekEdited = true
        seekInterval.value = seconds
        seekWrites.trySend(seconds)
    }

    fun selectCaptionDefaults(value: CaptionDefaults) {
        if (value.language?.matches(Regex("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*")) == false) return
        captionDefaultsEdited = true
        mutableCaptionDefaults.value = value
        captionDefaultWrites.trySend(value)
    }

    fun selectCaptionAppearance(value: CaptionAppearance) {
        if (value.size !in 75..175 || value.color !in listOf(-1, -256, -16711681) || value.background !in 0..100 || value.opacity !in 0..100) return
        appearanceEdited = true
        mutable.update { it.copy(captionAppearance = value, languageSaveFailed = false) }
        appearanceWrites.trySend(value)
    }

    fun selectSpeed(speed: Float) {
        if (speed !in PlaybackPreferences.PLAYBACK_SPEEDS) return
        speedEditedForVideo = true
        mutable.update { it.copy(speed = speed) }
        controller.setSpeed(speed)
    }

    private fun resolve(position: Long, play: Boolean, refresh: Boolean, restore: Boolean = false) {
        val id = videoId ?: return
        resetTracking()
        val operation = if (refresh) Operation.REFRESH_STREAM else Operation.RESOLVE_STREAM
        load?.cancel()
        pendingPlay = play
        resumePosition = position
        mutable.update { it.copy(phase = WatchPhase.RESOLVING, error = null, playing = false) }
        if (!shortMode || refresh) controller.stop()
        load = viewModelScope.launch {
            try {
                loadAdvanced()
                loadQuality()
                applyNetworkQuality()
                if (!languageLoaded) {
                    initialLanguages.await()
                    val defaults = initialCaptionDefaults.await()
                    if (!captionDefaultsEdited) mutableCaptionDefaults.value = defaults
                    languageLoaded = true
                }
                if (!refresh) {
                    val defaults = mutableCaptionDefaults.value
                    captionsEnabledForVideo = defaults.enabled
                    preferredCaptionLanguage = defaults.language.takeIf { defaults.enabled }
                }
                val startPosition = if (restore && mutableAdvanced.value.resumePlayback) withTimeoutOrNull(1_500) { library.resumePosition(id) } ?: 0L else position
                val startedAt = android.os.SystemClock.elapsedRealtime()
                val plan = offlinePlan ?: (if (!refresh) prefetch.take(id) else null) ?: extractor.playback(id)
                coroutineContext.ensureActive()
                if (videoId != id) return@launch
                diagnostics.observe(operation, android.os.SystemClock.elapsedRealtime() - startedAt, plan.options.size)
                options = plan.options
                directAudio = plan.audioTracks
                val audioAvailable = !shortMode && PlaybackPolicy.audioAvailable(options, directAudio)
                val missingAudio = audioMode && !audioAvailable && offlinePlan?.options?.firstOrNull()?.id != "offline-audio"
                if (missingAudio) { audioMode = false; pendingPlay = false }
                audioTracks = plan.audioTracks.takeIf { options.any { option -> option.kind == SourceKind.MERGED } }.orEmpty()
                captions = plan.captions
                val availableAudio = if (audioMode) directAudio else audioTracks
                val selectedAudio = availableAudio.firstOrNull { refresh && it.id == manualAudioId }
                    ?: availableAudio.firstOrNull { refresh && manualAudioId?.startsWith("native:") == true &&
                        preferredAudioLanguage != null && it.language == preferredAudioLanguage }
                    ?: availableAudio.firstOrNull { manualAudioId == null && it.original }
                    ?: availableAudio.firstOrNull().takeIf { audioMode }
                if (selectedAudio != null && manualAudioId != null) manualAudioId = selectedAudio.id
                if (manualAudioId == null || selectedAudio != null) preferredAudioLanguage = selectedAudio?.language
                val preferred = preferredCaptionLanguage
                val orderedCaptions = captions.sortedBy { it.automatic }
                val selectedCaption = if (!captionsEnabledForVideo) null else
                    captions.firstOrNull { refresh && it.id == mutable.value.selectedCaptionId }
                        ?: orderedCaptions.firstOrNull { preferred != null && it.language.equals(preferred, true) }
                        ?: orderedCaptions.firstOrNull { preferred != null && it.language.substringBefore('-').equals(preferred.substringBefore('-'), true) }
                        ?: orderedCaptions.firstOrNull().takeIf { preferred == null }
                mutable.update { it.copy(video = plan.video.copy(isShort = shortMode || knownShortForVideo || plan.video.isShort), related = plan.related,
                    choices = options.map { option -> QualityChoice(option.id, option.height, option.kind) },
                    audioChoices = availableAudio.map { LanguageChoice(it.id, it.label, original = it.original) },
                    audioOnly = audioMode, audioOnlyAvailable = audioAvailable, audioOnlyUnavailable = missingAudio,
                    captionChoices = captions.map { LanguageChoice(it.id, it.label, automatic = it.automatic) },
                    selectedAudioId = selectedAudio?.id, selectedCaptionId = selectedCaption?.id, description = plan.description) }
                val chosen = offlinePlan?.options?.firstOrNull() ?: QualitySelector.choose(playableOptions(), preferredHeight, allowAdaptive = !adaptiveFallback, preferAdaptive = !shortMode && !manualQuality && qualityPolicy <= 0)
                    ?: QualitySelector.choose(playableOptions(), preferredHeight)
                if (chosen == null) {
                    fail(WatchFailure.NO_STREAM, ErrorCode.NO_PLAYABLE_STREAM, operation)
                } else prepare(chosen, startPosition, pendingPlay)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                coroutineContext.ensureActive()
                if (videoId != id) return@launch
                val kind = (failure as? ExtractionFailure)?.kind
                when (kind) {
                    FailureKind.NETWORK -> fail(WatchFailure.NETWORK, ErrorCode.NETWORK, operation)
                    FailureKind.RATE_LIMITED -> fail(WatchFailure.LIMITED, ErrorCode.RATE_LIMITED, operation)
                    else -> fail(WatchFailure.EXTRACTOR, ErrorCode.EXTRACTION, operation, accessRestriction(failure))
                }
            }
        }
    }

    private fun prepare(option: PlaybackOption, position: Long, play: Boolean) {
        resetTracking()
        prepareStartedAt = SystemClock.elapsedRealtime()
        pendingPlay = play
        resumePosition = position
        mutable.update { it.copy(phase = WatchPhase.PREPARING, selectedId = option.id, actualHeight = null, error = null, playing = false) }
        try {
            val audio = (if (audioMode) directAudio else audioTracks).firstOrNull { it.id == mutable.value.selectedAudioId }
            val actual = if (audioMode) PlaybackPolicy.audioSource(option, options, directAudio, mutable.value.selectedAudioId)
                ?: run { fail(WatchFailure.NO_STREAM, ErrorCode.NO_PLAYABLE_STREAM, Operation.PLAY); return }
                else if (audio != null && option.kind == SourceKind.MERGED)
                PlaybackOption(option.id, option.height, option.kind, option.videoUrl, audio.url) else option
            val caption = captions.firstOrNull { it.id == mutable.value.selectedCaptionId }
            controller.prepare(actual, position, mayPlay() && play, mutable.value.speed, preferredHeight, caption.takeUnless { audioMode },
                preferredAudioLanguage, preferredCaptionLanguage, captionsEnabledForVideo && !audioMode,
                summary = mutable.value.video, videoEnabled = videoEnabled(), shortCache = shortMode,
                adaptiveCap = !manualQuality && qualityPolicy <= 0)
        } catch (failure: Exception) {
            if (!tryAdaptiveFallback(position, play)) fail(WatchFailure.PLAYBACK, ErrorCode.PLAYBACK, Operation.PLAY)
        }
    }

    private fun fail(kind: WatchFailure, code: ErrorCode, operation: Operation, restriction: AccessRestriction? = null) {
        if (shortMode) shortVisit.invalidate()
        val event = diagnostics.report(code, operation)
        controller.pause()
        mutable.update { it.copy(phase = WatchPhase.FAILED, playing = false, error = WatchError(kind, code.id, event.traceId, restriction)) }
    }

    override fun onCleared() {
        history.save(mutable.value.video)
        released = true
        prefetch.clear()
        load?.cancel()
        qualityWrites.close()
        seekWrites.close()
        languageWrites.close()
        appearanceWrites.close()
        advancedWrites.close()
        resetTracking()
        controller.removeAnalyticsListener(analytics)
        player.removeListener(listener)
        controller.release()
        super.onCleared()
    }
}
