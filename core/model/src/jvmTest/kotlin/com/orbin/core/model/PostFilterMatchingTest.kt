package com.orbin.core.model

import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostFilterMatchingTest {
    private val post =
        Post(
            id = PostId(2),
            board = BoardId("g"),
            threadId = ThreadId(1),
            isOriginalPost = false,
            subject = "A [literal] title",
            comment = PostComment("", persistentListOf(PostNode.Text("Hello from the garden"))),
            poster =
                PosterInfo(
                    name = "Alice",
                    tripcode = "!trip",
                    posterId = "local-id",
                    countryCode = "GB",
                    countryName = "United Kingdom",
                ),
        )

    @Test
    fun textRulesDistinguishKeywordsRegexAndInvalidRegexFallback() {
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.TEXT, "[literal]")))
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.TEXT, "hello.*garden", regex = true)))
        assertFalse(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.TEXT, "hello.*garden")))
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.TEXT, "[literal", regex = true)))
        assertFalse(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.TEXT, "  ", regex = true)))
    }

    @Test
    fun identityRulesMatchOnlyTheRequestedPosterField() {
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.NAME, "alice")))
        assertFalse(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.NAME, "Ali")))
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.TRIPCODE, "!trip")))
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.COUNTRY, "gb")))
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.COUNTRY, "United Kingdom")))
        assertFalse(
            post.copy(poster = PosterInfo()).matchesUserPostFilter(PostFilterRule(PostFilterKind.COUNTRY, "GB")),
        )
    }

    @Test
    fun highlightRulesPopulateHighlightReasonWithoutHiding() {
        val filters =
            UserContentFilters(
                postRules =
                    listOf(
                        PostFilterRule(
                            PostFilterKind.TEXT,
                            "hello.*garden",
                            regex = true,
                            action = PostFilterAction.HIGHLIGHT,
                        ),
                    ),
            )
        assertEquals(null, filters.reasonFor(post))
        assertEquals("Highlighted · hello.*garden", filters.highlightReasonFor(post))
    }

    @Test
    fun threadPatternsInspectOnlyTheOpeningPostsTitleAndComment() {
        val thread = CatalogThread(ThreadKey(ProviderId("fourchan"), post.board, post.threadId), post, ThreadStats())
        assertTrue(thread.matchesUserThreadPatterns(listOf("hello.*garden")))
        assertTrue(thread.matchesUserThreadPatterns(listOf("[literal")))
        assertFalse(thread.matchesUserThreadPatterns(listOf("Alice")))
        assertFalse(thread.matchesUserThreadPatterns(listOf("")))
    }

    @Test
    fun posterIdAndFileTypeFiltersMatchExpectedPosts() {
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.POSTER_ID, "LOCAL-ID")))
        assertFalse(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.POSTER_ID, "other-id")))

        // Post with no attachments matches "text" only
        assertTrue(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "text")))
        assertFalse(post.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "image")))

        fun withAttachment(
            ext: String,
            type: MediaType,
        ) = post.copy(
            attachments =
                persistentListOf(
                    MediaAttachment(
                        id = "1",
                        originalFileName = "file.$ext",
                        extension = ".$ext",
                        type = type,
                        sourceUrl = "https://example.invalid/$ext",
                        thumbnailUrl = "https://example.invalid/t_$ext",
                    ),
                ),
        )

        val imagePost = withAttachment("jpg", MediaType.IMAGE)
        val gifPost = withAttachment("gif", MediaType.ANIMATED_IMAGE)
        val webmPost = withAttachment("webm", MediaType.VIDEO)
        val mp4Post = withAttachment("mp4", MediaType.VIDEO)

        assertTrue(imagePost.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "image")))
        assertFalse(imagePost.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "text")))
        assertTrue(gifPost.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "gif")))
        assertTrue(webmPost.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "webm")))
        assertTrue(webmPost.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "video")))
        assertTrue(mp4Post.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "video")))
        assertFalse(mp4Post.matchesUserPostFilter(PostFilterRule(PostFilterKind.FILE_TYPE, "webm")))
    }

    @Test
    fun expiredFilterRulesAreSkippedAndHiddenCountsTrackPerRule() {
        val expired = PostFilterRule(PostFilterKind.POSTER_ID, "local-id", expiresAtEpochMillis = 1_000L)
        val active = PostFilterRule(PostFilterKind.POSTER_ID, "local-id", expiresAtEpochMillis = 5_000L)
        val textRule = PostFilterRule(PostFilterKind.TEXT, "other-body")

        assertFalse(post.matchesUserPostFilter(expired, nowEpochMillis = 1_000L))
        assertTrue(post.matchesUserPostFilter(active, nowEpochMillis = 4_999L))

        val post2 =
            post.copy(
                id = PostId(3),
                poster = PosterInfo(posterId = "someone-else"),
                comment = PostComment("", persistentListOf(PostNode.Text("other-body"))),
            )
        val post3 =
            post.copy(
                id = PostId(4),
                poster = PosterInfo(posterId = "clean"),
                comment = PostComment("", persistentListOf(PostNode.Text("clean"))),
            )

        val filters = UserContentFilters(listOf(expired, active, textRule), nowEpochMillis = 2_000L)
        val counts = filters.hiddenCountsByRule(listOf(post, post2, post3))

        assertEquals(null, counts[expired])
        assertEquals(1, counts[active])
        assertEquals(1, counts[textRule])
    }
}
