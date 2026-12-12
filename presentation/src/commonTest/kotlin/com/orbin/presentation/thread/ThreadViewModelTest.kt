@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.thread

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.media.RevealedMediaSession
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal val threadFixtureKey = ThreadKey(ProviderId("p"), BoardId("g"), ThreadId(1))

class ThreadViewModelTest {
    private val key = threadFixtureKey

    @Test
    fun retryReplacesAFailure() =
        runOnMain {
            val threads = ScriptThreads(listOf(OrbinResult.Failure(DataError.Offline()), OrbinResult.Success(sample())))
            val model = model(threads = threads)
            advanceUntilIdle()
            val failed = assertIs<ScreenState.Failed>(model.state.value)
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, failed.error.hint)
            model.onIntent(ThreadIntent.Retry)
            advanceUntilIdle()
            assertEquals(listOf(1L, 2L, 3L), model.ready().posts.map { it.id })
        }

    @Test
    fun refreshKeepsContentWhenTheReloadFailsThenClearsTheError() =
        runOnMain {
            val threads =
                ScriptThreads(
                    listOf(
                        OrbinResult.Success(sample()),
                        OrbinResult.Failure(DataError.Timeout()),
                        OrbinResult.Success(sample(extra = true)),
                    ),
                )
            val model = model(threads = threads)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Refresh)
            advanceUntilIdle()
            val kept = model.ready()
            assertEquals(3, kept.posts.size)
            assertEquals(MessageKey.ERROR_TIMEOUT_TITLE, kept.refreshError?.title)
            model.onIntent(ThreadIntent.Retry)
            advanceUntilIdle()
            assertEquals(4, model.ready().posts.size)
            assertNull(model.ready().refreshError)
        }

    @Test
    fun collapseHidesDescendantsAndExpandBringsThemBack() =
        runOnMain {
            val memory = memoryStore()
            val model = model(memory = memory)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.SetCollapsed(2, collapsed = true))
            advanceUntilIdle()
            assertEquals(listOf(1L, 2L), model.ready().posts.map { it.id })
            assertEquals(
                1,
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .hiddenChildren,
            )
            assertTrue(foldKey(2) in memory.get(key).foldedPaths)
            model.onIntent(ThreadIntent.SetCollapsed(2, collapsed = false))
            advanceUntilIdle()
            assertEquals(listOf(1L, 2L, 3L), model.ready().posts.map { it.id })
        }

    @Test
    fun dragPastTheTrailingStopCollapsesAndAShortDragDoesNothing() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Drag(3, offsetDp = -64f))
            advanceUntilIdle()
            assertTrue(
                model
                    .ready()
                    .posts
                    .first { it.id == 3L }
                    .collapsed,
            )
            val before = model.ready().posts.map { it.id }
            model.onIntent(ThreadIntent.Drag(2, offsetDp = 10f))
            advanceUntilIdle()
            assertEquals(before, model.ready().posts.map { it.id })
        }

    @Test
    fun saveDoesNotWatchAndCannotDeleteAnActiveWatch() =
        runOnMain {
            val bookmarks = FakeBookmarks()
            val model = model(bookmarks = bookmarks)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Run(1, ThreadAction.Save))
            advanceUntilIdle()
            val saved = bookmarks.getBookmark(key)
            assertEquals(false, saved?.isWatched)
            assertTrue(model.ready().saved)
            model.onIntent(ThreadIntent.Run(1, ThreadAction.Watch))
            advanceUntilIdle()
            assertTrue(bookmarks.getBookmark(key)?.isWatched == true)
            model.onIntent(ThreadIntent.Run(1, ThreadAction.Save))
            advanceUntilIdle()
            assertEquals(true, bookmarks.getBookmark(key)?.isWatched)
        }

    @Test
    fun watchingASavedThreadKeepsTheSaveAndStoppingWatchKeepsItToo() =
        runOnMain {
            val existing = Bookmark(key = key, title = "Saved title", createdAtMillis = 1_000L, isWatched = false)
            val bookmarks = FakeBookmarks(listOf(existing))
            val model = model(bookmarks = bookmarks)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Run(1, ThreadAction.Watch))
            advanceUntilIdle()
            assertEquals(existing.copy(isWatched = true), bookmarks.getBookmark(key))
            model.onIntent(ThreadIntent.Run(1, ThreadAction.Watch))
            advanceUntilIdle()
            assertEquals(existing.copy(isWatched = false), bookmarks.getBookmark(key))
            assertTrue(model.ready().saved)
            assertFalse(model.ready().watched)
        }

    @Test
    fun hideRemovesThePost() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Run(2, ThreadAction.Hide))
            advanceUntilIdle()
            assertFalse(model.ready().posts.any { it.id == 2L })
        }

    @Test
    fun shareCopyAndBrowserEmitHostEffects() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Run(3, ThreadAction.Share))
            assertIs<ThreadEffect.Share>(model.ready().effect)
            model.onIntent(ThreadIntent.ConsumeEffect)
            model.onIntent(ThreadIntent.Run(3, ThreadAction.CopyText))
            val copied = assertIs<ThreadEffect.Copy>(model.ready().effect)
            assertTrue(copied.text.contains("third"))
            model.onIntent(ThreadIntent.ConsumeEffect)
            model.onIntent(ThreadIntent.Run(1, ThreadAction.OpenBrowser))
            assertEquals("https://example.test/g/1", (model.ready().effect as ThreadEffect.OpenLink).url)
            model.onIntent(ThreadIntent.ConsumeEffect)
            assertNull(model.ready().effect)
        }

    @Test
    fun jumpNextAndPreviousWalkNewReplies() =
        runOnMain {
            val memory = memoryStore()
            memory.update(key) { it.copy(knownPostIds = setOf(1L), seenPostIds = setOf(1L)) }
            val model = model(memory = memory)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.JumpNext)
            advanceUntilIdle()
            assertEquals(2L, model.ready().highlightId)
            model.onIntent(ThreadIntent.JumpNext)
            advanceUntilIdle()
            assertEquals(3L, model.ready().highlightId)
            model.onIntent(ThreadIntent.JumpPrevious)
            advanceUntilIdle()
            assertEquals(2L, model.ready().highlightId)
        }

    @Test
    fun selectAdjacentWalksEveryVisiblePost() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.SelectAdjacent(forward = true))
            advanceUntilIdle()
            assertEquals(1L, model.ready().highlightId)
            model.onIntent(ThreadIntent.SelectAdjacent(forward = true))
            advanceUntilIdle()
            assertEquals(2L, model.ready().highlightId)
            model.onIntent(ThreadIntent.SelectAdjacent(forward = false))
            advanceUntilIdle()
            assertEquals(1L, model.ready().highlightId)
            model.onIntent(ThreadIntent.SelectAdjacent(forward = false))
            advanceUntilIdle()
            assertEquals(1L, model.ready().highlightId)
        }

    @Test
    fun aFirstVisitShowsNoNewReplies() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            assertEquals(0, model.ready().newCount)
            assertTrue(model.ready().posts.none { it.fresh })
            model.onIntent(ThreadIntent.JumpNext)
            advanceUntilIdle()
            assertEquals(0, model.ready().newCount)
        }

    @Test
    fun aRevisitMarksOnlyRepliesThatArrivedSinceTheLastVisit() =
        runOnMain {
            val memory = memoryStore()
            memory.update(key) { it.copy(knownPostIds = setOf(1L, 2L, 3L), seenPostIds = setOf(1L, 2L, 3L)) }
            val model = model(memory = memory, thread = sample(extra = true))
            advanceUntilIdle()
            assertEquals(
                listOf(4L),
                model
                    .ready()
                    .posts
                    .filter { it.fresh }
                    .map { it.id },
            )
            assertEquals(1, model.ready().newCount)
        }

    @Test
    fun quoteJumpOpensTheQuotedPostAndClearsAFoldThatHidIt() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.SetCollapsed(2, true))
            advanceUntilIdle()
            model.onIntent(ThreadIntent.JumpTo(3))
            advanceUntilIdle()
            assertEquals(3L, model.ready().highlightId)
            assertTrue(model.ready().posts.any { it.id == 3L })
        }

    @Test
    fun openMediaReportsTheViewerPageAndACoveredFileDoesNot() =
        runOnMain {
            val model = model(thread = sample(spoiler = true))
            advanceUntilIdle()
            model.onIntent(ThreadIntent.OpenMedia(1, 0))
            assertNull(model.ready().effect)
            model.onIntent(ThreadIntent.RevealMedia(1, 0))
            assertTrue(
                model
                    .ready()
                    .posts
                    .first()
                    .media
                    .first()
                    .revealed,
            )
            model.onIntent(ThreadIntent.OpenMedia(1, 0))
            val effect = assertIs<ThreadEffect.OpenViewer>(model.ready().effect)
            assertEquals(0, effect.index)
            assertEquals(1L, effect.postId)
            assertEquals("https://example.test/file.jpg", effect.url)
            assertEquals(
                "https://example.test/file.jpg",
                effect.files.first().thumbnail,
                "the viewer gets the file's thumbnail",
            )
        }

    @Test
    fun revealTextOpensASpoilerAndSearchFilters() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            assertTrue(
                model.ready().posts.first { it.id == 3L }.body.any {
                    it is ThreadRun.Words &&
                        it.style == ThreadStyle.Spoiler &&
                        it.text.isEmpty()
                },
            )
            model.onIntent(ThreadIntent.RevealText(3))
            assertTrue(
                model
                    .ready()
                    .posts
                    .first { it.id == 3L }
                    .body
                    .any { it is ThreadRun.Words && it.text == "secret" },
            )
            model.onIntent(ThreadIntent.Search("needle"))
            assertEquals(listOf(2L), model.ready().posts.map { it.id })
        }

    @Test
    fun textSelectToggles() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.ToggleTextSelect)
            assertTrue(model.ready().textSelect)
        }

    @Test
    fun openLinkDropsCleartextAndStrictDns() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.OpenLink("http://example.test"))
            assertNull(model.ready().effect)
            model.onIntent(ThreadIntent.OpenLink("https://example.test/a"))
            assertEquals("https://example.test/a", (model.ready().effect as ThreadEffect.OpenLink).url)
            val strict = model(settings = MutableStateFlow(AppSettings.Default.copy(strictDohEnabled = true)))
            advanceUntilIdle()
            strict.onIntent(ThreadIntent.OpenLink("https://example.test/a"))
            assertNull(strict.ready().effect)
        }

    @Test
    fun markSeenClearsTheNewMark() =
        runOnMain {
            val memory = memoryStore()
            memory.update(key) { it.copy(knownPostIds = setOf(1L, 3L), seenPostIds = setOf(1L, 3L)) }
            val model = model(memory = memory)
            advanceUntilIdle()
            assertTrue(
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .fresh,
            )
            model.onIntent(ThreadIntent.MarkSeen(2))
            advanceUntilIdle()
            assertFalse(
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .fresh,
            )
        }

    @Test
    fun saveAnchorIsRestoredByTheNextViewModel() =
        runOnMain {
            val memory = memoryStore()
            val first = model(memory = memory)
            advanceUntilIdle()
            first.onIntent(ThreadIntent.SaveAnchor(3))
            advanceUntilIdle()
            val second = model(memory = memory)
            advanceUntilIdle()
            assertEquals(3L, second.ready().highlightId)
        }

    @Test
    fun closeStoresTheHighlightAndAsksTheHostToLeave() =
        runOnMain {
            val memory = memoryStore()
            val model = model(memory = memory)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.JumpTo(2))
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Close)
            advanceUntilIdle()
            assertIs<ThreadEffect.Close>(model.ready().effect)
            assertEquals(2L, memory.get(key).anchorPostId)
        }

    @Test
    fun aBlockedThreadIsNotShownAndABlockedReplyIsLeftOut() =
        runOnMain {
            val blocked = model(thread = sample(op = "cp"))
            advanceUntilIdle()
            val failed = assertIs<ScreenState.Failed>(blocked.state.value)
            assertEquals(MessageKey.ERROR_BLOCKED_TITLE, failed.error.title)
            val kept = model(thread = sample(reply = "cp"))
            advanceUntilIdle()
            assertEquals(listOf(1L, 2L), kept.ready().posts.map { it.id })
        }

    @Test
    fun aFailedLiveLoadShowsTheSavedCopy() =
        runOnMain {
            val saved = FakeSaved(sample())
            val model = model(threads = ScriptThreads(listOf(OrbinResult.Failure(DataError.NotFound()))), saved = saved)
            advanceUntilIdle()
            assertTrue(model.ready().fromSavedCopy)
            assertEquals(3, model.ready().posts.size)
        }

    @Test
    fun anOlderLoadCannotReplaceTheRefresh() =
        runOnMain {
            val threads = GateThreads()
            val first = CompletableDeferred<OrbinResult<Thread>>()
            val second = CompletableDeferred<OrbinResult<Thread>>()
            threads.gates += first
            threads.gates += second
            val model = model(threads = threads)
            model.onIntent(ThreadIntent.Refresh)
            second.complete(OrbinResult.Success(sample(extra = true)))
            advanceUntilIdle()
            first.complete(OrbinResult.Success(sample()))
            advanceUntilIdle()
            assertEquals(4, model.ready().posts.size)
        }

    @Test
    fun quotingTheOpeningPostDoesNotIndentAndTheOriginalPosterIsMarked() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            val posts = model.ready().posts
            assertEquals(0, posts.first { it.id == 2L }.depth)
            assertEquals(1, posts.first { it.id == 3L }.depth)
            assertTrue(posts.first { it.id == 1L }.originalPoster)
            assertTrue(posts.first { it.id == 1L }.opening)
            assertEquals("1970-01-01 00:00", formatLibraryTime(0, TimeZone.UTC))
            assertEquals("1970-01-01 05:00", formatLibraryTime(0, TimeZone.of("UTC+05:00")))
        }

    @Test
    fun historyIsRecordedOnceWhenBrowsingHistoryIsOn() =
        runOnMain {
            val history = FakeHistory()
            val model = model(history = history)
            advanceUntilIdle()
            assertEquals(1, history.entries.size)
            assertEquals(key, history.entries.single().key)
            val quiet = FakeHistory()
            model(history = quiet, settings = MutableStateFlow(AppSettings.Default.copy(saveBrowsingHistory = false)))
            advanceUntilIdle()
            assertTrue(quiet.entries.isEmpty())
        }
}

internal fun model(
    thread: Thread = sample(),
    threads: ThreadRepository = ScriptThreads(listOf(OrbinResult.Success(thread))),
    bookmarks: BookmarkRepository = FakeBookmarks(),
    memory: ThreadMemoryRepository = memoryStore(),
    history: HistoryRepository = FakeHistory(),
    saved: SavedThreadRepository = FakeSaved(),
    settings: MutableStateFlow<AppSettings> = MutableStateFlow(AppSettings.Default),
    archives: com.orbin.presentation.archive.ArchiveAccess? = null,
    revealed: RevealedMediaSession = RevealedMediaSession(),
    boards: com.orbin.domain.repository.BoardPreferencesRepository? = null,
    savePage: (suspend (Thread) -> Boolean)? = null,
) = ThreadViewModel(
    sites = FakeSiteRegistry(emptyList()),
    key = threadFixtureKey,
    title = "Kettles",
    ports =
        ThreadReaderPorts(
            threads = threads,
            bookmarks = bookmarks,
            memory = memory,
            history = history,
            savedThreads = saved,
            settings = settings,
            boards = boards,
            savePage = savePage,
        ),
    clock = { 5_000L },
    archives = archives,
    revealedSession = revealed,
)

internal fun memoryStore(): ThreadMemoryRepository =
    com.orbin.domain.repository
        .InMemoryThreadMemoryRepository()

internal fun ThreadViewModel.ready(): ThreadContent = (state.value as ScreenState.Content).data

internal fun sample(
    extra: Boolean = false,
    spoiler: Boolean = false,
    op: String = "Kettles",
    reply: String = "third",
): Thread {
    val image =
        MediaAttachment(
            id = "f",
            originalFileName = "file.jpg",
            extension = "jpg",
            type = MediaType.IMAGE,
            sourceUrl = "https://example.test/file.jpg",
            thumbnailUrl = "https://example.test/file.jpg",
            width = 80,
            height = 80,
            isSpoiler = spoiler,
        )
    val replies =
        listOf(
            post(2, text = "needle", repliesTo = listOf(1)),
            post(
                3,
                text = reply,
                repliesTo = listOf(2),
                nodes =
                    persistentListOf(
                        PostNode.QuoteLink(PostId(2)),
                        PostNode.LineBreak,
                        PostNode.Styled(
                            com.orbin.core.model.InlineStyle.SPOILER,
                            persistentListOf(PostNode.Text("secret")),
                        ),
                        PostNode.Text(" $reply"),
                    ),
            ),
        ) + if (extra) listOf(post(4, text = "later")) else emptyList()
    return Thread(
        key = threadFixtureKey,
        originalPost = post(1, opening = true, text = op, posterId = "abc", attachments = persistentListOf(image)),
        replies = replies.toImmutableList(),
    )
}

internal fun post(
    id: Long,
    opening: Boolean = false,
    text: String,
    posterId: String? = null,
    repliesTo: List<Long> = emptyList(),
    nodes: kotlinx.collections.immutable.ImmutableList<PostNode>? = null,
    attachments: kotlinx.collections.immutable.ImmutableList<MediaAttachment> = persistentListOf(),
) = Post(
    id = PostId(id),
    board = BoardId("g"),
    threadId = ThreadId(1),
    isOriginalPost = opening,
    comment = PostComment(raw = text, nodes = nodes ?: persistentListOf(PostNode.Text(text))),
    poster = PosterInfo(name = if (opening) "op" else null, posterId = posterId),
    repliesTo = repliesTo.map(::PostId).toImmutableList(),
    attachments = attachments,
)

private class ScriptThreads(
    private val pages: List<OrbinResult<Thread>>,
) : ThreadRepository {
    private var calls = 0
    var url: String? = "https://example.test/g/1"

    override fun observeThread(
        key: ThreadKey,
        forceRefresh: Boolean,
    ): Flow<OrbinResult<Thread>> =
        flow {
            val page = pages[calls.coerceAtMost(pages.lastIndex)]
            calls += 1
            emit(page)
        }

    override suspend fun refreshThread(
        provider: ProviderId,
        board: BoardId,
        thread: ThreadId,
        forceRefresh: Boolean,
    ): OrbinResult<Thread> = pages.last()

    override fun threadWebUrl(key: ThreadKey): String? = url
}

private class GateThreads : ThreadRepository {
    val gates = ArrayDeque<CompletableDeferred<OrbinResult<Thread>>>()

    override fun observeThread(
        key: ThreadKey,
        forceRefresh: Boolean,
    ): Flow<OrbinResult<Thread>> = flow { emit(gates.removeFirst().await()) }

    override suspend fun refreshThread(
        provider: ProviderId,
        board: BoardId,
        thread: ThreadId,
        forceRefresh: Boolean,
    ): OrbinResult<Thread> = OrbinResult.Failure(DataError.Unknown())
}

private class FakeBookmarks(
    initial: List<Bookmark> = emptyList(),
) : BookmarkRepository {
    private val state = MutableStateFlow(initial.associateBy { it.key })

    override fun observeBookmarks(): Flow<List<Bookmark>> = state.map { it.values.toList() }

    override fun observeBookmark(key: ThreadKey): Flow<Bookmark?> = state.map { it[key] }

    override suspend fun getBookmark(key: ThreadKey): Bookmark? = state.value[key]

    override suspend fun addBookmark(bookmark: Bookmark) {
        state.value = state.value + (bookmark.key to bookmark)
    }

    override suspend fun removeBookmark(key: ThreadKey) {
        state.value = state.value - key
    }

    override suspend fun setWatched(
        key: ThreadKey,
        watched: Boolean,
    ) {
        state.value[key]?.let { state.value = state.value + (key to it.copy(isWatched = watched)) }
    }

    override suspend fun markRead(key: ThreadKey) = Unit

    override suspend fun watchedBookmarks(): List<Bookmark> = state.value.values.filter { it.isWatched }

    override suspend fun updateLatest(
        key: ThreadKey,
        latestReplyCount: Int,
        isThreadDead: Boolean,
    ) = Unit
}

private class FakeHistory : HistoryRepository {
    val entries = mutableListOf<HistoryEntry>()

    override fun observeHistory(): Flow<List<HistoryEntry>> = MutableStateFlow(entries)

    override fun observeVisitedKeys(): Flow<Set<ThreadKey>> = MutableStateFlow(emptySet())

    override suspend fun getEntry(key: ThreadKey): HistoryEntry? = entries.lastOrNull { it.key == key }

    override suspend fun record(entry: HistoryEntry) {
        entries += entry
    }

    override suspend fun updateScrollPosition(
        key: ThreadKey,
        postId: PostId,
        offsetPx: Int,
    ) = Unit

    override suspend fun clear() {
        entries.clear()
    }
}

private class FakeSaved(
    private val thread: Thread? = null,
) : SavedThreadRepository {
    override fun observeSaved() = MutableStateFlow(emptyList<com.orbin.core.model.SavedThreadSummary>())

    override fun isSaved(key: ThreadKey) = MutableStateFlow(thread != null)

    override suspend fun save(thread: Thread) = Unit

    override suspend fun load(key: ThreadKey): Thread? = thread

    override suspend fun forget(key: ThreadKey) = Unit
}
