@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.nav.viewModelFactory
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogViewModelTest {
    @Test
    fun refreshAsksForTheCatalogAgain() =
        runOnMain {
            val loader = MemoryLoader(listOf(thread(1)))
            val model = model(loader)
            advanceUntilIdle()
            val calls = loader.calls
            model.onIntent(CatalogIntent.Refresh)
            advanceUntilIdle()
            assertTrue(loader.calls > calls)
            assertEquals(listOf(1L), model.rows())
        }

    @Test
    fun retryAfterAFailureShowsTheThreads() =
        runOnMain {
            val loader = MemoryLoader(error = IllegalStateException("down"))
            val model = model(loader)
            advanceUntilIdle()
            assertEquals(MessageKey.ERROR_UNKNOWN_TITLE, assertIs<ScreenState.Failed>(model.state.value).error.title)
            loader.error = null
            loader.threads = listOf(thread(4))
            model.onIntent(CatalogIntent.Retry)
            advanceUntilIdle()
            assertEquals(listOf(4L), model.rows())
        }

    @Test
    fun setSortIsRememberedWhenTheScreenIsOpenedAgain() =
        runOnMain {
            val handle = SavedStateHandle()
            val first = model(handle = handle)
            advanceUntilIdle()
            first.onIntent(CatalogIntent.SetSort(CatalogSort.REPLY_COUNT))
            advanceUntilIdle()
            assertEquals(CatalogSort.REPLY_COUNT, first.content().sort)
            val second = model(handle = handle)
            advanceUntilIdle()
            assertEquals(CatalogSort.REPLY_COUNT, second.content().sort)
        }

    @Test
    fun cycleSortStepsToTheNextOrder() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            val start = model.content().sort
            model.onIntent(CatalogIntent.CycleSort)
            advanceUntilIdle()
            assertEquals(start.next(), model.content().sort)
        }

    @Test
    fun setModeIsSharedWithTheNextBoard() =
        runOnMain {
            val prefs = MemoryCatalogPreferences()
            val first = model(prefs = prefs)
            advanceUntilIdle()
            first.onIntent(CatalogIntent.SetMode(CatalogMode.CARD))
            advanceUntilIdle()
            val second = model(prefs = prefs, target = target.copy(boardId = BoardId("v"), title = "Video"))
            advanceUntilIdle()
            assertEquals(CatalogMode.CARD, second.content().mode)
        }

    @Test
    fun setQueryKeepsThreadsWhoseTitleMatchesEveryTerm() =
        runOnMain {
            val loader = MemoryLoader(listOf(thread(1, subject = "Quiet landscapes"), thread(2, subject = "Sea")))
            val model = model(loader)
            advanceUntilIdle()
            model.onIntent(CatalogIntent.SetQuery("quiet"))
            advanceUntilIdle()
            assertEquals(listOf(1L), model.rows())
            assertTrue(model.content().searching)
        }

    @Test
    fun toggleSearchOpensAndClosesTheField() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(CatalogIntent.ToggleSearch)
            assertTrue(model.content().searching)
            model.onIntent(CatalogIntent.ToggleSearch)
            assertEquals(false, model.content().searching)
        }

    @Test
    fun toggleWatchBookmarksThenClearsTheWatch() =
        runOnMain {
            val saved = MemoryBookmarks()
            val model = model(bookmarks = saved)
            advanceUntilIdle()
            model.onIntent(CatalogIntent.ToggleWatch(1))
            advanceUntilIdle()
            val key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(1))
            assertEquals(true, saved.getBookmark(key)?.isWatched)
            model.onIntent(CatalogIntent.ToggleWatch(1))
            advanceUntilIdle()
            assertEquals(false, saved.getBookmark(key)?.isWatched)
        }

    @Test
    fun toggleSaveAddsThenRemovesABookmark() =
        runOnMain {
            val saved = MemoryBookmarks()
            val model = model(bookmarks = saved)
            advanceUntilIdle()
            model.onIntent(CatalogIntent.ToggleSave(1))
            advanceUntilIdle()
            val key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(1))
            assertEquals(false, saved.getBookmark(key)?.isWatched)
            model.onIntent(CatalogIntent.ToggleSave(1))
            advanceUntilIdle()
            assertEquals(null, saved.getBookmark(key))
        }

    @Test
    fun hideDropsTheThreadUntilTheScreenIsLeft() =
        runOnMain {
            val model = model(MemoryLoader(listOf(thread(1), thread(2))))
            advanceUntilIdle()
            model.onIntent(CatalogIntent.Hide(1))
            advanceUntilIdle()
            assertEquals(listOf(2L), model.rows())
        }

    @Test
    fun markReadWritesHistoryOnlyWhenBothSwitchesAreOn() =
        runOnMain {
            val history = MemoryHistory()
            val prefs = MemoryCatalogPreferences()
            val model = model(history = history, prefs = prefs)
            advanceUntilIdle()
            model.onIntent(CatalogIntent.MarkRead(listOf(1)))
            advanceUntilIdle()
            assertTrue(history.ids.isEmpty())
            prefs.update { it.copy(markReadOnScroll = true, saveBrowsingHistory = false) }
            model.onIntent(CatalogIntent.MarkRead(listOf(1)))
            advanceUntilIdle()
            assertTrue(history.ids.isEmpty())
            prefs.update { it.copy(saveBrowsingHistory = true) }
            model.onIntent(CatalogIntent.MarkRead(listOf(1)))
            advanceUntilIdle()
            assertEquals(setOf(1L), history.ids)
        }

    @Test
    fun starBoardDoesNotFollowIt() =
        runOnMain {
            val membership = MemoryMembership()
            val model = model(membership = membership)
            advanceUntilIdle()
            model.onIntent(CatalogIntent.StarBoard)
            advanceUntilIdle()
            assertTrue(model.content().favorite)
            assertTrue(membership.followed.value.isEmpty())
        }

    @Test
    fun openingTheThumbnailUsesTheFileOnTheCard() =
        runOnMain {
            val video =
                attachment().copy(
                    id = "clip",
                    type = MediaType.VIDEO,
                    sourceUrl = "https://cdn.example/clip.webm",
                    thumbnailUrl = "https://cdn.example/clip.jpg",
                )
            val still =
                attachment().copy(
                    id = "still",
                    sourceUrl = "https://cdn.example/still.jpg",
                    thumbnailUrl = "https://cdn.example/still-thumb.jpg",
                )
            val model = model(MemoryLoader(listOf(thread(1, attachments = listOf(video, still)))))
            advanceUntilIdle()
            val row = model.content().rows.single()
            assertEquals(CatalogMedia.Video, row.media)
            assertEquals("still", row.shownFileId)
            assertEquals(still.thumbnailUrl, row.thumbnailUrl)
            model.onIntent(CatalogIntent.OpenShownFile(1, "still"))
            val open = assertIs<CatalogNavigation.OpenShownFile>(model.content().request)
            assertEquals("still", open.attachmentId)
            assertEquals(still.sourceUrl, open.sourceUrl)
            assertEquals(MediaType.IMAGE, open.type)
        }

    @Test
    fun openThreadNamesTheThread() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(CatalogIntent.OpenThread(1))
            val open = assertIs<CatalogNavigation.OpenThread>(model.content().request)
            assertEquals(1L, open.threadId)
        }

    @Test
    fun openInBrowserHandsTheBoardAddressToTheHost() =
        runOnMain {
            val model = model(boardUrl = { "https://boards.4chan.org/g/" })
            advanceUntilIdle()
            model.onIntent(CatalogIntent.OpenInBrowser)
            assertEquals("https://boards.4chan.org/g/", assertIs<CatalogNavigation.Browse>(model.content().request).url)
        }

    @Test
    fun toggleSortOpensTheSheet() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(CatalogIntent.ToggleSort)
            assertTrue(model.content().sortOpen)
        }

    @Test
    fun toggleAboutOpensTheBoardNote() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(CatalogIntent.ToggleAbout)
            assertTrue(model.content().aboutOpen)
        }

    @Test
    fun backAsksTheHostToLeave() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(CatalogIntent.Back)
            assertIs<CatalogNavigation.Back>(model.content().request)
        }

    @Test
    fun setVisibleSkipsARefreshWhileTheCatalogIsHidden() =
        runOnMain {
            val loader = MemoryLoader(listOf(thread(1)))
            val model = model(loader)
            advanceUntilIdle()
            model.onIntent(CatalogIntent.SetVisible(false))
            val calls = loader.calls
            model.onIntent(CatalogIntent.Refresh)
            advanceUntilIdle()
            assertEquals(calls, loader.calls)
            model.onIntent(CatalogIntent.SetVisible(true))
            advanceUntilIdle()
            assertTrue(loader.calls > calls)
        }

    @Test
    fun consumeRequestClearsIt() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(CatalogIntent.OpenThread(1))
            model.onIntent(CatalogIntent.ConsumeRequest)
            assertNull(model.content().request)
        }

    @Test
    fun sortsFollowWhatTheSiteSupports() =
        runOnMain {
            val model =
                model(
                    target =
                        CompanionTarget.copy(
                            supportedSorts =
                                setOf(
                                    CatalogSort.BUMP_ORDER,
                                    CatalogSort.REPLY_COUNT,
                                ),
                        ),
                )
            advanceUntilIdle()
            assertEquals(listOf(CatalogSort.BUMP_ORDER, CatalogSort.REPLY_COUNT), model.content().sorts)
        }

    @Test
    fun onClearedClosesTheOpenThreadAndCancelsItsScope() =
        runOnMain {
            val holder = ViewModelStore()
            val owner =
                object : ViewModelStoreOwner {
                    override val viewModelStore: ViewModelStore = holder
                }
            val catalog = ViewModelProvider.create(owner, viewModelFactory { model() })[CatalogViewModel::class]
            val thread = catalog.detailThread.modelFor(1) { ScopeProbe() }
            assertTrue(thread.viewModelScope.isActive)
            holder.clear()
            assertTrue(thread.cleared)
            assertFalse(thread.viewModelScope.isActive)
        }

    @Test
    fun stickyThreadsStayAboveTheOthers() =
        runOnMain {
            val loader =
                MemoryLoader(
                    listOf(
                        thread(1),
                        thread(2).let { it.copy(stats = it.stats.copy(isSticky = true)) },
                    ),
                )
            val model = model(loader)
            advanceUntilIdle()
            assertEquals(listOf(2L, 1L), model.rows())
        }

    private class ScopeProbe : ViewModel() {
        var cleared: Boolean = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    private fun model(
        loader: MemoryLoader = MemoryLoader(listOf(thread(1))),
        handle: SavedStateHandle = SavedStateHandle(),
        prefs: MemoryCatalogPreferences = MemoryCatalogPreferences(),
        bookmarks: MemoryBookmarks = MemoryBookmarks(),
        history: MemoryHistory = MemoryHistory(),
        membership: MemoryMembership = MemoryMembership(),
        target: CatalogTarget = CompanionTarget,
        boardUrl: () -> String? = { null },
    ) = CatalogViewModel(target, handle, loader, prefs, bookmarks, history, membership, boardUrl)

    private fun CatalogViewModel.content(): CatalogData = assertIs<ScreenState.Content<CatalogData>>(state.value).data

    private fun CatalogViewModel.rows(): List<Long> = content().rows.map { it.threadId }
}

private val CompanionTarget =
    CatalogTarget(ProviderId("fourchan"), BoardId("g"), "Technology", siteName = "4chan")

private val target = CompanionTarget

private fun thread(
    id: Long,
    subject: String = "Thread $id",
    attachments: List<MediaAttachment> = listOf(attachment()),
) = CatalogThread(
    key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(id)),
    originalPost =
        Post(
            id = PostId(id),
            board = BoardId("g"),
            threadId = ThreadId(id),
            isOriginalPost = true,
            subject = subject,
            attachments = attachments.toPersistentList(),
        ),
    stats = ThreadStats(replyCount = 3, imageCount = 1),
)

private fun attachment() =
    MediaAttachment(
        id = "file",
        originalFileName = "file.jpg",
        extension = "jpg",
        type = MediaType.IMAGE,
        sourceUrl = "https://example.org/file",
        thumbnailUrl = "https://example.org/thumb",
    )

private class MemoryLoader(
    var threads: List<CatalogThread> = emptyList(),
    var error: Exception? = null,
) : CatalogLoader {
    var calls = 0

    override suspend fun load(
        provider: ProviderId,
        board: BoardId,
        sort: CatalogSort,
    ): List<CatalogThread> {
        calls += 1
        error?.let { throw it }
        return threads
    }
}

private class MemoryCatalogPreferences(
    initial: AppSettings = AppSettings.Default,
) : CatalogPreferences {
    private val state = MutableStateFlow(initial)
    override val settings = state

    override suspend fun setCatalogMode(mode: CatalogMode) {
        state.value = state.value.copy(catalogMode = mode)
    }

    fun update(block: (AppSettings) -> AppSettings) {
        state.value = block(state.value)
    }
}

private class MemoryBookmarks : BookmarkRepository {
    private val items = MutableStateFlow<List<Bookmark>>(emptyList())

    override fun observeBookmarks(): Flow<List<Bookmark>> = items

    override fun observeBookmark(key: ThreadKey): Flow<Bookmark?> = items.map { list -> list.find { it.key == key } }

    override suspend fun getBookmark(key: ThreadKey): Bookmark? = items.value.find { it.key == key }

    override suspend fun addBookmark(bookmark: Bookmark) {
        items.value = items.value.filterNot { it.key == bookmark.key } + bookmark
    }

    override suspend fun removeBookmark(key: ThreadKey) {
        items.value = items.value.filterNot { it.key == key }
    }

    override suspend fun setWatched(
        key: ThreadKey,
        watched: Boolean,
    ) {
        items.value = items.value.map { if (it.key == key) it.copy(isWatched = watched) else it }
    }

    override suspend fun markRead(key: ThreadKey) = Unit

    override suspend fun watchedBookmarks(): List<Bookmark> = items.value.filter { it.isWatched }

    override suspend fun updateLatest(
        key: ThreadKey,
        latestReplyCount: Int,
        isThreadDead: Boolean,
    ) = Unit
}

private class MemoryHistory : HistoryRepository {
    val ids = mutableSetOf<Long>()
    private val keys = MutableStateFlow<Set<ThreadKey>>(emptySet())

    override fun observeHistory(): Flow<List<HistoryEntry>> = kotlinx.coroutines.flow.flowOf(emptyList())

    override fun observeVisitedKeys(): Flow<Set<ThreadKey>> = keys

    override suspend fun getEntry(key: ThreadKey): HistoryEntry? = null

    override suspend fun record(entry: HistoryEntry) {
        ids += entry.key.thread.value
        keys.value = keys.value + entry.key
    }

    override suspend fun updateScrollPosition(
        key: ThreadKey,
        postId: PostId,
        offsetPx: Int,
    ) = Unit

    override suspend fun clear() {
        ids.clear()
    }
}

private class MemoryMembership : BoardPreferencesRepository {
    val favorite = MutableStateFlow<Set<BoardId>>(emptySet())
    val followed = MutableStateFlow<Set<BoardId>>(emptySet())

    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> = favorite

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> = followed

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) {
        this.favorite.value = if (favorite) this.favorite.value + board else this.favorite.value - board
    }

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) {
        followed.value = if (subscribed) followed.value + board else followed.value - board
    }

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = kotlinx.coroutines.flow.flowOf(null)

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) = Unit
}
