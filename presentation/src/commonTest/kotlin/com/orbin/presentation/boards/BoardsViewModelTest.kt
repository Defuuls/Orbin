@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.boards

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.presentation.FakeSite
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardsViewModelTest {
    @Test
    fun refreshLoadsAgain() =
        runOnMain {
            val boards = MemoryBoards(mapOf(ProviderId("fourchan") to listOf(board("g", "Technology"))))
            val model = model(boards)
            advanceUntilIdle()
            val first = boards.refreshes
            model.onIntent(BoardsIntent.Refresh)
            advanceUntilIdle()
            assertTrue(boards.refreshes > first)
            assertEquals(
                listOf("g"),
                model
                    .content()
                    .sections
                    .flatMap { it.rows }
                    .map { it.board.id.value },
            )
        }

    @Test
    fun retryClearsASiteFailure() =
        runOnMain {
            val id = ProviderId("fourchan")
            val boards = MemoryBoards(mapOf(id to listOf(board("g", "Technology"))), failing = setOf(id))
            val model = model(boards)
            advanceUntilIdle()
            val failed = assertIs<ScreenState.Content<BoardsData>>(model.state.value)
            assertEquals(
                MessageKey.ERROR_OFFLINE_TITLE,
                failed.partialFailures
                    .single()
                    .error.title,
            )
            boards.failing = emptySet()
            model.onIntent(BoardsIntent.Retry)
            advanceUntilIdle()
            val shown = assertIs<ScreenState.Content<BoardsData>>(model.state.value)
            assertTrue(shown.partialFailures.isEmpty())
            assertEquals(
                listOf("g"),
                shown.data.sections
                    .flatMap { section -> section.rows }
                    .map { it.board.id.value },
            )
        }

    @Test
    fun setQueryKeepsOnlyMatchingBoards() =
        runOnMain {
            val boards =
                MemoryBoards(
                    mapOf(
                        ProviderId("fourchan") to listOf(board("g", "Technology"), board("v", "Video")),
                    ),
                )
            val model = model(boards)
            advanceUntilIdle()
            model.onIntent(BoardsIntent.SetQuery("vid"))
            advanceUntilIdle()
            val content = model.content()
            assertEquals(listOf("v"), content.sections.flatMap { it.rows }.map { it.board.id.value })
            assertEquals(false, content.noMatch)
            model.onIntent(BoardsIntent.SetQuery("missing"))
            advanceUntilIdle()
            assertTrue(model.content().noMatch)
        }

    @Test
    fun toggleFavoriteDoesNotFollow() =
        runOnMain {
            val prefs = MemoryPrefs()
            val model = model(prefs = prefs)
            advanceUntilIdle()
            model.onIntent(BoardsIntent.ToggleFavorite(ProviderId("fourchan"), BoardId("g")))
            advanceUntilIdle()
            val row = model.row("g")
            assertTrue(row.favorite)
            assertEquals(false, row.followed)
            assertEquals(
                BoardSectionKind.Favorites,
                model
                    .content()
                    .sections
                    .single()
                    .kind,
            )
        }

    @Test
    fun toggleFollowDoesNotFavorite() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(BoardsIntent.ToggleFollow(ProviderId("fourchan"), BoardId("g")))
            advanceUntilIdle()
            val row = model.row("g")
            assertTrue(row.followed)
            assertEquals(false, row.favorite)
            assertEquals(
                BoardSectionKind.Followed,
                model
                    .content()
                    .sections
                    .single()
                    .kind,
            )
        }

    @Test
    fun openRequestsThatBoard() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(BoardsIntent.Open(ProviderId("fourchan"), BoardId("g"), "Technology"))
            val request = model.content().request
            val open = assertIs<BoardsRequest.Open>(request)
            assertEquals(BoardId("g"), open.boardId)
            assertEquals("Technology", open.title)
        }

    @Test
    fun openInBrowserUsesTheOwningSite() =
        runOnMain {
            val registry =
                FakeSiteRegistry(
                    listOf(
                        FakeSite("fourchan", "4chan", "https://example.org"),
                        FakeSite("bbwchan", "BBW", "https://example.org"),
                    ),
                )
            val boards =
                MemoryBoards(
                    mapOf(
                        ProviderId("fourchan") to listOf(board("g", "Technology")),
                        ProviderId("bbwchan") to listOf(board("g", "Technology")),
                    ),
                )
            val model = BoardsViewModel(registry, boards, MemoryPrefs())
            advanceUntilIdle()
            model.onIntent(BoardsIntent.OpenInBrowser(ProviderId("fourchan"), BoardId("g")))
            assertEquals("https://boards.4chan.org/g/", assertIs<BoardsRequest.Browse>(model.content().request).url)
            model.onIntent(BoardsIntent.ConsumeRequest)
            assertNull(model.content().request)
            model.onIntent(BoardsIntent.OpenInBrowser(ProviderId("bbwchan"), BoardId("g")))
            assertEquals("https://example.org/g/", assertIs<BoardsRequest.Browse>(model.content().request).url)
            model.onIntent(BoardsIntent.OpenInBrowser(ProviderId("missing"), BoardId("g")))
            assertNull(assertIs<BoardsRequest.Browse>(model.content().request).url)
        }

    @Test
    fun consumeRequestClearsIt() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(BoardsIntent.Open(ProviderId("fourchan"), BoardId("g"), "Technology"))
            model.onIntent(BoardsIntent.ConsumeRequest)
            assertNull(model.content().request)
        }

    @Test
    fun adultBoardsStayListedAndSitesStayDistinct() =
        runOnMain {
            val boards =
                MemoryBoards(
                    mapOf(
                        ProviderId("fourchan") to listOf(board("g", "Technology"), board("z", "Adult", nsfw = true)),
                        ProviderId("bbwchan") to listOf(board("g", "Other")),
                    ),
                )
            val registry =
                FakeSiteRegistry(
                    listOf(FakeSite("fourchan", "4chan"), FakeSite("bbwchan", "BBW", "https://example.org")),
                )
            val model = BoardsViewModel(registry, boards, MemoryPrefs())
            advanceUntilIdle()
            val rows = model.content().sections.flatMap { it.rows }
            assertEquals(setOf("g", "z"), rows.map { it.board.id.value }.toSet())
            assertEquals(2, rows.count { it.board.id.value == "g" })
            assertEquals(
                listOf("fourchan", "bbwchan"),
                rows.filter { it.board.id.value == "g" }.map { it.providerId.value },
            )
            assertTrue(rows.single { it.board.id.value == "z" }.board.isNsfw)
        }

    @Test
    fun directoryFollowsSitesBeingAdded() =
        runOnMain {
            val registry = FakeSiteRegistry(listOf(FakeSite("fourchan", "4chan")))
            val boards =
                MemoryBoards(
                    mapOf(
                        ProviderId("fourchan") to listOf(board("g", "Technology")),
                        ProviderId("site:example.org") to listOf(board("a", "Added")),
                    ),
                )
            val model = BoardsViewModel(registry, boards, MemoryPrefs())
            advanceUntilIdle()
            assertEquals(
                listOf("fourchan"),
                model
                    .content()
                    .sections
                    .flatMap { it.rows }
                    .map { it.providerId.value },
            )
            registry.setSites(listOf(FakeSite("fourchan", "4chan"), FakeSite("site:example.org", "example.org")))
            advanceUntilIdle()
            assertEquals(
                listOf("fourchan", "site:example.org"),
                model
                    .content()
                    .sections
                    .flatMap { it.rows }
                    .map { it.providerId.value }
                    .sorted(),
            )
        }

    @Test
    fun noSitesIsAnEmptyDirectory() =
        runOnMain {
            val model = BoardsViewModel(FakeSiteRegistry(emptyList()), MemoryBoards(), MemoryPrefs())
            advanceUntilIdle()
            val empty = assertIs<ScreenState.Empty>(model.state.value)
            assertEquals(MessageKey.EMPTY_NO_SITES, empty.reason)
        }

    private fun model(
        boards: MemoryBoards = MemoryBoards(mapOf(ProviderId("fourchan") to listOf(board("g", "Technology")))),
        prefs: MemoryPrefs = MemoryPrefs(),
    ) = BoardsViewModel(FakeSiteRegistry(listOf(FakeSite("fourchan", "4chan"))), boards, prefs)

    private fun BoardsViewModel.content(): BoardsData = assertIs<ScreenState.Content<BoardsData>>(state.value).data

    private fun BoardsViewModel.row(code: String): BoardRow =
        content().sections.flatMap { it.rows }.single { it.board.id.value == code }
}

private fun board(
    code: String,
    title: String,
    nsfw: Boolean = false,
) = Board(BoardId(code), title, isNsfw = nsfw)

private class MemoryBoards(
    initial: Map<ProviderId, List<Board>> = emptyMap(),
    var failing: Set<ProviderId> = emptySet(),
) : BoardRepository {
    private val stored = MutableStateFlow(initial)
    var refreshes = 0

    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = stored.map { it[provider].orEmpty() }

    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> {
        refreshes += 1
        if (provider in failing) return OrbinResult.Failure(DataError.Offline())
        return OrbinResult.Success(stored.value[provider].orEmpty())
    }
}

private class MemoryPrefs : BoardPreferencesRepository {
    private val favorite = MutableStateFlow<Map<ProviderId, Set<BoardId>>>(emptyMap())
    private val followed = MutableStateFlow<Map<ProviderId, Set<BoardId>>>(emptyMap())

    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> =
        favorite.map { it[provider].orEmpty() }

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> =
        followed.map { it[provider].orEmpty() }

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) {
        this.favorite.value = this.favorite.value.toggled(provider, board, favorite)
    }

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) {
        followed.value = followed.value.toggled(provider, board, subscribed)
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

    private fun Map<ProviderId, Set<BoardId>>.toggled(
        provider: ProviderId,
        board: BoardId,
        on: Boolean,
    ): Map<ProviderId, Set<BoardId>> {
        val current = this[provider].orEmpty()
        val next = if (on) current + board else current - board
        return this + (provider to next)
    }
}
