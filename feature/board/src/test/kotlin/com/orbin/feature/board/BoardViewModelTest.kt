package com.orbin.feature.board

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.testing.asSnapshot
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.FilterClock
import com.orbin.core.model.FilterMark
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaFilter
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.core.testing.MainDispatcherRule
import com.orbin.core.testing.repository.FakeBookmarkRepository
import com.orbin.core.testing.repository.FakeHistoryRepository
import com.orbin.core.testing.repository.FakeSettingsRepository
import com.orbin.domain.repository.CatalogRepository
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val PROVIDER = "fourchan"
private const val BOARD = "g"

class BoardViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `watchedThreadIds only counts bookmarks watched on this board`() =
        runTest {
            val bookmarks =
                FakeBookmarkRepository(
                    listOf(
                        bookmark(BOARD, 1L, watched = true),
                        bookmark(BOARD, 2L, watched = false),
                        bookmark("v", 1L, watched = true),
                    ),
                )
            val viewModel = createViewModel(bookmarkRepository = bookmarks)

            viewModel.watchedThreadIds.test {
                assertThat(awaitItem()).containsExactly(1L)
            }
        }

    @Test
    fun `visitedThreadIds only counts history on this board`() =
        runTest {
            val history =
                FakeHistoryRepository(
                    listOf(
                        historyEntry(BOARD, 5L),
                        historyEntry("v", 5L),
                    ),
                )
            val viewModel = createViewModel(historyRepository = history)

            viewModel.visitedThreadIds.test {
                assertThat(awaitItem()).containsExactly(5L)
            }
        }

    @Test
    fun `the catalog keeps every thread when no media filter is set`() =
        runTest {
            val threads =
                catalogFlow()
                    .presentedBy(flowOf(presentation(MediaFilter.ALL)))
                    .asSnapshot()

            assertThat(threads.map { it.key.thread.value })
                .containsExactly(1L, 2L, 3L)
                .inOrder()
        }

    @Test
    fun `videos-only drops catalog threads whose OP has no video`() =
        runTest {
            val threads =
                catalogFlow()
                    .presentedBy(flowOf(presentation(MediaFilter.VIDEOS)))
                    .asSnapshot()

            assertThat(threads.map { it.key.thread.value }).containsExactly(1L)
            assertThat(
                threads
                    .single()
                    .originalPost.attachments
                    .map { it.id },
            ).containsExactly("webm")
        }

    @Test
    fun `images-only keeps image threads and strips their videos`() =
        runTest {
            val threads =
                catalogFlow()
                    .presentedBy(flowOf(presentation(MediaFilter.IMAGES)))
                    .asSnapshot()

            assertThat(threads.map { it.key.thread.value })
                .containsExactly(1L, 2L)
                .inOrder()
            assertThat(
                threads
                    .first()
                    .originalPost.attachments
                    .map { it.id },
            ).containsExactly("jpg")
        }

    @Test
    fun `media scrolling off exposes only the first attachment`() =
        runTest {
            val threads =
                catalogFlow()
                    .presentedBy(flowOf(presentation(MediaFilter.ALL, mediaScroll = false)))
                    .asSnapshot()

            assertThat(
                threads
                    .first()
                    .originalPost.attachments
                    .map { it.id },
            ).containsExactly("webm")
        }

    @Test
    fun `thread regex and pinned preferences refilter retained catalogs without refetching`() =
        runTest {
            val rows =
                listOf(
                    catalogThread(BOARD, 1).let { it.copy(stats = it.stats.copy(isSticky = true)) },
                    catalogThread(
                        BOARD,
                        2,
                    ).let { it.copy(originalPost = it.originalPost.copy(subject = "Garden conversation")) },
                    catalogThread(BOARD, 3),
                )
            var requests = 0
            val repository =
                object : CatalogRepository {
                    override fun catalogStream(
                        provider: ProviderId,
                        board: BoardId,
                        sort: CatalogSort,
                    ): Flow<PagingData<CatalogThread>> {
                        requests++
                        // cachedIn is hot, so fixtures must publish the terminal states of a real Pager.
                        val complete = LoadState.NotLoading(endOfPaginationReached = true)
                        return flowOf(
                            PagingData.from(rows, sourceLoadStates = LoadStates(complete, complete, complete)),
                        )
                    }
                }
            val settings = FakeSettingsRepository()
            val model = createViewModel(catalogRepository = repository, settingsRepository = settings)
            try {
                assertThat(model.catalog.asSnapshot().map { it.key.thread.value }).containsExactly(1L, 2L, 3L)
                settings.setHiddenThreadPatterns(listOf("garden.*conversation"))
                settings.setShowStickyThreads(false)
                assertThat(model.catalog.asSnapshot().map { it.key.thread.value }).containsExactly(3L)
                settings.setHiddenThreadPatterns(emptyList())
                settings.setShowStickyThreads(true)
                assertThat(model.catalog.asSnapshot().map { it.key.thread.value }).containsExactly(1L, 2L, 3L)
                assertThat(requests).isEqualTo(1)
            } finally {
                model.viewModelScope.cancel()
            }
        }

    @Test
    fun `catalog sort survives view model recreation`() =
        runTest {
            val handle = SavedStateHandle(mapOf("provider" to PROVIDER, "board" to BOARD, "title" to "Title"))
            val first = createViewModel(savedStateHandle = handle)

            first.cycleCatalogSort()
            val selected = first.catalogSort.value

            val recreated = createViewModel(savedStateHandle = handle)
            assertThat(recreated.catalogSort.value).isEqualTo(selected)
        }

    @Test
    fun `catalog mode is shared across boards and survives view model recreation`() =
        runTest {
            val settings = FakeSettingsRepository()
            val first = createViewModel(settingsRepository = settings)
            first.setCatalogMode(CatalogMode.CARD)
            assertThat(settings.current.catalogMode).isEqualTo(CatalogMode.CARD)
            val reopened =
                createViewModel(
                    settingsRepository = settings,
                    savedStateHandle =
                        SavedStateHandle(mapOf("provider" to PROVIDER, "board" to "v", "title" to "Video")),
                )
            assertThat(reopened.settings.first { it.catalogMode == CatalogMode.CARD }.catalogMode)
                .isEqualTo(CatalogMode.CARD)
            settings.setCatalogMode(CatalogMode.LIST)
            assertThat(reopened.settings.first { it.catalogMode == CatalogMode.LIST }.catalogMode)
                .isEqualTo(CatalogMode.LIST)
        }

    @Test
    fun `catalog snapshots stay scoped to their provider and board`() =
        runTest {
            val repository =
                object : CatalogRepository {
                    override fun catalogStream(
                        provider: ProviderId,
                        board: BoardId,
                        sort: CatalogSort,
                    ): Flow<PagingData<CatalogThread>> {
                        val thread = if (provider.value == PROVIDER && board.value == BOARD) 1L else 2L
                        val item =
                            catalogThread(
                                board.value,
                                thread,
                            ).copy(key = ThreadKey(provider, board, ThreadId(thread)))
                        // cachedIn stays hot; a real PagingSource also publishes terminal load states.
                        val complete = LoadState.NotLoading(endOfPaginationReached = true)
                        return flowOf(
                            PagingData.from(listOf(item), sourceLoadStates = LoadStates(complete, complete, complete)),
                        )
                    }
                }
            val first = createViewModel(catalogRepository = repository)
            val second =
                createViewModel(
                    catalogRepository = repository,
                    savedStateHandle = SavedStateHandle(mapOf("provider" to "other", "board" to "v")),
                )

            assertThat(
                first.catalog
                    .asSnapshot()
                    .single()
                    .key,
            ).isEqualTo(ThreadKey(ProviderId(PROVIDER), BoardId(BOARD), ThreadId(1L)))
            assertThat(
                second.catalog
                    .asSnapshot()
                    .single()
                    .key,
            ).isEqualTo(ThreadKey(ProviderId("other"), BoardId("v"), ThreadId(2L)))
        }

    @Test
    fun `toggling subscription on an unwatched thread bookmarks and watches it`() =
        runTest {
            val bookmarks = FakeBookmarkRepository()
            val viewModel = createViewModel(bookmarkRepository = bookmarks)

            viewModel.toggleThreadSubscription(catalogThread(BOARD, 9L))

            bookmarks.observeBookmarks().test {
                val saved = awaitItem().single()
                assertThat(saved.key).isEqualTo(ThreadKey(ProviderId(PROVIDER), BoardId(BOARD), ThreadId(9L)))
                assertThat(saved.isWatched).isTrue()
            }
        }

    @Test
    fun `toggling subscription on a watched thread unwatches it`() =
        runTest {
            val bookmarks = FakeBookmarkRepository(listOf(bookmark(BOARD, 9L, watched = true)))
            val viewModel = createViewModel(bookmarkRepository = bookmarks)

            viewModel.watchedThreadIds.test {
                assertThat(awaitItem()).containsExactly(9L)
                viewModel.toggleThreadSubscription(catalogThread(BOARD, 9L))
                assertThat(awaitItem()).isEmpty()
            }
        }

    @Test
    fun `mark read on scroll records scrolled-past threads only while it and history are on`() =
        runTest {
            val history = FakeHistoryRepository()
            val settings = FakeSettingsRepository()
            val viewModel = createViewModel(historyRepository = history, settingsRepository = settings)

            viewModel.markScrolledPastRead(listOf(catalogThread(BOARD, 1L)))
            assertThat(history.observeVisitedKeys().first()).isEmpty()

            settings.setMarkReadOnScroll(true)
            settings.setSaveBrowsingHistory(false)
            viewModel.markScrolledPastRead(listOf(catalogThread(BOARD, 2L)))
            assertThat(history.observeVisitedKeys().first()).isEmpty()

            settings.setSaveBrowsingHistory(true)
            viewModel.markScrolledPastRead(listOf(catalogThread(BOARD, 3L)))
            assertThat(history.observeVisitedKeys().first().map { it.thread.value }).containsExactly(3L)
        }

    private fun createViewModel(
        bookmarkRepository: FakeBookmarkRepository = FakeBookmarkRepository(),
        historyRepository: FakeHistoryRepository = FakeHistoryRepository(),
        catalogRepository: CatalogRepository = FakeCatalogRepository,
        settingsRepository: FakeSettingsRepository = FakeSettingsRepository(),
        savedStateHandle: SavedStateHandle =
            SavedStateHandle(mapOf("provider" to PROVIDER, "board" to BOARD, "title" to "Title")),
    ) = BoardViewModel(
        savedStateHandle = savedStateHandle,
        catalogRepository = catalogRepository,
        bookmarkRepository = bookmarkRepository,
        historyRepository = historyRepository,
        settingsRepository = settingsRepository,
    )

    @Test
    fun aLaterCatalogPageStillHidesAfterTheBudgetWouldHaveExpired() =
        runTest {
            val clock = ManualFilterClock()

            fun subjectThread(
                id: Long,
                subject: String,
            ): CatalogThread {
                val base = catalogThread(BOARD, id)
                return base.copy(originalPost = base.originalPost.copy(subject = subject))
            }

            val source =
                object : PagingSource<Int, CatalogThread>() {
                    override fun getRefreshKey(state: PagingState<Int, CatalogThread>): Int? = null

                    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, CatalogThread> {
                        val page = params.key ?: 0
                        if (page > 0) clock.now += 600.milliseconds
                        val threads =
                            if (page == 0) {
                                listOf(subjectThread(1, "keep me"), subjectThread(2, "garden talk"))
                            } else {
                                listOf(subjectThread(3, "garden talk"), subjectThread(4, "open discussion"))
                            }
                        return LoadResult.Page(
                            data = threads,
                            prevKey = null,
                            nextKey = if (page == 0) 1 else null,
                        )
                    }
                }
            val settings =
                CatalogPresentationSettings(
                    hiddenTokens = emptySet(),
                    mediaFilter = MediaFilter.ALL,
                    mediaScroll = true,
                    hiddenThreadPatterns = listOf("garden"),
                )
            val shown =
                Pager(
                    PagingConfig(
                        pageSize = 1,
                        initialLoadSize = 10,
                        prefetchDistance = 5,
                    ),
                ) { source }
                    .flow
                    .presentedBy(flowOf(settings), clock)
                    .asSnapshot()
            assertThat(shown.map { it.originalPost.subject }).containsExactly("keep me", "open discussion").inOrder()
        }

    private fun presentation(
        filter: MediaFilter,
        mediaScroll: Boolean = true,
    ) = CatalogPresentationSettings(
        hiddenTokens = emptySet(),
        mediaFilter = filter,
        mediaScroll = mediaScroll,
    )

    private fun bookmark(
        board: String,
        thread: Long,
        watched: Boolean,
    ) = Bookmark(
        key = ThreadKey(ProviderId(PROVIDER), BoardId(board), ThreadId(thread)),
        title = "Thread $thread",
        createdAtMillis = 1_000L,
        isWatched = watched,
    )

    private fun historyEntry(
        board: String,
        thread: Long,
    ) = HistoryEntry(
        key = ThreadKey(ProviderId(PROVIDER), BoardId(board), ThreadId(thread)),
        title = "Thread $thread",
        lastVisitedMillis = 1_000L,
    )

    private fun catalogThread(
        board: String,
        thread: Long,
        attachments: List<MediaAttachment> = emptyList(),
    ) = CatalogThread(
        key = ThreadKey(ProviderId(PROVIDER), BoardId(board), ThreadId(thread)),
        originalPost =
            Post(
                id = PostId(thread),
                board = BoardId(board),
                threadId = ThreadId(thread),
                isOriginalPost = true,
                attachments = attachments.toPersistentList(),
            ),
        stats = ThreadStats(replyCount = 3),
    )

    private fun catalogFlow(): Flow<PagingData<CatalogThread>> =
        flowOf(
            PagingData.from(
                listOf(
                    catalogThread(
                        BOARD,
                        1L,
                        listOf(attachment("webm", MediaType.VIDEO), attachment("jpg", MediaType.IMAGE)),
                    ),
                    catalogThread(BOARD, 2L, listOf(attachment("png", MediaType.IMAGE))),
                    catalogThread(BOARD, 3L),
                ),
            ),
        )

    private fun attachment(
        id: String,
        type: MediaType,
    ) = MediaAttachment(
        id = id,
        originalFileName = "$id.file",
        extension = "file",
        type = type,
        sourceUrl = "https://example.org/$id",
        thumbnailUrl = "https://example.org/$id/thumb",
    )
}

/** The model test clock, copied here because that class lives in the model test source set. */
private class ManualFilterClock(
    var now: Duration = Duration.ZERO,
) : FilterClock {
    override fun mark(): FilterMark {
        val origin = now
        return FilterMark { now - origin }
    }
}

private object FakeCatalogRepository : CatalogRepository {
    override fun catalogStream(
        provider: ProviderId,
        board: BoardId,
        sort: CatalogSort,
    ): Flow<PagingData<CatalogThread>> = flowOf(PagingData.empty())
}
