package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.InlineStyle
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderMetadata
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The native reader's thread order, times, unread marks, share address and body styling. */
class ApolloRecordMappingTest {
    private val key = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(1))

    @Test
    fun repliesSitUnderThePostTheyQuoteAndNestByDepth() {
        val posts = listOf(post(1), post(2, 1), post(3, 1), post(4, 2), post(5, 4))

        val rows = apolloThreadRows(posts, "site/g/1")

        assertEquals(listOf(1L, 2L, 4L, 5L, 3L), rows.map { it.post.id.value })
        assertEquals(listOf(0, 0, 1, 2, 0), rows.map { it.depth })
    }

    @Test
    fun relativeTimeCoversEachUnitAndBlanksUnknownTimes() {
        val now = 1_000_000_000_000L
        val minute = 60_000L
        assertEquals("", apolloRelativeTime(0L, now))
        assertEquals("now", apolloRelativeTime(now, now))
        assertEquals("5m", apolloRelativeTime(now - 5 * minute, now))
        assertEquals("3h", apolloRelativeTime(now - 3 * 60 * minute, now))
        assertEquals("2d", apolloRelativeTime(now - 2 * 1_440 * minute, now))
        assertEquals("4w", apolloRelativeTime(now - 28 * 1_440 * minute, now))
        assertEquals("1y", apolloRelativeTime(now - 400 * 1_440 * minute, now))
    }

    @Test
    fun onlyPostsAfterARecordedVisitAreUnread() {
        assertFalse(apolloPostIsUnread(9, ThreadMemory(key)))
        val visited = ThreadMemory(key, knownPostIds = setOf(7, 8))
        assertFalse(apolloPostIsUnread(8, visited))
        assertTrue(apolloPostIsUnread(9, visited))
    }

    @Test
    fun shareAddressFollowsTheSiteEngine() {
        val fourchan = ProviderMetadata(ProviderId("x"), "X", "https://x.org/", engine = EngineKind.FOURCHAN)
        val vichan = ProviderMetadata(ProviderId("y"), "Y", "https://y.org", engine = EngineKind.VICHAN)
        assertEquals("https://x.org/g/thread/1", apolloThreadWebUrl(fourchan, key))
        assertEquals("https://y.org/g/res/1.html", apolloThreadWebUrl(vichan, key))
    }

    @Test
    fun richTextMarksQuotesGreentextAndLinks() {
        val comment =
            PostComment(
                raw = "",
                nodes =
                    persistentListOf(
                        PostNode.QuoteLink(PostId(12)),
                        PostNode.LineBreak,
                        PostNode.Styled(InlineStyle.GREENTEXT, persistentListOf(PostNode.Text(">be me"))),
                        PostNode.LineBreak,
                        PostNode.Text("see https://example.org."),
                    ),
            )

        val rich = apolloRichText(comment)

        assertEquals(">>12\n>be me\nsee https://example.org.", rich.text)
        assertEquals(
            listOf(
                ApolloTextSpan(0, 4, "quote", "12"),
                ApolloTextSpan(5, 6, "greentext", null),
                ApolloTextSpan(16, 19, "link", "https://example.org"),
            ),
            rich.spans,
        )
    }

    private fun post(
        id: Long,
        vararg quotes: Long,
    ) = Post(
        id = PostId(id),
        board = BoardId("g"),
        threadId = ThreadId(1),
        isOriginalPost = id == 1L,
        repliesTo = quotes.map(::PostId).toImmutableList(),
    )
}
