package com.orbin.domain.repository

import androidx.paging.PagingData
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.BoardOverrideSettings
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedSearch
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadAvailability
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Repository contracts owned by the domain layer and implemented by `:data`. The domain depends
 * only on these interfaces, never on concrete data sources — that's what keeps the architecture
 * inverted and testable.
 */

interface BoardRepository {
    /** Boards for [provider], served from cache and refreshed in the background. */
    fun observeBoards(provider: ProviderId): Flow<List<Board>>

    suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>>
}

interface BoardPreferencesRepository {
    fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>>

    fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>>

    suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    )

    suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    )

    suspend fun replaceFavoriteBoards(
        provider: ProviderId,
        boards: Set<BoardId>,
    ) {
        val existing = observeFavoriteBoards(provider).first()
        (existing - boards).forEach { setFavoriteBoard(provider, it, false) }
        (boards - existing).forEach { setFavoriteBoard(provider, it, true) }
    }

    suspend fun replaceSubscribedBoards(
        provider: ProviderId,
        boards: Set<BoardId>,
    ) {
        val existing = observeSubscribedBoards(provider).first()
        (existing - boards).forEach { setSubscribedBoard(provider, it, false) }
        (boards - existing).forEach { setSubscribedBoard(provider, it, true) }
    }

    /** Per-board override for how many threads the subscribed feed shows; null uses the global default. */
    fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?>

    /**
     * All explicit thread-count overrides for [boards]. Implementations can override this with a
     * single backing-store observation; the default preserves compatibility for test doubles.
     */
    fun observeFeedThreadLimits(
        provider: ProviderId,
        boards: Set<BoardId>,
    ): Flow<Map<BoardId, FeedThreadLimit>> {
        if (boards.isEmpty()) return flowOf(emptyMap())
        return combine(
            boards.map { board ->
                observeFeedThreadLimit(provider, board).map { limit -> board to limit }
            },
        ) { pairs -> pairs.mapNotNull { (board, limit) -> limit?.let { board to it } }.toMap() }
    }

    suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    )

    /** Per-board override settings; null means use global settings. */
    fun observeBoardOverride(
        provider: ProviderId,
        board: BoardId,
    ): Flow<BoardOverrideSettings?> = flowOf(null)

    /** All persisted per-board overrides keyed by (provider, board). */
    fun observeAllBoardOverrides(): Flow<Map<Pair<ProviderId, BoardId>, BoardOverrideSettings>> = flowOf(emptyMap())

    suspend fun setBoardOverride(
        provider: ProviderId,
        board: BoardId,
        settings: BoardOverrideSettings?,
    ) {}

    /** Clears per-board overrides so [board] inherits global settings again. */
    suspend fun useGlobal(
        provider: ProviderId,
        board: BoardId,
    ) = setBoardOverride(provider, board, null)
}

interface CatalogRepository {
    /** A Paging stream of catalog threads for a board. */
    fun catalogStream(
        provider: ProviderId,
        board: BoardId,
        sort: CatalogSort,
    ): Flow<PagingData<CatalogThread>>

    /**
     * Stops remote work while hidden without discarding a successfully loaded paging snapshot.
     * [onRefreshFailure] receives retained-refresh failures separately from initial Paging errors;
     * null clears the feedback when a new request starts.
     */
    fun catalogStreamWhileVisible(
        provider: ProviderId,
        board: BoardId,
        sort: CatalogSort,
        visible: StateFlow<Boolean>,
        onRefreshFailure: ((Throwable?) -> Unit)? = null,
    ): Flow<PagingData<CatalogThread>> = catalogStream(provider, board, sort)
}

interface ThreadRepository {
    /**
     * Loads a thread, returning a stream so the UI updates when a background refresh brings new
     * replies. The first emission may come from cache for instant display.
     *
     * Set [forceRefresh] to skip the cache and go to the network. A thread accumulates replies
     * continuously, so a reader who explicitly asks for new posts must not be served the same
     * snapshot back for the remainder of the cache lifetime.
     */
    fun observeThread(
        key: ThreadKey,
        forceRefresh: Boolean = false,
    ): Flow<OrbinResult<Thread>>

    suspend fun refreshThread(
        provider: ProviderId,
        board: BoardId,
        thread: ThreadId,
        forceRefresh: Boolean = false,
    ): OrbinResult<Thread>

    /** Returns the canonical web URL for [key], or null if unavailable. */
    fun threadWebUrl(key: ThreadKey): String? = null
}

interface BookmarkRepository {
    fun observeBookmarks(): Flow<List<Bookmark>>

    /** Bookmarks scoped to one provider/board. Room-backed implementations override this query. */
    fun observeBookmarks(
        provider: ProviderId,
        board: BoardId,
    ): Flow<List<Bookmark>> =
        observeBookmarks().map { bookmarks ->
            bookmarks.filter {
                it.isWatched && it.key.provider == provider && it.key.board == board
            }
        }

    fun observeBookmark(key: ThreadKey): Flow<Bookmark?>

    suspend fun getBookmark(key: ThreadKey): Bookmark?

    suspend fun addBookmark(bookmark: Bookmark)

    suspend fun replaceBookmarks(bookmarks: List<Bookmark>) {
        observeBookmarks().first().forEach { removeBookmark(it.key) }
        bookmarks.forEach { addBookmark(it) }
    }

    suspend fun removeBookmark(key: ThreadKey)

    suspend fun setWatched(
        key: ThreadKey,
        watched: Boolean,
    )

    /** Marks a thread read up to its current reply count. */
    suspend fun markRead(key: ThreadKey)

    /** All bookmarks the user is watching (for the background update worker). */
    suspend fun watchedBookmarks(): List<Bookmark>

    suspend fun updateAvailability(
        key: ThreadKey,
        availability: ThreadAvailability,
        checkedAtMillis: Long,
    ) {
        getBookmark(key)?.let { bookmark ->
            addBookmark(
                bookmark.copy(
                    availability = availability,
                    statusCheckedAtMillis = checkedAtMillis,
                    isThreadDead =
                        availability == ThreadAvailability.ARCHIVED || availability == ThreadAvailability.DELETED,
                ),
            )
        }
    }

    /** Updates the latest known reply count and dead flag from a background refresh. */
    suspend fun updateLatest(
        key: ThreadKey,
        latestReplyCount: Int,
        isThreadDead: Boolean,
    )
}

interface HistoryRepository {
    fun observeHistory(): Flow<List<HistoryEntry>>

    /** Portable persisted history; session-only visits must never enter a backup or sync. */
    fun observeAllEntries(): Flow<List<HistoryEntry>> = observeHistory()

    suspend fun forgetSession() = Unit

    suspend fun remove(key: ThreadKey) {
        error("This history store does not support removing one entry")
    }

    /** Every visited thread key, for read-state styling across multiple boards. */
    fun observeVisitedKeys(): Flow<Set<ThreadKey>>

    /**
     * Visited thread ids for one board. Room-backed implementations override this with a scoped
     * query; the default keeps test doubles source-compatible.
     */
    fun observeVisitedThreadIds(
        provider: ProviderId,
        board: BoardId,
    ): Flow<Set<Long>> =
        observeVisitedKeys().map { keys ->
            keys
                .asSequence()
                .filter { it.provider == provider && it.board == board }
                .mapTo(mutableSetOf()) { it.thread.value }
        }

    suspend fun getEntry(key: ThreadKey): HistoryEntry?

    /** Records a visit. Preserves any existing scroll position rather than resetting it. */
    suspend fun record(entry: HistoryEntry)

    /** Persists where the reader last scrolled to, so reopening the thread can resume there. */
    suspend fun updateScrollPosition(
        key: ThreadKey,
        postId: PostId,
        offsetPx: Int,
    )

    suspend fun clear()
}

interface SearchRepository {
    suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>>

    fun observeRecentQueries(): Flow<List<String>>

    suspend fun recordQuery(text: String)

    suspend fun clearRecentQueries()

    fun observeSavedSearches(): Flow<List<SavedSearch>>

    suspend fun saveSearch(search: SavedSearch): Long

    suspend fun replaceSavedSearches(searches: List<SavedSearch>) {
        observeSavedSearches().first().forEach { deleteSearch(it.id) }
        searches.forEach { saveSearch(it) }
    }

    suspend fun deleteSearch(id: Long)
}
