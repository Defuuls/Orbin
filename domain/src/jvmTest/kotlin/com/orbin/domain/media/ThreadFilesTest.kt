package com.orbin.domain.media

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.ThreadMemory
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadFilesTest {
    private val key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(1))

    private fun file(
        name: String,
        id: String = "reused",
    ) = MediaAttachment(id, name, "jpg", MediaType.IMAGE, "https://example.test/$name.jpg", "")

    private fun post(
        id: Long,
        text: String = "Reply",
        parent: Long? = null,
        files: List<MediaAttachment> = listOf(file("f$id")),
        posterId: String? = null,
    ) = Post(
        id = PostId(id),
        board = key.board,
        threadId = key.thread,
        isOriginalPost = id == 1L,
        comment = PostComment("", persistentListOf(PostNode.Text(text))),
        poster = PosterInfo(posterId = posterId),
        attachments = files.toImmutableList(),
        repliesTo = parent?.let { persistentListOf(PostId(it)) } ?: persistentListOf(),
    )

    private fun thread(vararg replies: Post) =
        Thread(key, post(1, "Opening", files = emptyList()), replies.toList().toImmutableList())

    private fun Thread.viewable(
        memory: ThreadMemory = ThreadMemory(key),
        settings: AppSettings = AppSettings(),
        revealed: Set<Long> = emptySet(),
    ): Set<Int> = viewableFileIndices(viewerFiles(), settings, memory, revealed.mapTo(HashSet()) { PostId(it) })

    // Numbering

    @Test
    fun filesAreNumberedInPostOrderAndKeyedByPostIdAndSource() {
        val files = thread(post(2, files = listOf(file("a"), file("b"))), post(3)).viewerFiles()

        assertEquals(listOf(0, 1, 2), files.map { it.index })
        assertEquals(listOf(PostId(2), PostId(2), PostId(3)), files.map { it.postId })
        assertEquals(
            listOf(
                "fourchan/g/1/2/file/reused/https://example.test/a.jpg#0",
                "fourchan/g/1/2/file/reused/https://example.test/b.jpg#0",
                "fourchan/g/1/3/file/reused/https://example.test/f3.jpg#0",
            ),
            files.map { it.key },
        )
        assertEquals(listOf(0, 1, 0), files.map { it.offset })
    }

    @Test
    fun aKeyDoesNotMoveWhenARefreshDropsAnEarlierFileOfThePost() {
        val before = thread(post(2, files = listOf(file("a"), file("b")))).viewerFiles()
        val after = thread(post(2, files = listOf(file("b")))).viewerFiles()

        assertEquals(before.last().key, after.single().key)
    }

    @Test
    fun keysStayUniqueWhenAnEngineReusesAttachmentIdsAndUrls() {
        val same = file("same")
        val files = thread(post(2, files = listOf(same, same)), post(3, files = listOf(same))).viewerFiles()

        assertEquals(3, files.map { it.key }.toSet().size)
    }

    @Test
    fun theSameNumbersOnAnotherSiteNeverShareAKey() {
        val here = thread(post(2)).viewerFiles().single().key
        val elsewhere =
            Thread(key.copy(provider = ProviderId("bbwchan")), post(1, files = emptyList()), persistentListOf(post(2)))
                .viewerFiles()
                .single()
                .key

        assertTrue(here != elsewhere)
    }

    // Permanent filter: never listed, never revealed, and the numbering closes the gap

    @Test
    fun aCaughtPostIsLeftOutWithAllItsFilesAndLaterFilesKeepConsecutiveNumbers() {
        val files = thread(post(2), post(3, "cp", files = listOf(file("x"), file("y"))), post(4)).viewerFiles()

        assertEquals(listOf(PostId(2), PostId(4)), files.map { it.postId })
        assertEquals(listOf(0, 1), files.map { it.index })
    }

    @Test
    fun aCaughtFileNameLeavesOutItsPost() {
        val files = thread(post(2, files = listOf(file("fine"), file("cp")))).viewerFiles()

        assertEquals(emptyList<ThreadFile>(), files)
    }

    @Test
    fun aCaughtThreadListsNothing() {
        val caught = Thread(key, post(1, "cp"), persistentListOf(post(2)))

        assertEquals(emptyList<ThreadFile>(), caught.viewerFiles())
        assertEquals(emptySet<Int>(), caught.viewable())
    }

    @Test
    fun revealingACaughtPostDoesNotBringItsFilesBack() {
        val thread = thread(post(2, "cp"), post(3))

        assertEquals(setOf(0), thread.viewable(revealed = setOf(2)))
        assertEquals(PostId(3), thread.viewerFiles().single().postId)
    }

    // Reader visibility

    @Test
    fun nothingHiddenShowsEveryListedFile() {
        assertEquals(setOf(0, 1), thread(post(2), post(3, parent = 2)).viewable())
    }

    @Test
    fun aHiddenPostLeavesOutItsFilesAndInNestedLayoutItsReplies() {
        val thread = thread(post(2), post(3, parent = 2), post(4))
        val memory = ThreadMemory(key, hiddenPostIds = setOf(2))

        assertEquals(setOf(2), thread.viewable(memory))
        assertEquals(
            "Flat layout hides only the post itself",
            setOf(1, 2),
            thread.viewable(memory, AppSettings(threadLayout = ThreadLayout.FLAT)),
        )
    }

    @Test
    fun aHiddenPosterLeavesOutEveryPostWithThatId() {
        val thread = thread(post(2, posterId = "abc"), post(3, posterId = "abc"), post(4, posterId = "xyz"))

        assertEquals(setOf(2), thread.viewable(ThreadMemory(key, hiddenPosterIds = setOf("abc"))))
    }

    @Test
    fun aFilterRuleLeavesOutMatchingPosts() {
        val thread = thread(post(2, "garden tools"), post(3))
        val settings = AppSettings(postFilterRules = listOf(PostFilterRule(PostFilterKind.TEXT, "garden")))

        assertEquals(setOf(1), thread.viewable(settings = settings))
    }

    @Test
    fun aFoldedBranchLeavesOutItsRootAndRepliesButFlatFoldingKeepsTheReplies() {
        val thread = thread(post(2), post(3, parent = 2))
        val memory = ThreadMemory(key, foldedPaths = setOf("fourchan/g/1/2"))

        assertEquals(emptySet<Int>(), thread.viewable(memory))
        assertEquals(setOf(1), thread.viewable(memory, AppSettings(threadLayout = ThreadLayout.FLAT)))
    }

    @Test
    fun theOpenedPostIsShownEvenWhenHiddenOrInsideAFold() {
        val thread = thread(post(2), post(3, parent = 2))

        assertEquals(
            setOf(1),
            thread.viewable(ThreadMemory(key, foldedPaths = setOf("fourchan/g/1/2")), revealed = setOf(3)),
        )
        assertEquals(setOf(0, 1), thread.viewable(ThreadMemory(key, hiddenPostIds = setOf(2)), revealed = setOf(2)))
    }

    @Test
    fun hidingOnAnotherSiteDoesNotHideTheSamePostNumbersHere() {
        val thread = thread(post(2), post(3))
        val elsewhere = ThreadMemory(key.copy(provider = ProviderId("bbwchan")), hiddenPostIds = setOf(2, 3))

        assertEquals(setOf(0, 1), thread.viewable(elsewhere))
    }

    @Test
    fun visibilityReturnsIndicesFromTheListNotPositionsInTheFilteredResult() {
        val thread = thread(post(2), post(3), post(4))

        assertEquals(setOf(0, 2), thread.viewable(ThreadMemory(key, hiddenPostIds = setOf(3))))
    }

    @Test
    fun anEmptyListStaysEmpty() {
        assertEquals(emptySet<Int>(), thread(post(2, files = emptyList())).viewable())
    }

    @Test
    fun aThousandPostChainHidesTheWholeTailBelowAHiddenPost() {
        val chain = (2L..1_001L).map { id -> post(id, parent = (id - 1).takeIf { it > 1 }) }
        val thread = Thread(key, post(1, files = emptyList()), chain.toImmutableList())

        assertEquals(1_000, thread.viewable().size)
        assertEquals(1, thread.viewable(ThreadMemory(key, hiddenPostIds = setOf(3))).size)
    }
}
