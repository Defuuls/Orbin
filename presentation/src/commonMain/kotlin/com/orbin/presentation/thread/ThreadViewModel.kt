package com.orbin.presentation.thread

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.archive.offersDeletedThreadArchive
import com.orbin.domain.filter.ContentPolicy
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.archive.ArchiveOffer
import com.orbin.presentation.archive.ArchiveViewModel
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.media.RevealedMediaSession
import com.orbin.presentation.nav.viewModelFactory
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * One thread: nested replies, swipes, the jump button, new replies, quotes, the Files layout,
 * and live refresh. One https video can play inline when the host supplies a player.
 * Opening a file still leaves through [ThreadEffect.OpenViewer] so the host opens the existing viewer.
 */
class ThreadViewModel(
    sites: ProviderRegistry,
    private val key: ThreadKey,
    title: String,
    private val ports: ThreadReaderPorts,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val archives: ArchiveAccess? = null,
    private val revealedSession: RevealedMediaSession = RevealedMediaSession(),
) : ScreenViewModel<ThreadContent, ThreadIntent>(sites) {
    private val states = MutableStateFlow<ScreenState<ThreadContent>>(ScreenState.Loading)
    private val archiveModels = ViewModelStore()
    private val offers = MutableStateFlow<ArchiveOffer?>(null)
    private var hold = ThreadHold(key = key, requestedTitle = title, memory = ThreadMemory(key))
    private var loadJob: Job? = null
    private var liveJob: Job? = null
    private var historyWritten = false
    private var savingPage = false
    private var lastFailure: DataError? = null

    override val state: StateFlow<ScreenState<ThreadContent>> = states.asStateFlow()

    /** Set when this thread is gone and an archive may be asked. Null until then, and after a load. */
    val archiveOffer: StateFlow<ArchiveOffer?> = offers.asStateFlow()

    /** Title for the bar above a deleted thread. Blank requests fall back to the board path. */
    val threadTitle: String
        get() = hold.requestedTitle.ifBlank { "/${key.board.value}/" }

    /** Store that keeps the archive model across recomposition. Cleared with this thread. */
    fun archiveStoreOwner(): ViewModelStoreOwner =
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = archiveModels
        }

    /** Factory for the archive model. The caller remembers it and reads the model from [archiveStoreOwner]. */
    fun archiveFactory(offer: ArchiveOffer): ViewModelProvider.Factory {
        val access = checkNotNull(archives) { "Archive lookup is not wired" }
        return viewModelFactory {
            ArchiveViewModel(offer.board, offer.number, access.hostName, access.lookup)
        }
    }

    override fun onCleared() {
        stopLive()
        archiveModels.clear()
    }

    init {
        hold = hold.copy(canSavePage = ports.savePage != null, canAutoCollapse = ports.boards != null)
        viewModelScope.launch {
            hold = hold.copy(memory = ports.memory.get(key))
            launch { ports.memory.observe(key).collect { incoming -> applyMemory(incoming) } }
            launch { ports.bookmarks.observeBookmark(key).collect { incoming -> applyBookmark(incoming) } }
            launch { ports.settings.collect { incoming -> applySettings(incoming) } }
            launch { watchRevealed() }
            launch { watchAutoCollapse() }
            load(force = false)
        }
    }

    /** Keys uncovered in the viewer, including ones that arrive after this screen has loaded. */
    private suspend fun watchRevealed() {
        revealedSession.keys.collect { incoming ->
            val extra = incoming - hold.revealedMedia
            if (extra.isEmpty()) return@collect
            hold = hold.copy(revealedMedia = hold.revealedMedia + extra)
            publish()
        }
    }

    override fun onIntent(intent: ThreadIntent) {
        when (intent) {
            ThreadIntent.Shown -> {
                watchLive()
                return
            }
            ThreadIntent.Hidden -> {
                stopLive()
                return
            }
            else -> Unit
        }
        val before = hold.revealedMedia
        val step = reduce(hold, intent, clock())
        hold = step.hold
        revealedSession.adopt(hold.revealedMedia - before)
        publish()
        perform(step.work)
    }

    /** Polls on the saved interval while this screen is shown. A second call does not start another loop. */
    private fun watchLive() {
        if (liveJob?.isActive == true) return
        liveJob =
            viewModelScope.launch {
                while (hold.loading && hold.thread == null && currentCoroutineContext().isActive) {
                    states.first { !hold.loading || hold.thread != null }
                }
                pollLive(
                    snapshot = { liveLook(hold) },
                    refresh = { refreshFromLive() },
                    awaitIdle = { states.first { (it as? ScreenState.Content)?.refreshing != true } },
                )
            }
    }

    private fun stopLive() {
        liveJob?.cancel()
        liveJob = null
    }

    private fun refreshFromLive() {
        val step = reduce(hold, ThreadIntent.Refresh, clock())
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
            ThreadWork.SavePage -> savePage()
            is ThreadWork.SetAutoCollapse ->
                viewModelScope.launch { ports.boards?.setAutoCollapse(key.provider, key.board, work.enabled) }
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
            offers.value = null
            publish()
            return
        }
        val baseline = hold.memory.knownPostIds
        val recorded = recordKnown(hold.memory, visible)
        hold =
            withAutoCollapse(
                hold.copy(
                    thread = visible,
                    memory = recorded,
                    visitBaseline = baseline,
                    fromSaved = fromSaved,
                    loading = false,
                    failed = null,
                    webUrl = ports.threads.threadWebUrl(key),
                ),
            )
        lastFailure = null
        offers.value = null
        restoreAnchor()
        publish()
        val stored = ports.memory.get(key)
        val next = withAutoCollapse(hold.copy(memory = recordKnown(stored, visible))).memory
        if (next != stored) {
            ports.memory.update(key) { current ->
                withAutoCollapse(hold.copy(memory = recordKnown(current, visible))).memory
            }
        }
        if (!fromSaved) {
            ports.savedThreads.cacheLastLoaded(thread)
            recordHistory(visible)
        }
    }

    private suspend fun acceptFailure(error: DataError) {
        lastFailure = error
        if (hold.thread != null) {
            hold = hold.copy(loading = false, refreshError = error.toUiError())
            offers.value = null
            publish()
            return
        }
        val saved = ports.savedThreads.load(key)
        if (saved != null) {
            accept(saved, fromSaved = true)
        } else {
            hold = hold.copy(loading = false, failed = error.toUiError())
            offers.value = offerFor(error)
            publish()
        }
    }

    private fun offerFor(error: DataError): ArchiveOffer? {
        val access = archives
        val asked = hold.settings.threadReading.deletedThreadArchive
        if (access == null || !asked || !error.offersDeletedThreadArchive()) return null
        return ArchiveOffer(key.board.value, key.thread.value, access.hostName)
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
        val next = withAutoCollapse(hold.copy(memory = memory))
        if (next.memory == hold.memory) return
        val write = next.memory != memory
        hold = next
        publish()
        if (write) perform(ThreadWork.WriteMemory(next.memory))
    }

    private fun applyBookmark(bookmark: com.orbin.core.model.Bookmark?) {
        if (bookmark == hold.bookmark) return
        hold = hold.copy(bookmark = bookmark)
        publish()
    }

    private fun applySettings(settings: com.orbin.core.model.AppSettings) {
        if (settings == hold.settings) return
        val stack = if (settings.threadReading.quotePreviews) hold.previewStack else emptyList()
        hold = hold.copy(settings = settings, previewStack = stack)
        val error = lastFailure
        if (hold.thread == null && error != null) offers.value = offerFor(error)
        publish()
    }

    private suspend fun watchAutoCollapse() {
        val boards = ports.boards ?: return
        boards.observeAutoCollapse(key.provider, key.board).collect { enabled ->
            val cleared =
                if (enabled) {
                    hold.memory
                } else {
                    hold.memory.copy(foldedPaths = hold.memory.foldedPaths - AUTO_COLLAPSE_MARK)
                }
            val next = withAutoCollapse(hold.copy(autoCollapse = enabled, memory = cleared))
            val write = next.memory != hold.memory
            if (next.autoCollapse == hold.autoCollapse && !write) return@collect
            hold = next
            publish()
            if (write) perform(ThreadWork.WriteMemory(next.memory))
        }
    }

    private fun savePage() {
        if (savingPage) return
        val thread = hold.thread ?: return
        val save = ports.savePage ?: return
        savingPage = true
        viewModelScope.launch {
            val saved = runCatching { save(thread) }.getOrDefault(false)
            val notice = if (saved) MessageKey.THREAD_PAGE_SAVED else MessageKey.THREAD_PAGE_FAILED
            hold = hold.copy(notice = notice)
            savingPage = false
            publish()
        }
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
