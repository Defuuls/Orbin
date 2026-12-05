package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.ThreadStats
import com.orbin.core.model.withViolentMediaCovered
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderMetadata
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The records the native SwiftUI reader draws, built in shared Kotlin from the app's models. */
class NativeReaderPresentationTest {
    private val meta = ProviderMetadata(ProviderId("site"), "Site", "https://site.org", engine = EngineKind.FOURCHAN)
    private val now = 1_000_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun boardListMarksFavoritesAndListsNsfwBoards() {
        val boards = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("b"), "Random", isNsfw = true))

        val all = nativeBoardRecords(meta, boards, setOf(BoardId("g")))

        assertEquals(listOf("site/g", "site/b"), all.map { it.id })
        assertEquals(listOf(true, false), all.map { it.isFavorite })
        assertEquals("Site", all.first().siteLabel)
    }

    @Test
    fun feedsLoadOneBoardTheFollowedOnesOrTheSitesFirstBoardsForAll() {
        val g = Board(BoardId("g"), "Technology")
        val b = Board(BoardId("b"), "Random", isNsfw = true)
        val directory = listOf(b, g) + (1..8).map { Board(BoardId("x$it"), "X$it") }
        assertEquals(listOf(BoardId("v")), nativeFeedBoards("v", false, setOf(BoardId("g")), emptySet(), directory))
        assertEquals(listOf(BoardId("g")), nativeFeedBoards(null, false, setOf(BoardId("g")), emptySet(), directory))
        val all = nativeFeedBoards(null, true, emptySet(), emptySet(), directory)
        assertEquals(5, all.size)
        assertEquals(listOf(BoardId("b"), BoardId("g")), all.take(2))
    }

    @Test
    fun homeLoadsFollowedThenStarredBoardsOnce() {
        val directory = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("3"), "3DCG"))
        val g = BoardId("g")
        val three = BoardId("3")

        // A new reader has no follows: starring a board is what fills Home.
        assertEquals(listOf(three), nativeFeedBoards(null, false, emptySet(), setOf(three), directory))
        // Followed boards come first, and a board both followed and starred loads once.
        assertEquals(listOf(g, three), nativeFeedBoards(null, false, setOf(g), setOf(three, g), directory))
        assertEquals(emptyList(), nativeFeedBoards(null, false, emptySet(), emptySet(), directory))
        // A single board and All ignore follows and favorites.
        assertEquals(listOf(BoardId("v")), nativeFeedBoards("v", false, setOf(g), setOf(three), directory))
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
    fun feedRowsCarryTheOpeningVideoSoItPlaysFromItsThumbnail() {
        fun file(
            name: String,
            type: MediaType,
            spoiler: Boolean = false,
        ) = MediaAttachment(
            name,
            name,
            name.substringAfter('.'),
            type,
            "https://i.site.org/g/$name",
            "https://i.site.org/g/s-$name.jpg",
            isSpoiler = spoiler,
        )

        fun CatalogThread.withFile(file: MediaAttachment) =
            copy(originalPost = originalPost.copy(attachments = persistentListOf(file)))
        val threads =
            listOf(
                thread(1, subject = "Clip", comment = "").withFile(file("1.webm", MediaType.VIDEO)),
                thread(2, subject = "Movie", comment = "").withFile(file("2.mp4", MediaType.VIDEO, spoiler = true)),
                thread(3, subject = "Picture", comment = "").withFile(file("3.jpg", MediaType.IMAGE)),
                thread(4, subject = "Loop", comment = "").withFile(file("4.gif", MediaType.ANIMATED_IMAGE)),
                thread(5, subject = "Text", comment = ""),
            )

        val rows = nativeFeedRecords(meta, Board(BoardId("g"), "G"), threads, emptyMap(), AppSettings(), now)

        val webm = assertNotNull(rows[0].video)
        assertEquals("https://i.site.org/g/1.webm", webm.url)
        assertEquals(NativeViewerMediaKind.WEBM.name, webm.kind)
        assertEquals(1L, webm.postId)
        assertFalse(webm.isSpoiler)
        // A spoilered video plays from the feed behind the same cover the thread viewer uses.
        val spoiler = assertNotNull(rows[1].video)
        assertEquals(NativeViewerMediaKind.VIDEO.name, spoiler.kind)
        assertTrue(spoiler.isSpoiler)
        // Images, GIFs and text posts keep opening the thread.
        assertEquals(listOf(null, null, null), rows.drop(2).map { it.video })
        assertEquals("https://i.site.org/g/s-1.webm.jpg", rows[0].thumbnailUrl)
        assertEquals(listOf(false, true, false, false, false), rows.map { it.isCovered })
    }

    @Test
    fun aViolentLabelCoversTheFeedThumbnailAndEveryFileInTheThread() {
        val file =
            MediaAttachment(
                "f",
                "clip.mp4",
                "mp4",
                MediaType.VIDEO,
                "https://i.site.org/g/1.mp4",
                "https://i.site.org/g/1s.jpg",
            )
        val labelled =
            thread(1, subject = "Street fight compilation", comment = "")
                .let { it.copy(originalPost = it.originalPost.copy(attachments = persistentListOf(file))) }
        val plain =
            thread(2, subject = "Keyboards", comment = "")
                .let { it.copy(originalPost = it.originalPost.copy(attachments = persistentListOf(file))) }

        // The provider wrapper applies the cover; the native rows only report it.
        val rows =
            nativeFeedRecords(
                meta,
                Board(BoardId("g"), "G"),
                listOf(labelled.withViolentMediaCovered(), plain.withViolentMediaCovered()),
                emptyMap(),
                AppSettings(),
                now,
            )
        assertEquals(listOf(true, false), rows.map { it.isCovered })
        assertTrue(assertNotNull(rows[0].video).isSpoiler)

        val key = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(1))
        val op = post(1).copy(subject = "Fight thread", attachments = persistentListOf(file))
        val reply = post(2, 1).copy(attachments = persistentListOf(file))
        val loaded = Thread(key, op, persistentListOf(reply)).withViolentMediaCovered()
        val posts = nativePostRecords(key, loaded.allPosts, ThreadMemory(key), now)
        assertEquals(listOf(true, true), posts.map { it.isCovered })
        val uncovered = Thread(key, op.copy(subject = "Cars"), persistentListOf(reply)).withViolentMediaCovered(false)
        assertEquals(
            listOf(false, false),
            nativePostRecords(key, uncovered.allPosts, ThreadMemory(key), now).map {
                it.isCovered
            },
        )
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
