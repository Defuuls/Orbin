package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.ThreadStats
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderMetadata
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The records the native SwiftUI reader draws, built in shared Kotlin from the app's models. */
class NativeReaderPresentationTest {
    private val meta = ProviderMetadata(ProviderId("site"), "Site", "https://site.org", engine = EngineKind.FOURCHAN)
    private val now = 1_000_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun readerTurnsOnOnlyAfterOnboarding() {
        assertFalse(nativeReaderEnabled(AppSettings(usePlatformNativeUi = true, onboardingCompleted = false)))
        assertFalse(nativeReaderEnabled(AppSettings(usePlatformNativeUi = false, onboardingCompleted = true)))
        assertTrue(nativeReaderEnabled(AppSettings(usePlatformNativeUi = true, onboardingCompleted = true)))
    }

    @Test
    fun boardListMarksFavoritesAndHidesNsfwBoardsWhenAsked() {
        val boards = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("b"), "Random", isNsfw = true))

        val all = nativeBoardRecords(meta, boards, setOf(BoardId("g")), AppSettings())
        val safe = nativeBoardRecords(meta, boards, emptySet(), AppSettings(hideNsfwBoards = true))

        assertEquals(listOf("site/g", "site/b"), all.map { it.id })
        assertEquals(listOf(true, false), all.map { it.isFavorite })
        assertEquals("Site", all.first().siteLabel)
        assertEquals(listOf("g"), safe.map { it.code })
    }

    @Test
    fun feedSkipsNsfwAndUnknownBoardsOnlyWhileNsfwIsHidden() {
        val hidden = AppSettings(hideNsfwBoards = true)
        assertTrue(nativeFeedSkipsBoard(null, hidden))
        assertTrue(nativeFeedSkipsBoard(Board(BoardId("b"), "Random", isNsfw = true), hidden))
        assertFalse(nativeFeedSkipsBoard(Board(BoardId("g"), "Technology"), hidden))
        assertFalse(nativeFeedSkipsBoard(null, AppSettings()))
    }

    @Test
    fun feedsLoadOneBoardTheFollowedOnesOrTheSitesFirstBoardsForAll() {
        val g = Board(BoardId("g"), "Technology")
        val b = Board(BoardId("b"), "Random", isNsfw = true)
        val directory = listOf(b, g) + (1..8).map { Board(BoardId("x$it"), "X$it") }
        val hidden = AppSettings(hideNsfwBoards = true)

        assertEquals(listOf(BoardId("v")), nativeFeedBoards("v", false, setOf(BoardId("g")), directory, hidden))
        assertEquals(listOf(BoardId("g")), nativeFeedBoards(null, false, setOf(BoardId("g")), directory, hidden))
        val all = nativeFeedBoards(null, true, emptySet(), directory, hidden)
        assertEquals(5, all.size)
        assertEquals(BoardId("g"), all.first())
    }

    @Test
    fun feedRowsCarryTitleAgeMarksAndShareAddress() {
        val titled = thread(1, subject = "Keyboards", comment = "Post yours")
        val untitled = thread(2, subject = null, comment = "No subject here")
        val bookmarks =
            mapOf(
                titled.key to
                    Bookmark(
                        key = titled.key,
                        title = "Keyboards",
                        createdAtMillis = 0L,
                        isWatched = true,
                        lastSeenReplyCount = 1,
                        latestReplyCount = 3,
                    ),
            )

        val board = Board(BoardId("g"), "Technology")
        val rows = nativeFeedRecords(meta, board, listOf(titled, untitled), bookmarks, AppSettings(), now)

        assertEquals(listOf("site/g/1", "site/g/2"), rows.map { it.id })
        assertEquals(listOf("Keyboards", "No subject here"), rows.map { it.title })
        assertEquals("Post yours", rows[0].excerpt)
        assertEquals("2h", rows[0].timeLabel)
        assertEquals(listOf(true, false), rows.map { it.isWatched })
        assertEquals(listOf(true, false), rows.map { it.isSaved })
        assertEquals(listOf(true, false), rows.map { it.isUnread })
        assertEquals("https://site.org/g/thread/1", rows[0].webUrl)
    }

    @Test
    fun feedKeepsAtMostTwentyThreadsPerBoard() {
        val threads = (1L..25L).map { thread(it, subject = "T$it", comment = "") }

        val rows = nativeFeedRecords(meta, Board(BoardId("g"), "G"), threads, emptyMap(), AppSettings(), now)

        assertEquals(20, rows.size)
    }

    @Test
    fun threadRowsNestRepliesAndMarkOpAndNewPosts() {
        val key = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(1))
        val posts = listOf(post(1), post(2, 1), post(3, 2), post(4, 1))
        val memory = ThreadMemory(key, knownPostIds = setOf(1, 2, 3))

        val rows = nativePostRecords(key, posts, memory, now)

        assertEquals(listOf(1L, 2L, 3L, 4L), rows.map { it.id })
        assertEquals(listOf(0, 0, 1, 0), rows.map { it.depth })
        assertEquals(listOf(true, false, false, false), rows.map { it.isOP })
        assertEquals(listOf(false, false, false, true), rows.map { it.isUnread })
        assertEquals("Anonymous", rows[1].author)
        assertEquals("Named", rows[0].author)
        assertEquals("1h", rows[0].timeLabel)
    }

    @Test
    fun visitingAThreadRemembersEveryPost() {
        val key = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(1))
        val after = nativeMemoryAfterVisit(ThreadMemory(key, knownPostIds = setOf(1)), listOf(post(1), post(2, 1)))

        assertEquals(setOf(1L, 2L), after.knownPostIds)
        assertEquals(setOf(1L, 2L), after.seenPostIds)
        assertTrue(nativePostRecords(key, listOf(post(1), post(2, 1)), after, now).none { it.isUnread })
    }

    private fun thread(
        id: Long,
        subject: String?,
        comment: String,
    ) = CatalogThread(
        key = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(id)),
        originalPost =
            Post(
                PostId(id),
                BoardId("g"),
                ThreadId(id),
                isOriginalPost = true,
                subject = subject,
                comment = PostComment(raw = comment, nodes = persistentListOf()),
            ),
        stats = ThreadStats(replyCount = 3, lastModifiedMillis = now - 2 * hour),
    )

    private fun post(
        id: Long,
        vararg quotes: Long,
    ) = Post(
        id = PostId(id),
        board = BoardId("g"),
        threadId = ThreadId(1),
        isOriginalPost = id == 1L,
        poster = if (id == 1L) PosterInfo(name = "Named") else PosterInfo(),
        createdAtMillis = now - hour,
        repliesTo = quotes.map(::PostId).toImmutableList(),
    )
}
