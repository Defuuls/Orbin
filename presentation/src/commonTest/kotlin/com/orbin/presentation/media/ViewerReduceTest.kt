package com.orbin.presentation.media

import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ViewerReduceTest {
    @Test
    fun doubleTapZoomsToTwoAndBackToFitFromAnyZoom() {
        assertEquals(ViewerMetrics.DOUBLE_TAP_SCALE, doubleTapScale(ViewerMetrics.FIT_SCALE))
        assertEquals(ViewerMetrics.FIT_SCALE, doubleTapScale(ViewerMetrics.DOUBLE_TAP_SCALE))
        assertEquals(ViewerMetrics.FIT_SCALE, doubleTapScale(1.4f))
    }

    @Test
    fun zoomIntentsDoNotSaveAndDoNotZoomVideo() {
        val image = reduceViewer(ViewerState(), ViewerIntent.ToggleZoom, listOf(file(ViewerKind.Image)))
        assertEquals(ViewerMetrics.DOUBLE_TAP_SCALE, image.scale)
        val back = reduceViewer(image, ViewerIntent.ToggleZoom, listOf(file(ViewerKind.Image)))
        assertEquals(ViewerMetrics.FIT_SCALE, back.scale)
        val video = reduceViewer(ViewerState(), ViewerIntent.ZoomIn, listOf(file(ViewerKind.Video)))
        assertEquals(ViewerMetrics.FIT_SCALE, video.scale)
        val audio = reduceViewer(ViewerState(), ViewerIntent.Pinch(3f), listOf(file(ViewerKind.Audio)))
        assertEquals(ViewerMetrics.FIT_SCALE, audio.scale)
    }

    @Test
    fun pagingDoesNotWrapAndDropsZoomOnTheNextFile() {
        val zoomed = ViewerState(index = 0, scale = ViewerMetrics.DOUBLE_TAP_SCALE)
        val files = listOf(file(ViewerKind.Image), file(ViewerKind.Gif, key = "b"))
        val next = reduceViewer(zoomed, ViewerIntent.Step(1), files)
        assertEquals(1, next.index)
        assertEquals(ViewerMetrics.FIT_SCALE, next.scale)
        assertEquals(1, reduceViewer(next, ViewerIntent.Step(1), files).index)
        assertEquals(0, reduceViewer(ViewerState(), ViewerIntent.Step(-1), files).index)
        assertFalse(pagingEnabled(ViewerMetrics.DOUBLE_TAP_SCALE))
        assertTrue(pagingEnabled(ViewerMetrics.FIT_SCALE))
    }

    @Test
    fun leftMovesTowardTheHigherIndexInRtl() {
        assertEquals(-1, horizontalDelta(towardLeft = true, rtl = false))
        assertEquals(1, horizontalDelta(towardLeft = false, rtl = false))
        assertEquals(1, horizontalDelta(towardLeft = true, rtl = true))
        assertEquals(-1, horizontalDelta(towardLeft = false, rtl = true))
    }

    @Test
    fun dismissCommitsOnDistanceOrAFastFling() {
        assertFalse(dismissCommits(95f, 0f))
        assertTrue(dismissCommits(96f, 0f))
        assertTrue(dismissCommits(10f, 901f))
        assertTrue(dismissCommits(-96f, 0f))
        assertFalse(dismissCommits(10f, 900f))
        assertEquals(1f, groundAlpha(0f))
        assertEquals(0f, groundAlpha(96f))
        assertEquals(0.5f, groundAlpha(48f))
    }

    @Test
    fun automaticRetryWaitsTwiceThenShowsTheFailure() {
        assertEquals(ViewerMetrics.RETRY_FIRST_MS, retryDelayMillis(1))
        assertEquals(ViewerMetrics.RETRY_SECOND_MS, retryDelayMillis(2))
        assertNull(retryDelayMillis(3))
        val waiting =
            reduceViewer(ViewerState(), ViewerIntent.LoadFailed("a", network = true), listOf(file(ViewerKind.Image)))
        assertEquals(ViewerLoad.Waiting, waiting.pageLoad("a").phase)
        assertTrue(waiting.pageLoad("a").network)
        val second = reduceViewer(waiting, ViewerIntent.LoadFailed("a", network = true), listOf(file(ViewerKind.Image)))
        assertEquals(ViewerLoad.Waiting, second.pageLoad("a").phase)
        val failed = reduceViewer(second, ViewerIntent.LoadFailed("a", network = false), listOf(file(ViewerKind.Image)))
        assertEquals(ViewerLoad.Failed, failed.pageLoad("a").phase)
        assertFalse(failed.pageLoad("a").network)
        val again = reduceViewer(failed, ViewerIntent.ManualRetry("a"), listOf(file(ViewerKind.Image)))
        assertEquals(ViewerLoad.Loading, again.pageLoad("a").phase)
        assertEquals(0, again.pageLoad("a").failures)
    }

    @Test
    fun revealSurvivesHidingTheChrome() {
        val revealed = reduceViewer(ViewerState(), ViewerIntent.Reveal("a"), listOf(file(ViewerKind.Image)))
        val hidden = reduceViewer(revealed, ViewerIntent.ToggleChrome, listOf(file(ViewerKind.Image)))
        assertFalse(hidden.chrome)
        assertTrue("a" in hidden.revealed)
        assertTrue(file(ViewerKind.Video, spoiler = true).spoilerCovered(emptySet()))
        assertFalse(file(ViewerKind.Video, spoiler = true).spoilerCovered(setOf("a")))
    }

    @Test
    fun videoAndAudioOpenTheExistingPlayer() {
        assertFalse(opensExistingPlayer(ViewerKind.Image))
        assertFalse(opensExistingPlayer(ViewerKind.Gif))
        assertTrue(opensExistingPlayer(ViewerKind.Video))
        assertTrue(opensExistingPlayer(ViewerKind.Audio))
        assertTrue(viewerZoomable(ViewerKind.Gif))
        assertFalse(viewerZoomable(ViewerKind.Audio))
    }

    @Test
    fun arrowsStartAt700AndShareNeedsALink() {
        assertFalse(showArrows(699))
        assertTrue(showArrows(700))
        assertFalse(canOfferShare(file(ViewerKind.Image).copy(url = "  ")))
        assertTrue(canOfferShare(file(ViewerKind.Image)))
        assertEquals("1 KB", viewerSizeLabel(1024))
        assertEquals("4×3", viewerDimensions(4, 3))
        assertNull(viewerDimensions(0, 3))
    }

    @Test
    fun attachmentKindsMapOntoViewerPages() {
        assertEquals(ViewerKind.Gif, attachment(MediaType.ANIMATED_IMAGE).toViewerFile("k").kind)
        assertEquals(ViewerKind.Video, attachment(MediaType.VIDEO).toViewerFile("k").kind)
        assertEquals(ViewerKind.Audio, attachment(MediaType.AUDIO).toViewerFile("k").kind)
        assertEquals(ViewerKind.Image, attachment(MediaType.UNKNOWN).toViewerFile("k").kind)
        val still = attachment(MediaType.IMAGE).toViewerFile("post/file")
        assertEquals("post/file", still.key)
        assertEquals("thumb.jpg", still.still)
        assertTrue(still.spoiler)
    }

    @Test
    fun aVideoOrAudioSourceIsNeverUsedAsTheStill() {
        assertEquals("thumb.jpg", viewerStill(ViewerKind.Video, "thumb.jpg", "clip.mp4"))
        assertEquals("", viewerStill(ViewerKind.Video, "", "clip.mp4"))
        assertEquals("", viewerStill(ViewerKind.Audio, "  ", "song.mp3"))
        assertEquals("shot.jpg", viewerStill(ViewerKind.Image, "", "shot.jpg"))
        assertEquals("loop.gif", viewerStill(ViewerKind.Gif, "", "loop.gif"))
        assertEquals("thumb.jpg", viewerStill(ViewerKind.Image, "thumb.jpg", "shot.jpg"))
    }

    @Test
    fun anAttachmentVideoWithNoThumbnailDrawsNoStillAndIsReadyAtOnce() {
        val video = attachment(MediaType.VIDEO).copy(thumbnailUrl = "").toViewerFile("k")
        assertEquals("", video.still)
        assertFalse(viewerDrawsStill(video))
        val withThumb = attachment(MediaType.VIDEO).toViewerFile("k")
        assertEquals("thumb.jpg", withThumb.still)
        assertTrue(viewerDrawsStill(withThumb))
        val image = attachment(MediaType.IMAGE).copy(thumbnailUrl = "").toViewerFile("k")
        assertEquals("https://example.com/shot.jpg", image.still)
        assertTrue(viewerDrawsStill(image))
        assertTrue(viewerDrawsStill(file(ViewerKind.Image).copy(still = "")))
    }

    @Test
    fun theFirstListAdoptsTheStartIndexAndKeepsReveal() {
        val controller = MediaViewerController(emptyList())
        controller.onIntent(ViewerIntent.Reveal("b"))
        controller.replaceFiles(listOf(file(ViewerKind.Image), file(ViewerKind.Image, key = "b")), start = 1)
        assertEquals(1, controller.state.value.index)
        assertTrue("b" in controller.state.value.revealed)
        controller.replaceFiles(listOf(file(ViewerKind.Image, key = "b")), start = 0)
        assertEquals(0, controller.state.value.index)
        assertTrue("b" in controller.state.value.revealed)
    }
}

private fun file(
    kind: ViewerKind,
    key: String = "a",
    spoiler: Boolean = false,
) = ViewerFile(
    key = key,
    name = "shot.jpg",
    url = "https://example.com/shot.jpg",
    still = "https://example.com/shot.jpg",
    width = 4,
    height = 3,
    sizeBytes = 1024,
    kind = kind,
    spoiler = spoiler,
)

private fun attachment(type: MediaType) =
    MediaAttachment(
        id = "1",
        originalFileName = "shot.jpg",
        extension = "jpg",
        type = type,
        sourceUrl = "https://example.com/shot.jpg",
        thumbnailUrl = "thumb.jpg",
        width = 4,
        height = 3,
        sizeBytes = 10,
        isSpoiler = true,
    )
