package com.orbin.presentation.immersive

import com.orbin.core.model.CardAutoplayMode
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.flags.ScreenFlags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImmersivePolicyTest {
    @Test
    fun flagStaysOff() {
        assertFalse(ScreenFlags.IMMERSIVE)
    }

    @Test
    fun phoneFillsTheWindowAndAWideWindowCentresAPhoneColumn() {
        val phone = immersiveFrame(390, 800)
        assertEquals(390, phone.columnWidthDp)
        assertFalse(phone.panel)
        val wide = immersiveFrame(1024, 800)
        assertEquals(390, wide.columnWidthDp)
        assertEquals(wide.columnStartDp, wide.panelWidthDp)
        assertTrue(wide.panel)
        assertEquals(1024, wide.columnStartDp + wide.columnWidthDp + wide.panelWidthDp)
    }

    @Test
    fun scaleClampsAndKeysSwapInRightToLeft() {
        assertEquals(IMMERSIVE_MAX_SCALE, clampImmersiveScale(1.5f, 4f))
        assertEquals(IMMERSIVE_MIN_SCALE, clampImmersiveScale(1f, 0.2f))
        assertTrue(horizontalKeyMovesForward(keyRight = true, rtl = false))
        assertFalse(horizontalKeyMovesForward(keyRight = true, rtl = true))
        assertTrue(horizontalKeyMovesForward(keyRight = false, rtl = true))
    }

    @Test
    fun videoPlaysMutedOnlyWhenAutoplayAllowsAndASpoilerNeverDoes() {
        val clip = media("clip", FeedMediaKind.Video)
        val session =
            ImmersiveSession(
                posts = listOf(post(1, listOf(clip))),
                autoplay = CardAutoplayMode.ALWAYS,
                metered = true,
                dataSaver = true,
            )
        val playing = session.playback()
        assertTrue(playing.active)
        assertTrue(playing.muted)
        assertEquals(IMMERSIVE_RATE, playing.rate)
        assertTrue(playing.looping)
        assertEquals("https://example.test/clip", playing.sourceUrl)
        val covered = session.copy(posts = listOf(post(1, listOf(clip.copy(spoiler = true)))))
        assertFalse(covered.playback().active)
        assertNull(covered.playback().sourceUrl)
        val waiting = session.copy(autoplay = CardAutoplayMode.WIFI_ONLY)
        assertFalse(waiting.playback().active)
    }

    @Test
    fun holdDoublesTheRateOnlyWhileTheVideoIsPlaying() {
        val session =
            ImmersiveSession(
                posts = listOf(post(1, listOf(media("clip", FeedMediaKind.Video)))),
                autoplay = CardAutoplayMode.ALWAYS,
                fast = true,
            )
        assertEquals(IMMERSIVE_FAST_RATE, session.playback().rate)
        assertEquals(IMMERSIVE_RATE, session.copy(paused = true).playback().rate)
    }

    @Test
    fun decodeWindowIsTheCurrentFileAndOneNeighbourUnlessTheNetworkIsLimited() {
        val first = post(1, listOf(media("a"), media("b"), media("c", spoiler = true)))
        val second = post(2, listOf(media("d", FeedMediaKind.Video)))
        val session =
            ImmersiveSession(
                posts = listOf(first, second),
                index = 0,
                fileIndex = 1,
                dataSaver = false,
                metered = false,
            )
        val urls = session.decodePlan().map { it.fileId }
        assertEquals(listOf("a", "b", "d"), urls)
        assertTrue(
            session
                .copy(dataSaver = true)
                .decodePlan()
                .map { it.fileId } == listOf("b"),
        )
        assertTrue(
            session
                .copy(metered = true)
                .decodePlan()
                .single()
                .fileId == "b",
        )
    }

    @Test
    fun storiesAdvanceOnlyForImagesAndGifsWhenTheReaderAllowsIt() {
        val image = ImmersiveSession(posts = listOf(post(1, listOf(media("still")))), autoAdvance = true)
        assertEquals(IMMERSIVE_STORY_DWELL_MS, image.storyDwell())
        val gif = image.copy(posts = listOf(post(1, listOf(media("gif", FeedMediaKind.Gif)))))
        assertEquals(IMMERSIVE_STORY_DWELL_MS, gif.storyDwell())
        assertNull(image.copy(posts = listOf(post(1, listOf(media("clip", FeedMediaKind.Video))))).storyDwell())
        assertNull(image.copy(reduceMotion = true).storyDwell())
        assertNull(image.copy(paused = true).storyDwell())
        assertNull(image.copy(autoAdvance = false).storyDwell())
        val covered = image.copy(posts = listOf(post(1, listOf(media("still", spoiler = true)))))
        assertNull(covered.storyDwell())
    }
}
