package com.orbin.presentation.catalog

import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaFilter
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import kotlinx.collections.immutable.toPersistentList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogFilterTest {
    @Test
    fun anUnfilteredCatalogKeepsEveryThread() {
        val shown = presentCatalog(sample(), CatalogPresentation())
        assertEquals(listOf(1L, 2L, 3L), shown.map { it.key.thread.value })
    }

    @Test
    fun videosOnlyDropsThreadsWhoseOpeningPostHasNoVideo() {
        val shown = presentCatalog(sample(), CatalogPresentation(mediaFilter = MediaFilter.VIDEOS))
        assertEquals(listOf(1L), shown.map { it.key.thread.value })
        assertEquals(
            listOf("webm"),
            shown
                .single()
                .originalPost.attachments
                .map { it.id },
        )
    }

    @Test
    fun imagesOnlyKeepsImageThreadsAndStripsTheirVideos() {
        val shown = presentCatalog(sample(), CatalogPresentation(mediaFilter = MediaFilter.IMAGES))
        assertEquals(listOf(1L, 2L), shown.map { it.key.thread.value })
        assertEquals(
            listOf("jpg"),
            shown
                .first()
                .originalPost.attachments
                .map { it.id },
        )
    }

    @Test
    fun mediaScrollingOffExposesOnlyTheFirstAttachment() {
        val shown = presentCatalog(sample(), CatalogPresentation(mediaScroll = false))
        assertEquals(
            listOf("webm"),
            shown
                .first()
                .originalPost.attachments
                .map { it.id },
        )
    }

    @Test
    fun aHiddenPatternAndHiddenStickiesLeaveTheRest() {
        val rows =
            listOf(
                thread(1).copy(stats = ThreadStats(isSticky = true)),
                thread(2, subject = "Garden conversation"),
                thread(3),
            )
        val shown =
            presentCatalog(
                rows,
                CatalogPresentation(
                    hiddenThreadPatterns = listOf("garden.*conversation"),
                    showStickyThreads = false,
                ),
            )
        assertEquals(listOf(3L), shown.map { it.key.thread.value })
    }

    @Test
    fun aBlankQueryMatchesEveryThreadAndAMissMatchesNone() {
        assertTrue(thread(1).matchesQuery("  "))
        assertEquals(false, thread(1, subject = "Sea").matchesQuery("garden quiet"))
    }

    private fun sample(): List<CatalogThread> =
        listOf(
            thread(
                1,
                attachments =
                    listOf(
                        file("webm", MediaType.VIDEO),
                        file("jpg", MediaType.IMAGE),
                    ),
            ),
            thread(2, attachments = listOf(file("png", MediaType.IMAGE))),
            thread(3),
        )

    private fun thread(
        id: Long,
        subject: String = "Thread $id",
        attachments: List<MediaAttachment> = emptyList(),
    ) = CatalogThread(
        key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(id)),
        originalPost =
            Post(
                id = PostId(id),
                board = BoardId("g"),
                threadId = ThreadId(id),
                isOriginalPost = true,
                subject = subject,
                attachments = attachments.toPersistentList(),
            ),
        stats = ThreadStats(replyCount = 3),
    )

    private fun file(
        id: String,
        type: MediaType,
    ) = MediaAttachment(
        id = id,
        originalFileName = "$id.file",
        extension = "file",
        type = type,
        sourceUrl = "https://example.org/$id",
        thumbnailUrl = "https://example.org/$id/t",
    )
}
