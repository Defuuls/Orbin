package com.orbin.presentation.thread

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.filter.ContentPolicy
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * One thread: nested replies, swipes, the jump button, new replies, and quotes.
 * Media leaves through [ThreadEffect.OpenViewer] so the host opens the existing viewer.
 */
class ThreadViewModel(
    sites: ProviderRegistry,
    private val key: ThreadKey,
    title: String,
    private val ports: ThreadReaderPorts,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ScreenViewModel<ThreadContent, ThreadIntent>(sites) {
    private val states = MutableStateFlow<ScreenState<ThreadContent>>(ScreenState.Loading)
    private var hold = ThreadHold(key = key, requestedTitle = title, memory = ThreadMemory(key))
    private var loadJob: Job? = null
    private var historyWritten = false

    override val state: StateFlow<ScreenState<ThreadContent>> = states.asStateFlow()

    init {
        viewModelScope.launch {
            hold = hold.copy(memory = ports.memory.get(key))
            launch { ports.memory.observe(key).collect { incoming -> applyMemory(incoming) } }
            launch { ports.bookmarks.observeBookmark(key).collect { incoming -> applyBookmark(incoming) } }
            launch { ports.settings.collect { incoming -> applySettings(incoming) } }
            load(force = false)
        }
    }

    override fun onIntent(intent: ThreadIntent) {
        val step = reduce(hold, intent, clock())
        hold = step.hold
        publish()
        perform(step.work)
    }

    private fun perform(work: ThreadWork) {
        when (work) {
            ThreadWork.None -> Unit
            ThreadWork.Reload -> load(force = true)
            is ThreadWork.WriteMemory ->
                viewModelScope.launch { ports.memory.update(key) { work.value.copy(key = key) } }
            is ThreadWork.WriteBookmark ->
                viewModelScope.launch { writeBookmark(work) }
        }
    }

    private suspend fun writeBookmark(work: ThreadWork.WriteBookmark) {
        if (work.remove) {
            ports.bookmarks.removeBookmark(key)
        } else {
            work.bookmark?.let { ports.bookmarks.addBookmark(it) }
        }
    }

    private fun load(force: Boolean) {
        loadJob?.cancel()
        loadJob =
            viewModelScope.launch {
                ports.threads.observeThread(key, forceRefresh = force).collect { result ->
                    when (result) {
                        is OrbinResult.Success -> accept(result.data, fromSaved = false)
                        is OrbinResult.Failure -> acceptFailure(result.error)
                    }
                }
            }
    }

    private suspend fun accept(
        thread: Thread,
        fromSaved: Boolean,
    ) {
        val visible = ContentPolicy.visibleThread(thread)
        if (visible == null) {
            hold = hold.copy(thread = null, loading = false, fromSaved = false, failed = blocked())
            publish()
            return
        }
        hold =
            hold.copy(
                thread = visible,
                fromSaved = fromSaved,
                loading = false,
                failed = null,
                webUrl = ports.threads.threadWebUrl(key),
            )
        restoreAnchor()
        publish()
        rememberPosts(visible)
        if (!fromSaved) {
            ports.savedThreads.cacheLastLoaded(thread)
            recordHistory(visible)
        }
    }

    private suspend fun acceptFailure(error: DataError) {
        if (hold.thread != null) {
            hold = hold.copy(loading = false, refreshError = error.toUiError())
            publish()
            return
        }
        val saved = ports.savedThreads.load(key)
        if (saved != null) {
            accept(saved, fromSaved = true)
        } else {
            hold = hold.copy(loading = false, failed = error.toUiError())
            publish()
        }
    }

    private suspend fun rememberPosts(thread: Thread) {
        val ids = thread.allPosts.mapTo(mutableSetOf()) { it.id.value }
        ports.memory.update(key) { current ->
            current.copy(
                knownPostIds = ids,
                seenPostIds = (current.seenPostIds intersect ids) + thread.originalPost.id.value,
            )
        }
    }

    private suspend fun recordHistory(thread: Thread) {
        if (historyWritten || !hold.settings.saveBrowsingHistory) return
        historyWritten = true
        ports.history.record(
            HistoryEntry(
                key = key,
                title = hold.requestedTitle.ifBlank { thread.subject ?: "/${key.board.value}/" },
                thumbnailUrl =
                    thread.originalPost.attachments
                        .firstOrNull()
                        ?.thumbnailUrl,
                lastVisitedMillis = clock(),
                lastReadPostId = thread.originalPost.id,
            ),
        )
    }

    private fun restoreAnchor() {
        if (hold.anchorRestored) return
        val anchor = hold.memory.anchorPostId
        val present = anchor != null && hold.thread?.allPosts?.any { it.id.value == anchor } == true
        val highlight = if (hold.settings.autoScrollToLastSeen && present) anchor else hold.highlight
        hold = hold.copy(highlight = highlight, anchorRestored = true)
    }

    private fun applyMemory(memory: ThreadMemory) {
        if (memory == hold.memory) return
        hold = hold.copy(memory = memory)
        publish()
    }

    private fun applyBookmark(bookmark: com.orbin.core.model.Bookmark?) {
        if (bookmark == hold.bookmark) return
        hold = hold.copy(bookmark = bookmark)
        publish()
    }

    private fun applySettings(settings: com.orbin.core.model.AppSettings) {
        if (settings == hold.settings) return
        hold = hold.copy(settings = settings)
        publish()
    }

    private fun publish() {
        states.value = screenOf(hold)
    }

    private fun blocked(): UiError = UiError(MessageKey.ERROR_BLOCKED_TITLE, MessageKey.ERROR_BLOCKED_DETAIL)
}

internal fun screenOf(hold: ThreadHold): ScreenState<ThreadContent> {
    val thread = hold.thread
    val failed = hold.failed
    return if (thread != null) {
        ScreenState.Content(projectThread(hold), refreshing = hold.loading)
    } else if (hold.loading) {
        ScreenState.Loading
    } else if (failed != null) {
        ScreenState.Failed(failed)
    } else {
        ScreenState.Empty(MessageKey.EMPTY_THREAD)
    }
}
