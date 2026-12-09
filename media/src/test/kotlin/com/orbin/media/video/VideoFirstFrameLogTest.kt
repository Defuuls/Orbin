package com.orbin.media.video

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VideoFirstFrameLogTest {
    @Test
    fun preparedPlayOpensTheVideoFirstFrameSection() {
        val log = VideoFirstFrameLog()

        val request = log.onPlayRequested("clip", prepared = true, nowNs = 0L)

        assertThat(request.section).isEqualTo(PREPARED_SECTION)
        assertThat(request.endPrevious).isFalse()
    }

    @Test
    fun unpreparedPlayUsesASeparateSection() {
        val log = VideoFirstFrameLog()

        val request = log.onPlayRequested("clip", prepared = false, nowNs = 0L)

        assertThat(request.section).isEqualTo(UNPREPARED_SECTION)
    }

    @Test
    fun firstFrameIsRecordedOncePerClip() {
        val log = VideoFirstFrameLog()
        log.onPlayRequested("clip", prepared = true, nowNs = 0L)
        log.markArmed()

        assertThat(log.onFirstFrame(2_000_000L)).isTrue()
        assertThat(log.samples().single().durationMs).isEqualTo(2.0)
        assertThat(log.onPlayRequested("clip", prepared = true, nowNs = 5L).section).isNull()
        assertThat(log.onFirstFrame(9L)).isFalse()
    }

    @Test
    fun aNewClipClosesAnArmedSection() {
        val log = VideoFirstFrameLog()
        log.onPlayRequested("first", prepared = true, nowNs = 0L)
        log.markArmed()

        val next = log.onPlayRequested("second", prepared = true, nowNs = 1L)

        assertThat(next.endPrevious).isTrue()
        assertThat(next.section).isEqualTo(PREPARED_SECTION)
    }

    @Test
    fun aPausedPreloadFrameDoesNotCloseThePlayingClip() {
        val log = VideoFirstFrameLog()
        log.onPlayRequested("playing", prepared = true, nowNs = 0L)
        log.markArmed()

        assertThat(log.onPresented("preload", 1_000_000L)).isNull()
        val close = log.onPresented("playing", 2_000_000L)

        assertThat(close).isNotNull()
        assertThat(close!!.section).isEqualTo(PREPARED_SECTION)
        assertThat(log.samples().single().clipId).isEqualTo("playing")
        assertThat(log.samples().single().durationMs).isEqualTo(2.0)
    }

    @Test
    fun preparedIdsAreIndependentOfTheInterval() {
        val log = VideoFirstFrameLog()

        assertThat(log.isPrepared("clip")).isFalse()
        log.markPrepared("clip")
        assertThat(log.isPrepared("clip")).isTrue()
    }
}
