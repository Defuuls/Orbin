package com.orbin.presentation.library

import androidx.lifecycle.viewModelScope
import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.combinePerSite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Watched, saved, history and downloads. State is a [ScreenState] of one [LibraryPage]; every
 * action arrives through [onIntent]. Local records only: sites are read for names and the
 * permanent filter, not for a catalog.
 */
class LibraryViewModel(
    sites: ProviderRegistry,
    private val bookmarks: BookmarkRepository,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
    private val memory: ThreadMemoryRepository,
    private val boards: BoardRepository,
    private val media: MediaLibraryRepository,
    private val downloads: DownloadRepository,
    private val statuses: BookmarkStatusRefresher,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    initialTab: LibraryTab = LibraryTab.WATCHED,
) : ScreenViewModel<LibraryPage, LibraryIntent>(sites) {
    private val chrome =
        MutableStateFlow(
            LibrarySelection(tab = initialTab),
        )
    private val events = MutableSharedFlow<LibraryEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val effects: SharedFlow<LibraryEffect> = events.asSharedFlow()
    private var refreshJob: Job? = null

    override val state: StateFlow<ScreenState<LibraryPage>> =
        combine(lists(), chrome, statuses.isRefreshing) { lists, selection, refreshing ->
            ScreenState.Content(selection.toPage(lists, refreshing, ready = true))
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ScreenState.Content(chrome.value.toPage(emptyLists(), refreshing = false, ready = false)),
        )

    init {
        viewModelScope.launch { downloads.refreshStatuses() }
        if (initialTab == LibraryTab.WATCHED || initialTab == LibraryTab.SAVED) {
            refreshBookmarks(force = false)
        }
    }

    override fun onIntent(intent: LibraryIntent) {
        when (intent) {
            is LibraryIntent.SelectTab -> select(intent.tab)
            is LibraryIntent.OpenThread -> openThread(intent.id)
            is LibraryIntent.RemoveThread -> launch { removeThread(intent.id) }
            is LibraryIntent.MarkRead -> launch { markRead(intent.id) }
            LibraryIntent.MarkAllRead -> launch { markAllRead() }
            LibraryIntent.ToggleOrder -> launch { toggleOrder() }
            LibraryIntent.Refresh -> refresh(force = true)
            LibraryIntent.RequestClear -> chrome.update { it.copy(pendingClear = true) }
            LibraryIntent.ConfirmClear -> launch { confirmClear() }
            LibraryIntent.DismissClear -> chrome.update { it.copy(pendingClear = false) }
            LibraryIntent.RemoveDeleted -> launch { removeDeleted() }
            is LibraryIntent.RetryTransfer -> launch { downloads.retry(intent.id) }
            is LibraryIntent.RemoveFile -> launch { media.remove(intent.id) }
            is LibraryIntent.RevealFile -> chrome.update { it.copy(revealedFileIds = it.revealedFileIds + intent.id) }
            is LibraryIntent.OpenFile -> openFile(intent.id)
            LibraryIntent.ScrollToTop -> chrome.update { it.copy(scrollToken = it.scrollToken + 1) }
        }
    }

    private fun select(tab: LibraryTab) {
        chrome.update { it.copy(tab = tab, pendingClear = false) }
        when (tab) {
            LibraryTab.WATCHED, LibraryTab.SAVED -> refreshBookmarks(force = false)
            LibraryTab.DOWNLOADS -> launch { downloads.refreshStatuses() }
            LibraryTab.HISTORY -> Unit
        }
    }

    private fun refresh(force: Boolean) {
        when (chrome.value.tab) {
            LibraryTab.DOWNLOADS -> launch { downloads.refreshStatuses() }
            LibraryTab.HISTORY -> Unit
            LibraryTab.WATCHED, LibraryTab.SAVED -> refreshBookmarks(force)
        }
    }

    private fun refreshBookmarks(force: Boolean) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch { statuses.refreshAll(force) }
    }

    private fun openThread(id: String) {
        val row = currentThreads().firstOrNull { it.id == id } ?: return
        events.tryEmit(LibraryEffect.OpenThread(row.providerId, row.boardId, row.threadId, row.title))
    }

    private fun openFile(id: String) {
        val file = currentFiles().firstOrNull { it.id == id } ?: return
        if (file.covered && id !in chrome.value.revealedFileIds) {
            chrome.update { it.copy(revealedFileIds = it.revealedFileIds + id) }
            return
        }
        events.tryEmit(LibraryEffect.OpenFile(id))
    }

    private suspend fun removeThread(id: String) {
        val row = currentThreads().firstOrNull { it.id == id } ?: return
        val key = row.key()
        if (chrome.value.tab == LibraryTab.HISTORY) history.remove(key) else bookmarks.removeBookmark(key)
    }

    private suspend fun markRead(id: String) {
        val row = currentThreads().firstOrNull { it.id == id } ?: return
        markReadNow(row.key())
    }

    private suspend fun markAllRead() {
        if (chrome.value.tab == LibraryTab.HISTORY || chrome.value.tab == LibraryTab.DOWNLOADS) return
        currentThreads().forEach { markReadNow(it.key()) }
    }

    private suspend fun markReadNow(key: ThreadKey) {
        val latest = bookmarks.getBookmark(key)?.latestReplyCount ?: 0
        memory.update(key) { stored ->
            stored.copy(
                seenPostIds = stored.seenPostIds + stored.knownPostIds,
                acknowledgedReplyCount = latest,
            )
        }
        if (!settings.settings.first().historySessionOnly) bookmarks.markRead(key)
    }

    private suspend fun toggleOrder() {
        val newest = settings.settings.first().collectionNewestFirst
        settings.setCollectionNewestFirst(!newest)
    }

    private suspend fun confirmClear() {
        chrome.update { it.copy(pendingClear = false) }
        when (chrome.value.tab) {
            LibraryTab.HISTORY -> history.clear()
            LibraryTab.WATCHED ->
                bookmarks.observeBookmarks().first().filter { it.isWatched }.forEach {
                    bookmarks.removeBookmark(it.key)
                }
            LibraryTab.SAVED ->
                bookmarks.observeBookmarks().first().forEach { bookmarks.removeBookmark(it.key) }
            LibraryTab.DOWNLOADS -> downloads.clearHistory()
        }
    }

    private suspend fun removeDeleted() {
        if (chrome.value.tab == LibraryTab.HISTORY || chrome.value.tab == LibraryTab.DOWNLOADS) return
        currentThreads()
            .filter { it.availability == LibraryAvailability.DELETED }
            .forEach { bookmarks.removeBookmark(it.key()) }
    }

    private fun currentThreads(): List<LibraryThreadRow> {
        val page = state.value as? ScreenState.Content ?: return emptyList()
        return page.data.threads
    }

    private fun currentFiles(): List<LibraryFileRow> {
        val page = state.value as? ScreenState.Content ?: return emptyList()
        return page.data.files
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun lists(): Flow<LibraryLists> {
        val directory = boardDirectory()
        val records =
            combine(
                bookmarks.observeBookmarks(),
                history.observeHistory(),
                settings.settings,
            ) { saved, visited, prefs ->
                Triple(saved, visited, prefs)
            }
        val context =
            combine(memory.observeCurrent(), directory, sites.providers) { readState, boardsByKey, providers ->
                Triple(readState, boardsByKey, providers)
            }
        val threads =
            combine(records, context) { (saved, visited, prefs), (readState, boardsByKey, providers) ->
                ThreadSource(saved, visited, prefs, readState, boardsByKey, providers)
            }
        return combine(
            threads,
            downloads.observeDownloads(),
            media.observeAll(),
        ) { source, transfers, files ->
            projectLibrary(
                LibrarySources(
                    bookmarks = source.bookmarks,
                    history = source.history,
                    settings = source.settings,
                    memory = source.memory,
                    boards = source.boards,
                    sites = source.sites,
                    downloads = transfers,
                    media = files,
                ),
            )
        }.flowOn(worker)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun boardDirectory(): Flow<Map<Pair<ProviderId, BoardId>, Board>> =
        sites
            .combinePerSite { provider ->
                boards.observeBoards(provider.metadata.id).map { list ->
                    list.associateBy { provider.metadata.id to it.id }
                }
            }.map { parts -> parts.fold(emptyMap()) { all, part -> all + part } }

    private companion object {
        const val EFFECT_BUFFER = 16
    }
}

private data class LibrarySelection(
    val tab: LibraryTab,
    val pendingClear: Boolean = false,
    val revealedFileIds: Set<String> = emptySet(),
    val scrollToken: Int = 0,
)

private data class ThreadSource(
    val bookmarks: List<com.orbin.core.model.Bookmark>,
    val history: List<com.orbin.core.model.HistoryEntry>,
    val settings: AppSettings,
    val memory: List<com.orbin.core.model.ThreadMemory>,
    val boards: Map<Pair<ProviderId, BoardId>, Board>,
    val sites: List<ImageBoardProvider>,
)

private fun emptyLists(): LibraryLists =
    LibraryLists(
        watched = emptyList(),
        saved = emptyList(),
        history = emptyList(),
        transfers = emptyList(),
        files = emptyList(),
        newestFirst = true,
        watchedUnread = 0,
        showSavedFiles = true,
    )

private fun LibrarySelection.toPage(
    lists: LibraryLists,
    refreshing: Boolean,
    ready: Boolean,
): LibraryPage =
    LibraryPage(
        tab = tab,
        ready = ready,
        newestFirst = lists.newestFirst,
        refreshing = refreshing,
        watchedUnread = lists.watchedUnread,
        threads = lists.visibleThreads(tab),
        transfers = if (tab == LibraryTab.DOWNLOADS) lists.transfers else emptyList(),
        files = if (tab == LibraryTab.DOWNLOADS) lists.files else emptyList(),
        pendingClear = pendingClear,
        revealedFileIds = revealedFileIds,
        scrollToken = scrollToken,
        showSavedFiles = lists.showSavedFiles,
    )

private fun LibraryThreadRow.key(): ThreadKey = ThreadKey(ProviderId(providerId), BoardId(boardId), ThreadId(threadId))
