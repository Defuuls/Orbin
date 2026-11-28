package com.orbin.core.reader.pulse

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.Clip
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedThreadSummary
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import org.junit.Test

private const val HOUR = 3_600_000L
private const val NOW = 100 * HOUR

class PulseLibraryTest {
    private fun key(
        no: Long,
        board: String = "g",
        provider: String = "p",
    ) = ThreadKey(ProviderId(provider), BoardId(board), ThreadId(no))

    private fun bookmark(
        no: Long,
        createdAt: Long = 1L,
        watched: Boolean = true,
        unread: Int = 0,
        provider: String = "p",
    ) = Bookmark(
        key = key(no, provider = provider),
        title = "thread $no",
        createdAtMillis = createdAt,
        isWatched = watched,
        lastSeenReplyCount = 0,
        latestReplyCount = unread,
    )

    @Test
    fun watchedThreadsWithNewRepliesComeFirstAndCarryTheirCount() {
        val lines =
            watchedLines(
                listOf(bookmark(1, createdAt = 50 * HOUR), bookmark(2, createdAt = 10 * HOUR, unread = 3)),
                NOW,
            )

        assertThat(lines.map { it.id }).containsExactly("t:p|g|2", "t:p|g|1").inOrder()
        assertThat(lines[0].unread).isTrue()
        assertThat(lines[0].trailing).isEqualTo("+3")
        assertThat(lines[1].unread).isFalse()
        assertThat(lines[1].trailing).isEmpty()
        assertThat(lines[1].age).isEqualTo("2d")
    }

    @Test
    fun threadsThatAreOnlyBookmarkedAreNotWatched() {
        assertThat(watchedLines(listOf(bookmark(1, watched = false)), NOW)).isEmpty()
    }

    @Test
    fun aThreadThatCannotBeAddressedHasNoLine() {
        assertThat(watchedLines(listOf(bookmark(1, provider = "a|b"), bookmark(2)), NOW).map { it.id })
            .containsExactly("t:p|g|2")
    }

    @Test
    fun theSameThreadTwiceKeepsOneLine() {
        assertThat(watchedLines(listOf(bookmark(1), bookmark(1)), NOW)).hasSize(1)
    }

    @Test
    fun savedThreadsShowTheirPostCountAndWhenTheyWereSaved() {
        val lines = savedLines(listOf(SavedThreadSummary(key(7), "kept", NOW - 3 * HOUR, postCount = 42)), NOW)

        assertThat(lines.single().trailing).isEqualTo("42")
        assertThat(lines.single().age).isEqualTo("3h")
        assertThat(lines.single().title).isEqualTo("kept")
        assertThat(lines.single().sub).isEqualTo("/g/")
    }

    @Test
    fun historyIsNewestFirst() {
        val lines =
            historyLines(
                listOf(
                    HistoryEntry(key(1), "old", lastVisitedMillis = 1 * HOUR),
                    HistoryEntry(key(2), "new", lastVisitedMillis = 90 * HOUR),
                ),
                NOW,
            )

        assertThat(lines.map { it.title }).containsExactly("new", "old").inOrder()
    }

    @Test
    fun aThreadWithNoTitleIsNamedByItsNumber() {
        val lines = savedLines(listOf(SavedThreadSummary(key(9), "  ", NOW, postCount = 1)), NOW)

        assertThat(lines.single().title).contains("9")
    }

    @Test
    fun clipsAreNewestFirstAndShowTheirLinkAndSource() {
        val lines =
            clipLines(
                listOf(
                    Clip("https://a.com/x", "a.com/x", "/g/ 1", 10 * HOUR),
                    Clip("https://b.com", "", "", 95 * HOUR),
                ),
                NOW,
            )

        assertThat(lines.map { it.id }).containsExactly("c:https://b.com", "c:https://a.com/x").inOrder()
        assertThat(lines[0].title).isEqualTo("https://b.com")
        assertThat(lines[1].sub).isEqualTo("https://a.com/x")
        assertThat(lines[1].trailing).isEqualTo("/g/ 1")
    }

    @Test
    fun aStoredClipWithAnUnsafeLinkIsNeverShown() {
        val unsafe = Clip("javascript:alert(1)", "x", "", NOW)
        val lines = clipLines(listOf(unsafe, Clip("https://ok.com", "ok", "", NOW)), NOW)

        assertThat(lines.map { it.id }).containsExactly("c:https://ok.com")
    }

    @Test
    fun noItemsGiveNoLines() {
        assertThat(watchedLines(emptyList(), NOW)).isEmpty()
        assertThat(savedLines(emptyList(), NOW)).isEmpty()
        assertThat(historyLines(emptyList(), NOW)).isEmpty()
        assertThat(clipLines(emptyList(), NOW)).isEmpty()
    }
}
