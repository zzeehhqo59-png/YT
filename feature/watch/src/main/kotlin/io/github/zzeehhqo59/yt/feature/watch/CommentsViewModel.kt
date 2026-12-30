package io.github.zzeehhqo59.yt.feature.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.VideoComment
import io.github.zzeehhqo59.yt.engine.extractor_api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CommentsUiState(
    val videoId: String? = null,
    val parent: VideoComment? = null,
    val items: List<VideoComment> = emptyList(),
    val next: String? = null,
    val loading: Boolean = false,
    val disabled: Boolean = false,
    val error: String? = null
)

/** Share at most one root page with the inline preview, never persist comments or page tokens. */
class CommentsViewModel(private val provider: CommentsProvider, private val diagnostics: DiagnosticStore) : ViewModel() {
    private val mutable = MutableStateFlow(CommentsUiState())
    val state = mutable.asStateFlow()
    private var root: CommentsUiState? = null
    private var job: Job? = null
    private var failedToken: String? = null
    private var expired = false

    private var previewOnly = false
    private val mutablePreview = MutableStateFlow<CommentsUiState?>(null)
    val preview = mutablePreview.asStateFlow()

    fun previewIfIdle(videoId: String) {
        if (mutable.value.videoId != null || mutablePreview.value?.videoId == videoId) return
        previewOnly = true
        mutable.value = CommentsUiState(videoId = videoId)
        load(null)
    }

    fun cancelPreview() {
        if (previewOnly) close()
    }

    fun open(videoId: String) {
        if (previewOnly && mutable.value.videoId == videoId && mutable.value.error == null) {
            previewOnly = false
            return
        }
        close()
        mutablePreview.value?.takeIf { it.videoId == videoId }?.let {
            mutable.value = it
            return
        }
        mutable.value = CommentsUiState(videoId = videoId)
        load(null)
    }

    fun replies(comment: VideoComment) {
        val current = mutable.value
        if (current.parent != null || comment.replies == null || current.videoId == null) return
        job?.cancel()
        root = current.copy(loading = false)
        mutable.value = CommentsUiState(videoId = current.videoId, parent = comment)
        load(comment.replies)
    }

    fun back() {
        val previous = root ?: return
        job?.cancel()
        root = null
        failedToken = null
        expired = false
        mutable.value = previous
    }

    fun more() {
        if (mutable.value.loading || mutable.value.error != null) return
        mutable.value.next?.let(::load)
    }

    fun retry() {
        if (mutable.value.loading) return
        if (expired) {
            val videoId = mutable.value.videoId ?: return
            mutablePreview.value = null
            open(videoId)
        } else load(failedToken)
    }

    fun close() {
        previewOnly = false
        job?.cancel()
        job = null
        root = null
        failedToken = null
        expired = false
        mutable.value = CommentsUiState()
    }

    private fun load(token: String?) {
        val before = mutable.value
        val videoId = before.videoId ?: return
        job?.cancel()
        mutable.value = before.copy(loading = true, error = null)
        job = viewModelScope.launch {
            try {
                val page = provider.comments(videoId, token, before.parent?.id)
                ensureActive()
                val items = (before.items + page.items).distinctBy { it.id }.take(500)
                mutable.value = before.copy(items = items, loading = false, disabled = page.disabled,
                    next = page.continuation?.takeIf { it != token && items.size < 500 }, error = null)
                if (before.parent == null && token == null) mutablePreview.value = mutable.value
                failedToken = null
                expired = false
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                ensureActive()
                val kind = (failure as? ExtractionFailure)?.kind
                val code = when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                    else -> ErrorCode.EXTRACTION
                }
                val event = diagnostics.report(code, Operation.COMMENTS)
                failedToken = token
                expired = kind == FailureKind.EXPIRED_PAGE
                mutable.value = before.copy(loading = false, error = code.id + " · " + event.traceId.take(8))
            }
        }
    }

    companion object {
        fun factory(provider: CommentsProvider, diagnostics: DiagnosticStore) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == CommentsViewModel::class.java)
                return CommentsViewModel(provider, diagnostics) as T
            }
        }
    }
}
