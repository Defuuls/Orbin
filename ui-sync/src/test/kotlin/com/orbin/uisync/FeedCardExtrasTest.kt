package com.orbin.uisync

import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.components.SyncFeedItem
import com.orbin.uisync.components.VisibleFeedRow
import com.orbin.uisync.components.pickInlinePlayingPost
import com.orbin.uisync.components.scrolledPastUnread
import org.junit.Test

class FeedCardExtrasTest {
    private fun item(
        id: String,
        read: Boolean = false,
    ) = SyncFeedItem(
        id = id,
        boardCode = "g",
        siteLabel = "site",
        title = id,
        excerpt = "",
        authorLabel = "Anonymous",
        timeLabel = "now",
        replyCount = 0,
        fileCount = 0,
        isRead = read,
    )

    @Test
    fun theFirstMostlyShownCardWithMediaPlays() {
        val rows =
            listOf(
                // Mostly scrolled off the top: 30 of 100 px shown.
                VisibleFeedRow("a", hasMedia = true, top = -70, bottom = 30),
                VisibleFeedRow("b", hasMedia = false, top = 40, bottom = 140),
                VisibleFeedRow("c", hasMedia = true, top = 150, bottom = 250),
                VisibleFeedRow("d", hasMedia = true, top = 260, bottom = 360),
            )
        assertThat(pickInlinePlayingPost(rows, viewportTop = 0, viewportBottom = 400)).isEqualTo("c")
    }

    @Test
    fun nothingPlaysWhenNoCardWithMediaIsMostlyOnScreen() {
        val rows =
            listOf(
                VisibleFeedRow("a", hasMedia = false, top = 0, bottom = 200),
                VisibleFeedRow("b", hasMedia = true, top = 300, bottom = 600),
            )
        assertThat(pickInlinePlayingPost(rows, viewportTop = 0, viewportBottom = 400)).isNull()
        assertThat(pickInlinePlayingPost(emptyList(), viewportTop = 0, viewportBottom = 400)).isNull()
    }

    @Test
    fun onlyUnreadPostsAboveTheFirstVisibleOneAreMarked() {
        val items = listOf(item("a"), item("b", read = true), item("c"), item("d"))
        assertThat(scrolledPastUnread(items, firstVisibleIndex = 3, reported = emptySet()))
            .containsExactly("a", "c")
            .inOrder()
    }

    @Test
    fun aPostIsMarkedOnceAndOutOfRangeIndicesAreSafe() {
        val items = listOf(item("a"), item("b"))
        assertThat(scrolledPastUnread(items, firstVisibleIndex = 5, reported = setOf("a"))).containsExactly("b")
        assertThat(scrolledPastUnread(items, firstVisibleIndex = -1, reported = emptySet())).isEmpty()
        assertThat(scrolledPastUnread(items, firstVisibleIndex = 0, reported = emptySet())).isEmpty()
    }
}
