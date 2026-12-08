package com.orbin.presentation.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.presentation.state.toUiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * One board's catalog. Sort is remembered on this screen. The layout mode is the reader's,
 * shared by every board. Hiding a thread lasts for this visit.
 */
class CatalogViewModel(
    private val target: CatalogTarget,
    private val savedState: SavedStateHandle,
    private val loader: CatalogLoader,
    private val preferences: CatalogPreferences,
    private val bookmarks: BookmarkRepository,
    private val history: HistoryRepository,
    private val membership: BoardPreferencesRepository,
    private val boardUrl: () -> String? = { null },
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {
    private val raw = MutableStateFlow<ScreenState<List<CatalogThread>>>(ScreenState.Loading)
    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<UiError?>(null)
    private val hidden = MutableStateFlow<Set<Long>>(emptySet())
    private val query = MutableStateFlow("")
    private val searching = MutableStateFlow(false)
    private val sortOpen = MutableStateFlow(false)
    private val about = MutableStateFlow(false)
    private val request = MutableStateFlow<CatalogNavigation?>(null)
    private val visible = MutableStateFlow(true)
    private val generation = MutableStateFlow(0)
    private val sortName = savedState.getStateFlow(SORT_KEY, CatalogSort.BUMP_ORDER.name)
    private var latest: List<CatalogThread> = emptyList()

    private val marks = markFlow()
    private val chrome = chromeFlow()

    val state: StateFlow<ScreenState<CatalogData>> =
        combine(raw, preferences.settings, marks, chrome, sortName) { loaded, settings, mark, bar, sort ->
            assembleCatalog(target, loaded, settings, mark, bar.copy(sortName = sort))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ScreenState.Loading)

    init {
        if (!savedState.contains(SORT_KEY)) {
            viewModelScope.launch {
                val current = preferences.settings.first()
                val preferred = current.androidReader.defaultCatalogSort.name
                if (!savedState.contains(SORT_KEY)) savedState[SORT_KEY] = preferred
            }
        }
        viewModelScope.launch {
            combine(sortName, generation, visible) { sort, _, shown -> sort to shown }
                .collect { (sort, shown) ->
                    if (shown) load(catalogSort(sort))
                }
        }
    }

    fun onIntent(intent: CatalogIntent) {
        when (intent) {
            CatalogIntent.Refresh, CatalogIntent.Retry -> generation.value += 1
            is CatalogIntent.SetSort -> savedState[SORT_KEY] = intent.sort.name
            CatalogIntent.CycleSort -> savedState[SORT_KEY] = catalogSort(sortName.value).next().name
            is CatalogIntent.SetMode -> viewModelScope.launch { preferences.setCatalogMode(intent.mode) }
            is CatalogIntent.SetQuery -> {
                query.value = intent.query
                searching.value = true
            }
            CatalogIntent.ToggleSearch -> searching.value = !searching.value
            CatalogIntent.ToggleSort -> sortOpen.value = !sortOpen.value
            CatalogIntent.Back -> request.value = CatalogNavigation.Back
            is CatalogIntent.ToggleWatch -> toggleWatch(intent.threadId)
            is CatalogIntent.ToggleSave -> toggleSave(intent.threadId)
            is CatalogIntent.Hide -> hidden.value = hidden.value + intent.threadId
            is CatalogIntent.MarkRead -> markRead(intent.threadIds)
            CatalogIntent.StarBoard -> toggleStar()
            is CatalogIntent.OpenThread -> openThread(intent.threadId)
            CatalogIntent.OpenInBrowser -> request.value = CatalogNavigation.Browse(boardUrl())
            CatalogIntent.ToggleAbout -> about.value = !about.value
            is CatalogIntent.SetVisible -> visible.value = intent.visible
            CatalogIntent.ConsumeRequest -> request.value = null
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun load(sort: CatalogSort) {
        if (raw.value is ScreenState.Content) refreshing.value = true
        refreshError.value = null
        try {
            val threads = loader.load(target.providerId, target.boardId, sort)
            latest = threads
            raw.value = ScreenState.Content(threads)
            refreshing.value = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            refreshing.value = false
            if (raw.value is ScreenState.Content) {
                refreshError.value = error.toUiError()
            } else {
                raw.value = ScreenState.Failed(error.toUiError())
            }
        }
    }

    private fun toggleWatch(threadId: Long) {
        val thread = latest.firstOrNull { it.key.thread.value == threadId } ?: return
        viewModelScope.launch {
            val key = thread.key
            val existing = bookmarks.getBookmark(key)
            if (existing?.isWatched == true) {
                bookmarks.setWatched(key, false)
            } else if (existing != null) {
                bookmarks.setWatched(key, true)
            } else {
                bookmarks.addBookmark(thread.toBookmark(watched = true))
            }
        }
    }

    private fun toggleSave(threadId: Long) {
        val thread = latest.firstOrNull { it.key.thread.value == threadId } ?: return
        viewModelScope.launch {
            val existing = bookmarks.getBookmark(thread.key)
            if (existing == null) {
                bookmarks.addBookmark(thread.toBookmark(watched = false))
            } else if (!existing.isWatched) {
                bookmarks.removeBookmark(thread.key)
            }
        }
    }

    private fun markRead(threadIds: List<Long>) {
        if (threadIds.isEmpty()) return
        viewModelScope.launch {
            val current = preferences.settings.first()
            if (!current.markReadOnScroll || !current.saveBrowsingHistory) return@launch
            val moment = now()
            threadIds.forEach { id ->
                val thread = latest.firstOrNull { it.key.thread.value == id } ?: return@forEach
                val thumb = thread.originalPost.attachments.firstOrNull()
                history.record(
                    HistoryEntry(
                        key = thread.key,
                        title = thread.originalPost.subject ?: "/${target.boardId.value}/",
                        thumbnailUrl = thumb?.thumbnailUrl,
                        lastVisitedMillis = moment,
                    ),
                )
            }
        }
    }

    private fun toggleStar() {
        viewModelScope.launch {
            val on = marks.value.favorite
            membership.setFavoriteBoard(target.providerId, target.boardId, !on)
        }
    }

    private fun openThread(threadId: Long) {
        val thread = latest.firstOrNull { it.key.thread.value == threadId } ?: return
        val title = thread.originalPost.subject ?: "/${target.boardId.value}/"
        request.value = CatalogNavigation.OpenThread(threadId, title)
    }

    private fun CatalogThread.toBookmark(watched: Boolean): Bookmark =
        Bookmark(
            key = ThreadKey(target.providerId, target.boardId, key.thread),
            title = originalPost.subject ?: "/${target.boardId.value}/",
            thumbnailUrl = originalPost.attachments.firstOrNull()?.thumbnailUrl,
            createdAtMillis = now(),
            isWatched = watched,
            lastSeenReplyCount = stats.replyCount,
            latestReplyCount = stats.replyCount,
            isThreadDead = stats.isClosed || stats.isArchived,
        )

    private fun markFlow(): StateFlow<CatalogMarks> =
        combine(
            boardBookmarks(),
            history.observeVisitedThreadIds(target.providerId, target.boardId),
            membership.observeFavoriteBoards(target.providerId),
        ) { saved, visited, favorites ->
            CatalogMarks(
                watched = saved.filter { it.isWatched }.mapTo(mutableSetOf()) { it.key.thread.value },
                saved = saved.filter { !it.isWatched }.mapTo(mutableSetOf()) { it.key.thread.value },
                visited = visited,
                favorite = target.boardId in favorites,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogMarks())

    private fun boardBookmarks(): Flow<List<Bookmark>> =
        bookmarks.observeBookmarks().map { list ->
            list.filter { it.key.provider == target.providerId && it.key.board == target.boardId }
        }

    private fun chromeFlow(): StateFlow<CatalogChrome> {
        val typed =
            combine(query, hidden, searching, sortOpen) { text, hiddenIds, search, sortSheet ->
                ChromePart(text, hiddenIds, search, sortSheet)
            }
        val status =
            combine(about, request, refreshing, refreshError) { aboutOpen, pending, busy, error ->
                ChromeStatus(aboutOpen, pending, busy, error)
            }
        return combine(typed, status) { part, overlay ->
            CatalogChrome(
                query = part.query,
                hidden = part.hidden,
                searching = part.searching,
                sortOpen = part.sortOpen,
                aboutOpen = overlay.about,
                request = overlay.request,
                refreshing = overlay.refreshing,
                refreshError = overlay.error,
                sortName = sortName.value,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogChrome())
    }

    private data class ChromePart(
        val query: String,
        val hidden: Set<Long>,
        val searching: Boolean,
        val sortOpen: Boolean,
    )

    private data class ChromeStatus(
        val about: Boolean,
        val request: CatalogNavigation?,
        val refreshing: Boolean,
        val error: UiError?,
    )

    private companion object {
        const val SORT_KEY = "catalogSort"
    }
}

/** The thread this catalog would open, for a host that does not use the screen request. */
fun catalogThreadKey(
    provider: ProviderId,
    board: BoardId,
    thread: Long,
): ThreadKey = ThreadKey(provider, board, ThreadId(thread))
