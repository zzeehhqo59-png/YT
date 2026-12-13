package io.github.zzeehhqo59.yt.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.ChannelProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ChannelHeaderState(val channel: ChannelSummary? = null, val loading: Boolean = false, val error: String? = null, val url: String? = null, val tab: String = "home")

class ChannelViewModel(private val provider: ChannelProvider, private val diagnostics: DiagnosticStore) : ViewModel() {
    private val controller = FeedController(viewModelScope, diagnostics, Operation.CHANNEL_UPLOADS) { key, token ->
        provider.content(key.substringAfter('|'), key.substringBefore('|'), token)
    }
    val feed = controller.state
    private val mutable = MutableStateFlow(ChannelHeaderState())
    val header = mutable.asStateFlow()
    private var url: String? = null
    private var job: Job? = null

    fun open(value: String) {
        if (url == value) return
        url = value
        reload()
    }
    fun reload() {
        val target = url ?: return
        job?.cancel()
        controller.clear()
        mutable.value = ChannelHeaderState(loading = true, url = target)
        job = viewModelScope.launch {
            try {
                val info = provider.channel(target)
                ensureActive()
                if (url != target) return@launch
                mutable.value = ChannelHeaderState(channel = info, url = target)
                loadTab(info, "home")
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                ensureActive()
                if (url != target) return@launch
                val kind = (error as? io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure)?.kind
                val code = when (kind) {
                    io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind.NETWORK -> ErrorCode.NETWORK
                    io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    else -> ErrorCode.EXTRACTION
                }
                val event = diagnostics.report(code, Operation.CHANNEL_DETAILS)
                mutable.value = ChannelHeaderState(error = event.code.id + " · " + event.traceId.take(8), url = target)
            }
        }
    }
    fun selectTab(tab: String) {
        val info = mutable.value.channel ?: return
        if (tab != "home" && tab !in info.availableTabs) return
        if (mutable.value.tab == tab) return
        mutable.value = mutable.value.copy(tab = tab)
        loadTab(info, tab)
    }
    private fun loadTab(info: ChannelSummary, tab: String) {
        val source = if (tab == "home") listOf("videos", "shorts", "livestreams").firstOrNull { it in info.availableTabs } else tab
        if (source == null) controller.clear() else controller.open(source + "|" + info.id)
    }
    fun trimMemory() = controller.trimMemory()
    fun refresh() = controller.refresh()
    fun more() = controller.more()
    fun retry() = controller.retry()
}
