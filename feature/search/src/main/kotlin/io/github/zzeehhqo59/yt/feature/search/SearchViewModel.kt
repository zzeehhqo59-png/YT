package io.github.zzeehhqo59.yt.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SearchViewModel(private val repository: SearchRepository, private val diagnostics: DiagnosticStore,
                      private val onSearch: (String) -> Unit = {}) : ViewModel() {
    private val mutable = MutableStateFlow(SearchUiState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var suggestionJob: Job? = null
    private var suggestionCooldown = 0L

    fun trimMemory() { repository.trimMemory() }

    fun resetSession() {
        job?.cancel()
        suggestionJob?.cancel()
        mutable.value = SearchUiState()
    }

    fun editQuery(value: String) {
        val input = value.take(300)
        suggestionJob?.cancel()
        mutable.update { it.copy(input = input, suggestions = emptyList()) }
        val query = input.trim()
        if (query.isEmpty() || query == mutable.value.submitted ||
            android.os.SystemClock.elapsedRealtime() < suggestionCooldown) return
        suggestionJob = viewModelScope.launch {
            delay(350)
            try {
                val values = repository.suggestions(query)
                ensureActive()
                if (mutable.value.input == input && mutable.value.submitted != query) {
                    mutable.update { it.copy(suggestions = values.filter { text -> text.isNotBlank() }.distinct().take(10)) }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if ((failure as? ExtractionFailure)?.kind == FailureKind.RATE_LIMITED)
                    suggestionCooldown = android.os.SystemClock.elapsedRealtime() + 60_000
            }
        }
    }

    fun submit() {
        val query = mutable.value.input.trim()
        if (query.isEmpty()) return
        suggestionJob?.cancel()
        mutable.update { it.copy(input = query, suggestions = emptyList()) }
        onSearch(query)
        start(query, null, refresh = false)
    }

    fun loadMore() {
        val current = mutable.value
        if (current.loading || current.loadingMore || current.next == null) return
        start(current.submitted, current.next, refresh = false)
    }

    fun retry() {
        val current = mutable.value
        if (current.loading || current.loadingMore || current.submitted.isEmpty()) return
        if (current.error?.loadingMore == true && current.error.kind != FailureKind.EXPIRED_PAGE && current.next != null) {
            start(current.submitted, current.next, refresh = true)
        } else start(current.submitted, null, refresh = true)
    }

    private fun start(query: String, token: String?, refresh: Boolean) {
        job?.cancel()
        val more = token != null
        mutable.update {
            if (more) it.copy(loadingMore = true, error = null)
            else it.copy(submitted = query, items = emptyList(), next = null, loading = true, loadingMore = false, error = null)
        }
        job = viewModelScope.launch {
            try {
                val result = repository.search(query, token, refresh)
                ensureActive()
                mutable.update {
                    it.copy(items = if (more) (it.items + result.items).distinctBy { video -> video.id } else result.items,
                        next = result.continuation, loading = false, loadingMore = false, error = null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ensureActive()
                val kind = (failure as? ExtractionFailure)?.kind ?: FailureKind.PROVIDER
                val code = when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                    FailureKind.PROVIDER -> ErrorCode.EXTRACTION
                }
                val event = diagnostics.report(code, if (more) Operation.SEARCH_MORE else Operation.SEARCH)
                mutable.update { it.copy(loading = false, loadingMore = false, error = SearchError(kind, code.id, event.traceId, more)) }
            }
        }
    }
}
