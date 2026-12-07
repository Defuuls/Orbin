package com.orbin.feature.thread

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.BoardId
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/**
 * Filtering reaches the replies a reader is actually looking at, not only the catalog: the
 * permanent child-abuse filter removes a reply, the reader's own keywords remove theirs, and
 * nothing else is hidden — Orbin is otherwise uncensored.
 */
class ReplyFilterReachTest {
    @Test
    fun `the permanent filter removes a reply even with no reader keywords`() {
        val filtered = thread().hidingMatches(tokens = emptySet())
        assertThat(filtered.replies.map { it.id.value }).doesNotContain(3L)
    }

    @Test
    fun `violent or shocking discussion is not filtered`() {
        val filtered = thread().hidingMatches(tokens = emptySet())
        assertThat(filtered.replies.map { it.id.value }).containsExactly(1L, 2L)
    }

    @Test
    fun `the reader's own hidden keywords still apply`() {
        val filtered = thread().hidingMatches(tokens = setOf("kettles"))
        assertThat(filtered.replies.map { it.id.value }).containsExactly(1L)
    }

    private fun thread(): Thread {
        val key = ThreadKey(ProviderId("p"), BoardId("g"), ThreadId(1))
        return Thread(
            key = key,
            originalPost = post(id = 0, comment = "A thread about kettles"),
            replies =
                listOf(
                    post(id = 1, comment = "a thread about murder and gore"),
                    post(id = 2, comment = "more on kettles"),
                    post(id = 3, comment = "trading cp links"),
                ).toImmutableList(),
            stats = ThreadStats(replyCount = 3, imageCount = 0),
        )
    }

    private fun post(
        id: Long,
        comment: String,
    ) = Post(
        id = PostId(id),
        board = BoardId("g"),
        threadId = ThreadId(1),
        isOriginalPost = id == 0L,
        comment = PostComment(raw = comment, nodes = persistentListOf()),
        poster = PosterInfo(),
        attachments = persistentListOf(),
    )
}
