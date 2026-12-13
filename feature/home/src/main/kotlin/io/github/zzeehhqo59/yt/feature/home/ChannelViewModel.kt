package io.github.zzeehhqo59.yt.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.core.model.ChannelPlaylist
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.ChannelProvider
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChannelHeaderState(
    val channel: ChannelSummary? = null, val loading: Boolean = false, val error: String? = null,
    val url: String? = null, val tab: String = "home",
    val shelves: Map<String, List<VideoSummary>> = emptyMap(), val homeLoading: Boolean = false,
    val homeFailed: Boolean = false,
    val playlists: List<ChannelPlaylist> = emptyList(), val playlistNext: String? = null,
    val playlistLoading: Boolean = false, val playlistError: Boolean = false,
    val playlistLoaded: Boolean = false, val selectedPlaylist: ChannelPlaylist? = null
)

class ChannelViewModel(private val provider: ChannelProvider, private val diagnostics: DiagnosticStore) : ViewModel() {
    private val controller = FeedController(viewModelScope, diagnostics, Operation.CHANNEL_UPLOADS) { key, token ->
        if (key.startsWith("playlist|")) provider.playlistVideos(key.substringAfter('|'), token)
        else provider.content(key.substringAfter('|'), key.substringBefore('|'), token)
    }
    val feed = controller.state
    private val mutable = MutableStateFlow(ChannelHeaderState())
    val header = mutable.asStateFlow()
    private var url: String? = null
    private var job: Job? = null
    private var homeJob: Job? = null
    private var playlistJob: Job? = null

    fun open(value: String) {
        if (url == value) return
        url = value
        reload()
    }

    fun reload() {
        val target = url ?: return
        job?.cancel()
        homeJob?.cancel()
        playlistJob?.cancel()
        controller.clear()
        mutable.value = ChannelHeaderState(loading = true, url = target)
        job = viewModelScope.launch {
            try {
                val info = provider.channel(target)
                ensureActive()
                if (url != target) return@launch
                mutable.value = ChannelHeaderState(channel = info, url = target)
                loadHome()
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                ensureActive()
                if (url != target) return@launch
                val code = errorCode(error)
                val event = diagnostics.report(code, Operation.CHANNEL_DETAILS)
                mutable.value = ChannelHeaderState(error = code.id + " · " + event.traceId.take(8), url = target)
            }
        }
    }

    private fun errorCode(error: Exception) = when ((error as? ExtractionFailure)?.kind) {
        FailureKind.NETWORK -> ErrorCode.NETWORK
        FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
        FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
        else -> ErrorCode.EXTRACTION
    }

    private fun loadHome(force: Boolean = false) {
        val info = mutable.value.channel ?: return
        val target = url
        if (homeJob?.isActive == true && !force) return
        val sections = listOf("videos", "shorts", "livestreams").filter { it in info.availableTabs }
        if (!force && sections.all { it in mutable.value.shelves }) {
            if ("playlists" in info.availableTabs && !mutable.value.playlistLoaded) loadPlaylists()
            return
        }
        homeJob?.cancel()
        mutable.update { it.copy(homeLoading = true, homeFailed = false) }
        homeJob = viewModelScope.launch {
            try {
                for (tab in sections) {
                    if (!force && tab in mutable.value.shelves) continue
                    try {
                        val page = provider.content(info.id, tab)
                        ensureActive()
                        if (url != target) return@launch
                        mutable.update { state -> state.copy(shelves = state.shelves +
                            (tab to page.items.distinctBy { it.id }.take(10))) }
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (error: Exception) {
                        ensureActive()
                        if (url != target) return@launch
                        val code = errorCode(error)
                        diagnostics.report(code, Operation.CHANNEL_UPLOADS)
                        mutable.update { it.copy(homeFailed = true) }
                        if (code == ErrorCode.NETWORK || code == ErrorCode.RATE_LIMITED) break
                    }
                }
            } finally {
                if (url == target && kotlinx.coroutines.currentCoroutineContext().isActive)
                    mutable.update { it.copy(homeLoading = false) }
            }
            if ("playlists" in info.availableTabs && (force || !mutable.value.playlistLoaded)) loadPlaylists(refresh = force)
        }
    }

    fun selectTab(tab: String) {
        val info = mutable.value.channel ?: return
        if (tab != "home" && tab !in info.availableTabs) return
        if (mutable.value.tab == tab && mutable.value.selectedPlaylist == null) return
        mutable.update { it.copy(tab = tab, selectedPlaylist = null) }
        when (tab) {
            "home" -> { controller.clear(); loadHome() }
            "playlists" -> { controller.clear(); loadPlaylists() }
            else -> controller.open(tab + "|" + info.id)
        }
    }

    fun openPlaylist(playlist: ChannelPlaylist) {
        if (playlist !in mutable.value.playlists) return
        mutable.update { it.copy(tab = "playlists", selectedPlaylist = playlist) }
        controller.open("playlist|" + playlist.url)
    }

    fun closePlaylist() {
        controller.clear()
        mutable.update { it.copy(selectedPlaylist = null) }
    }

    private fun loadPlaylists(refresh: Boolean = false, more: Boolean = false) {
        val before = mutable.value
        val info = before.channel ?: return
        if ("playlists" !in info.availableTabs) return
        if (playlistJob?.isActive == true && !refresh) return
        if (!refresh && !more && before.playlistLoaded && !before.playlistError) return
        val token = if (more) before.playlistNext ?: return else null
        val target = url
        playlistJob?.cancel()
        mutable.update { it.copy(playlistLoading = true, playlistError = false) }
        playlistJob = viewModelScope.launch {
            try {
                val result = provider.playlists(info.id, token)
                ensureActive()
                if (url != target) return@launch
                val rows = ((if (more) before.playlists else emptyList()) + result.items).distinctBy { it.id }.take(200)
                mutable.update { it.copy(playlists = rows, playlistLoaded = true, playlistLoading = false,
                    playlistNext = result.continuation?.takeIf { it != token && rows.size < 200 }) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                ensureActive()
                if (url != target) return@launch
                diagnostics.report(errorCode(error), Operation.CHANNEL_UPLOADS)
                mutable.update { it.copy(playlistLoading = false, playlistError = true) }
            }
        }
    }

    fun trimMemory() = controller.trimMemory()
    fun refresh() {
        val state = mutable.value
        when {
            state.tab == "home" -> loadHome(force = true)
            state.tab == "playlists" && state.selectedPlaylist == null -> loadPlaylists(refresh = true)
            else -> controller.refresh()
        }
    }
    fun more() {
        val state = mutable.value
        if (state.tab == "playlists" && state.selectedPlaylist == null) loadPlaylists(more = true)
        else controller.more()
    }
    fun retry() {
        val state = mutable.value
        when {
            state.tab == "home" -> loadHome(force = true)
            state.tab == "playlists" && state.selectedPlaylist == null -> loadPlaylists(refresh = true)
            else -> controller.retry()
        }
    }
}
