package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The native feed honors the same content settings as the Orbin Plus catalog. */
class NativeFeedFilteringTest {
    private val safe = Board(BoardId("g"), "Technology")
    private val adult = Board(BoardId("b"), "Random", isNsfw = true)

    @Test
    fun nsfwHideRemovesNsfwAndUnknownBoardsOnly() {
        val hidden = AppSettings(hideNsfwBoards = true)
        val threads = listOf(thread(1, "Hello"))

        assertEquals(emptyList(), nativeFeedThreads(adult, threads, hidden))
        assertEquals(emptyList(), nativeFeedThreads(null, threads, hidden))
        assertEquals(threads, nativeFeedThreads(safe, threads, hidden))
        assertEquals(threads, nativeFeedThreads(adult, threads, AppSettings()))
        assertFalse(nativeShowsBoard(adult, hidden))
        assertTrue(nativeShowsBoard(safe, hidden))
    }

    @Test
    fun threadFiltersAndStickySettingApply() {
        val sticky = thread(2, "Rules", sticky = true)
        val keep = thread(3, "Keyboards")
        val drop = thread(4, "Spoilers for the finale")
        val settings = AppSettings(showStickyThreads = false, hiddenThreadPatterns = listOf("spoiler"))

        assertEquals(listOf(keep), nativeFeedThreads(safe, listOf(sticky, keep, drop), settings))
    }

    private fun thread(
        id: Long,
        subject: String,
        sticky: Boolean = false,
    ) = CatalogThread(
        key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(id)),
        originalPost = Post(PostId(id), BoardId("g"), ThreadId(id), isOriginalPost = true, subject = subject),
        stats = ThreadStats(isSticky = sticky),
    )
}
