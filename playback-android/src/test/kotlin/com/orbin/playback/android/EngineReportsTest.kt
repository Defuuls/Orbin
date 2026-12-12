package com.orbin.playback.android

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.ExoPlaybackException
import com.google.common.truth.Truth.assertThat
import com.orbin.playback.EngineReport
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EngineReportsTest {
    private val reports = EngineReports()

    // Fri, 11 Dec 2026 23:00:00 GMT.
    private val now = 1_797_030_000_000L

    private fun http(
        code: Int,
        headers: Map<String?, List<String>> = emptyMap(),
    ) = InvalidResponseCodeException(
        code,
        "status",
        null,
        @Suppress("UNCHECKED_CAST") (headers as Map<String, List<String>>),
        DataSpec.Builder().setUri("http://127.0.0.1:1/t/a").build(),
        ByteArray(0),
    )

    private fun asPlayerError(cause: IOException): PlaybackException =
        ExoPlaybackException.createForSource(cause, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

    // State changes.

    @Test
    fun bufferingIsWaitingOnDataOnceUntilItLeaves() {
        assertThat(
            reports.playbackState(Player.STATE_BUFFERING, hasVideo = true),
        ).containsExactly(EngineReport.WaitingOnData)
        assertThat(reports.playbackState(Player.STATE_BUFFERING, hasVideo = true)).isEmpty()
    }

    @Test
    fun readyAfterBufferingIsBytesResumed() {
        reports.playbackState(Player.STATE_BUFFERING, hasVideo = true)
        assertThat(
            reports.playbackState(Player.STATE_READY, hasVideo = true),
        ).containsExactly(EngineReport.BytesResumed)
    }

    @Test
    fun readyFromIdleIsNotBytesResumed() {
        assertThat(reports.playbackState(Player.STATE_READY, hasVideo = true)).isEmpty()
    }

    @Test
    fun aStallAfterPlayingIsWaitingOnDataAgain() {
        reports.playbackState(Player.STATE_BUFFERING, hasVideo = true)
        reports.playbackState(Player.STATE_READY, hasVideo = true)
        assertThat(
            reports.playbackState(Player.STATE_BUFFERING, hasVideo = true),
        ).containsExactly(EngineReport.WaitingOnData)
        assertThat(
            reports.playbackState(Player.STATE_READY, hasVideo = true),
        ).containsExactly(EngineReport.BytesResumed)
    }

    @Test
    fun endedIsMediaEndedOnce() {
        reports.playbackState(Player.STATE_READY, hasVideo = true)
        assertThat(reports.playbackState(Player.STATE_ENDED, hasVideo = true)).containsExactly(EngineReport.MediaEnded)
        assertThat(reports.playbackState(Player.STATE_ENDED, hasVideo = true)).isEmpty()
    }

    @Test
    fun idleReportsNothing() {
        reports.playbackState(Player.STATE_BUFFERING, hasVideo = true)
        assertThat(reports.playbackState(Player.STATE_IDLE, hasVideo = true)).isEmpty()
        assertThat(
            reports.playbackState(Player.STATE_BUFFERING, hasVideo = true),
        ).containsExactly(EngineReport.WaitingOnData)
    }

    @Test
    fun anAudioOnlyClipThatIsReadyCountsAsItsFirstFrame() {
        reports.playbackState(Player.STATE_BUFFERING, hasVideo = false)
        assertThat(reports.playbackState(Player.STATE_READY, hasVideo = false))
            .containsExactly(EngineReport.BytesResumed, EngineReport.FirstFrame)
            .inOrder()
        reports.playbackState(Player.STATE_BUFFERING, hasVideo = false)
        assertThat(
            reports.playbackState(Player.STATE_READY, hasVideo = false),
        ).containsExactly(EngineReport.BytesResumed)
    }

    // First frame and duration.

    @Test
    fun onlyTheFirstRenderedFrameIsReported() {
        assertThat(reports.firstFrame()).containsExactly(EngineReport.FirstFrame)
        assertThat(reports.firstFrame()).isEmpty()
    }

    @Test
    fun durationIsReportedWhenKnownAndWhenItChanges() {
        assertThat(reports.duration(C.TIME_UNSET)).isEmpty()
        assertThat(reports.duration(-5)).isEmpty()
        assertThat(reports.duration(10_000)).containsExactly(EngineReport.Duration(10_000))
        assertThat(reports.duration(10_000)).isEmpty()
        assertThat(reports.duration(12_000)).containsExactly(EngineReport.Duration(12_000))
        assertThat(reports.duration(0)).containsExactly(EngineReport.Duration(0))
    }

    @Test
    fun afterPlayRepeatsWaitingOnDataOnlyWhileStillBuffering() {
        assertThat(reports.afterPlay()).isEmpty()
        reports.playbackState(Player.STATE_BUFFERING, hasVideo = true)
        assertThat(reports.afterPlay()).containsExactly(EngineReport.WaitingOnData)
        reports.playbackState(Player.STATE_READY, hasVideo = true)
        assertThat(reports.afterPlay()).isEmpty()
    }

    // Errors.

    @Test
    fun a429WithRetryAfterSecondsIsRateLimited() {
        val error = asPlayerError(http(429, mapOf("Retry-After" to listOf("7"))))
        assertThat(EngineReports.error(error, now)).isEqualTo(EngineReport.RateLimited(7_000))
    }

    @Test
    fun a429WithAnHttpDateIsTheWaitUntilThatDate() {
        val error = asPlayerError(http(429, mapOf("Retry-After" to listOf("Fri, 11 Dec 2026 23:00:30 GMT"))))
        assertThat(EngineReports.error(error, now)).isEqualTo(EngineReport.RateLimited(30_000))
    }

    @Test
    fun a429WithoutRetryAfterOrWithJunkHasNoHint() {
        assertThat(EngineReports.error(asPlayerError(http(429)), now)).isEqualTo(EngineReport.RateLimited(null))
        val junk = asPlayerError(http(429, mapOf("Retry-After" to listOf("later"))))
        assertThat(EngineReports.error(junk, now)).isEqualTo(EngineReport.RateLimited(null))
        val empty = asPlayerError(http(429, mapOf("Retry-After" to emptyList())))
        assertThat(EngineReports.error(empty, now)).isEqualTo(EngineReport.RateLimited(null))
    }

    @Test
    fun theRetryAfterHeaderNameIsMatchedWithoutCaseAndTheStatusLineKeyIsSkipped() {
        val headers = mapOf(null to listOf("HTTP/1.1 429 Too Many Requests"), "retry-after" to listOf("9", "1"))
        assertThat(
            EngineReports.error(asPlayerError(http(429, headers)), now),
        ).isEqualTo(EngineReport.RateLimited(9_000))
    }

    @Test
    fun a429DeepInTheCauseChainIsStillRateLimited() {
        val wrapped = IOException("outer", IOException("middle", http(429, mapOf("Retry-After" to listOf("5")))))
        assertThat(EngineReports.error(asPlayerError(wrapped), now)).isEqualTo(EngineReport.RateLimited(5_000))
    }

    @Test
    fun loopback502And404And416AreVideoUnavailable() {
        for (code in listOf(502, 404, 416, 500, 403)) {
            assertThat(EngineReports.error(asPlayerError(http(code)), now)).isEqualTo(EngineReport.PlayerError)
        }
    }

    @Test
    fun anErrorWithNoHttpStatusIsVideoUnavailable() {
        assertThat(EngineReports.error(asPlayerError(IOException("reset")), now)).isEqualTo(EngineReport.PlayerError)
        assertThat(EngineReports.error(IllegalStateException("decoder"), now)).isEqualTo(EngineReport.PlayerError)
    }

    @Test
    fun aCyclicCauseChainEndsInVideoUnavailable() {
        val a = IOException("a")
        val b = IOException("b", a)
        a.initCause(b)
        assertThat(EngineReports.error(a, now)).isEqualTo(EngineReport.PlayerError)
    }
}
