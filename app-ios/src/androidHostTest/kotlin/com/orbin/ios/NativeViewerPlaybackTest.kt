package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeViewerPlaybackTest {
    @Test
    fun filesAreClassifiedByExtensionAndPostFlags() {
        assertEquals(NativeViewerMediaKind.WEBM, nativeViewerMediaKind("https://a/1.webm", isVideo = true))
        assertEquals(NativeViewerMediaKind.WEBM, nativeViewerMediaKind("https://a/1.WEBM?x=1", isVideo = false))
        assertEquals(NativeViewerMediaKind.VIDEO, nativeViewerMediaKind("https://a/1.mp4", isVideo = false))
        assertEquals(NativeViewerMediaKind.VIDEO, nativeViewerMediaKind("https://a/file", isVideo = true))
        assertEquals(NativeViewerMediaKind.ANIMATED_IMAGE, nativeViewerMediaKind("https://a/1.gif", isVideo = false))
        assertEquals(
            NativeViewerMediaKind.ANIMATED_IMAGE,
            nativeViewerMediaKind("https://a/1.png", isVideo = false, isAnimated = true),
        )
        assertEquals(NativeViewerMediaKind.AUDIO, nativeViewerMediaKind("https://a/1.mp3", isVideo = false))
        assertEquals(NativeViewerMediaKind.IMAGE, nativeViewerMediaKind("https://a/1.jpg#frag", isVideo = false))
    }

    @Test
    fun webMGoesToTheWebMPageOnlyWhereWebKitDecodesIt() {
        assertEquals(NativeViewerEngine.WEBM_PAGE, nativeViewerEngine(NativeViewerMediaKind.WEBM, true))
        assertEquals(NativeViewerEngine.CONVERTED_VIDEO, nativeViewerEngine(NativeViewerMediaKind.WEBM, false))
        assertEquals(NativeViewerEngine.SYSTEM_VIDEO, nativeViewerEngine(NativeViewerMediaKind.VIDEO, false))
        assertEquals(NativeViewerEngine.ANIMATED_IMAGE, nativeViewerEngine(NativeViewerMediaKind.ANIMATED_IMAGE, false))
        assertEquals(NativeViewerEngine.IMAGE, nativeViewerEngine(NativeViewerMediaKind.IMAGE, true))
    }

    @Test
    fun pagerIndexStaysInRangeAndDoesNotWrap() {
        assertEquals(0, nativeViewerClampIndex(-3, 4))
        assertEquals(3, nativeViewerClampIndex(9, 4))
        assertEquals(0, nativeViewerClampIndex(2, 0))
        assertEquals(2, nativeViewerPageStep(1, 1, 4))
        assertEquals(-1, nativeViewerPageStep(3, 1, 4))
        assertEquals(-1, nativeViewerPageStep(0, -1, 4))
    }

    @Test
    fun automaticRetriesBackOffThenStop() {
        assertEquals(800L, nativeViewerRetryDelayMillis(1))
        assertEquals(2_400L, nativeViewerRetryDelayMillis(2))
        assertEquals(-1L, nativeViewerRetryDelayMillis(3))
        assertEquals(-1L, nativeViewerRetryDelayMillis(0))
    }

    @Test
    fun autoplayMuteAndLoopFollowSettings() {
        assertTrue(nativeViewerStartsMuted(startMutedSetting = true, sessionMuted = false))
        assertTrue(nativeViewerStartsMuted(startMutedSetting = false, sessionMuted = true))
        assertFalse(nativeViewerStartsMuted(startMutedSetting = false, sessionMuted = false))
        assertTrue(nativeViewerAutoplays(autoplaySetting = true, covered = false))
        assertFalse(nativeViewerAutoplays(autoplaySetting = true, covered = true))
        assertFalse(nativeViewerAutoplays(autoplaySetting = false, covered = false))
        assertTrue(nativeViewerLoops(loopSetting = true, autoAdvance = false))
        assertFalse(nativeViewerLoops(loopSetting = true, autoAdvance = true))
    }

    @Test
    fun horizontalDragOnVideoScrubsAndDownwardOnFirstFileCloses() {
        assertEquals(NativeViewerDrag.SCRUB, nativeViewerDrag(80f, 10f, isVideo = true, zoomed = false, pageIndex = 2))
        assertEquals(NativeViewerDrag.NONE, nativeViewerDrag(80f, 10f, isVideo = false, zoomed = false, pageIndex = 2))
        assertEquals(NativeViewerDrag.CLOSE, nativeViewerDrag(5f, 90f, isVideo = false, zoomed = false, pageIndex = 0))
        assertEquals(NativeViewerDrag.PAGE, nativeViewerDrag(5f, 90f, isVideo = false, zoomed = false, pageIndex = 1))
        assertEquals(NativeViewerDrag.PAGE, nativeViewerDrag(5f, -90f, isVideo = true, zoomed = false, pageIndex = 0))
        assertEquals(NativeViewerDrag.PAN, nativeViewerDrag(80f, 10f, isVideo = false, zoomed = true, pageIndex = 0))
        assertTrue(nativeViewerCloseCommits(dy = 150f, velocityY = 0f))
        assertFalse(nativeViewerCloseCommits(dy = 40f, velocityY = 100f))
    }

    @Test
    fun scrubMovesProportionallyAndStaysInTheClip() {
        assertEquals(50.0, nativeViewerScrubTarget(20.0, dx = 150f, width = 300f, durationSeconds = 60.0))
        assertEquals(0.0, nativeViewerScrubTarget(5.0, dx = -300f, width = 300f, durationSeconds = 60.0))
        assertEquals(60.0, nativeViewerScrubTarget(50.0, dx = 300f, width = 300f, durationSeconds = 60.0))
        assertEquals(145.0, nativeViewerScrubTarget(100.0, dx = 150f, width = 300f, durationSeconds = 600.0))
    }

    @Test
    fun speedsAreReadByIndex() {
        assertEquals(nativeViewerSpeeds.size, nativeViewerSpeedCount())
        assertEquals(nativeViewerSpeeds, (0 until nativeViewerSpeedCount()).map(::nativeViewerSpeedAt))
        assertEquals(1f, nativeViewerSpeedAt(-1))
    }
}
