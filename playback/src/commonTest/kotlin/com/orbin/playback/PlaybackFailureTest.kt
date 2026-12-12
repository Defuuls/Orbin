package com.orbin.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackFailureTest {
    private fun PlaybackHarness.opening(source: String = CLIP): Playbacks<String>.SharedPlayback =
        hub.acquire(source, muted = true).playback.also { it.want("inline", INLINE) }

    @Test
    fun t41_noFirstFrameWithinThreeSecondsShowsCouldntPlayAndNothingReloads() =
        playbackTest {
            assertEquals(3_000, PlaybackSpec.firstFrameTimeout.inWholeMilliseconds)
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.WaitingOnData)

            advance(2_999)
            assertNull(playback.state.value.failure)
            advance(1)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
            assertTrue(engine.released, "a failed player is given back")
            assertNull(playback.player.value)
            assertEquals(0, hub.playerCount)

            advance(60_000)
            assertEquals(1, host.created.size, "nothing reloads on its own")
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
        }

    @Test
    fun t41_theLoadingIndicatorMayAppearAfter300msAndIsNotAFailure() =
        playbackTest {
            assertEquals(300, PlaybackSpec.loadingIndicatorDelay.inWholeMilliseconds)
            val playback = opening()
            advance(299)
            assertFalse(playback.state.value.loadingIndicator)
            advance(1)
            assertTrue(playback.state.value.loadingIndicator)
            assertNull(playback.state.value.failure)
            host.latest(CLIP).report(EngineReport.FirstFrame)
            assertFalse(playback.state.value.loadingIndicator)
        }

    @Test
    fun t53_aSurfaceThatStaysInOpeningFailsThreeSecondsAfterEnteringOpening() =
        playbackTest {
            val playback = opening()
            assertEquals(Phase.Opening, playback.state.value.phase)
            advance(2_999)
            assertEquals(Phase.Opening, playback.state.value.phase)
            advance(1)
            assertEquals(Phase.CouldntPlay, playback.state.value.phase)
        }

    @Test
    fun t53_bufferingKeepsTheClockThatStartedInOpening() =
        playbackTest {
            val playback = opening()
            advance(2_000)
            host.latest(CLIP).report(EngineReport.WaitingOnData)
            advance(999)
            assertNull(playback.state.value.failure)
            advance(1)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
        }

    @Test
    fun t53_waitingDoesNotStartTheClock() =
        playbackTest(ceiling = 1) {
            val holder = hub.acquire(OTHER, muted = true)
            holder.playback.want("viewer", FULLSCREEN)
            host.latest(OTHER).report(EngineReport.FirstFrame)
            val waiter = opening(CLIP)
            assertEquals(Phase.Waiting, waiter.state.value.phase)
            advance(10_000)
            assertEquals(Phase.Waiting, waiter.state.value.phase)
            assertNull(waiter.state.value.failure)
            assertFalse(waiter.state.value.loadingIndicator)

            holder.release()
            assertEquals(Phase.Opening, waiter.state.value.phase)
            advance(2_999)
            assertNull(waiter.state.value.failure)
            advance(1)
            assertEquals(Failure.CouldntPlay, waiter.state.value.failure)
        }

    @Test
    fun t42_aStallAfterTheFirstFrameFailsFiveSecondsAfterTheLastByte() =
        playbackTest {
            assertEquals(5_000, PlaybackSpec.stallTimeout.inWholeMilliseconds)
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.FirstFrame)
            advance(1_000)
            engine.report(EngineReport.WaitingOnData)
            advance(2_000)
            engine.report(EngineReport.BytesArrived) // The last byte, at 3 s.
            advance(4_999)
            assertEquals(Phase.Buffering, playback.state.value.phase)
            advance(1)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
            advance(60_000)
            assertEquals(1, host.created.size, "nothing reloads on its own")
        }

    @Test
    fun t42_bytesResumingCancelsTheStallClock() =
        playbackTest {
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.FirstFrame)
            engine.report(EngineReport.WaitingOnData)
            advance(4_000)
            engine.report(EngineReport.BytesResumed)
            advance(60_000)
            assertEquals(Phase.Playing, playback.state.value.phase)
        }

    @Test
    fun t42_beforeTheFirstFrameSilenceIsOnlyTheFirstFrameTimeout() =
        playbackTest {
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.WaitingOnData)
            engine.report(EngineReport.BytesArrived)
            advance(2_999)
            engine.report(EngineReport.BytesArrived)
            advance(1)
            assertEquals(
                Failure.CouldntPlay,
                playback.state.value.failure,
                "bytes before a frame do not extend the 3 s clock",
            )
        }

    @Test
    fun aPauseDuringAStallDoesNotFailThePausedClip() =
        playbackTest {
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.FirstFrame)
            engine.report(EngineReport.WaitingOnData)
            playback.togglePlay()
            advance(60_000)
            assertEquals(Phase.Paused, playback.state.value.phase)
            assertNull(playback.state.value.failure)
        }

    @Test
    fun t55_aLateFirstFrameDoesNotClearCouldntPlay() =
        playbackTest {
            val playback = opening()
            val engine = host.latest(CLIP)
            advance(3_000)
            engine.report(EngineReport.FirstFrame)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
            assertFalse(playback.state.value.firstFrameShown)
            advance(60_000)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
        }

    @Test
    fun t55_aLateFirstFrameDoesNotClearVideoUnavailable() =
        playbackTest {
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.PlayerError)
            assertEquals(Failure.Unavailable, playback.state.value.failure)
            engine.report(EngineReport.FirstFrame)
            engine.report(EngineReport.BytesResumed)
            assertEquals(Failure.Unavailable, playback.state.value.failure)
        }

    @Test
    fun t55_onlyRetryClearsTheMessage() =
        playbackTest {
            val playback = opening()
            advance(3_000)
            playback.togglePlay()
            playback.want("viewer", FULLSCREEN)
            playback.scrubTo(1_000)
            playback.unwant("viewer")
            playback.unwant("inline")
            advance(1_000)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)
            playback.want("inline", INLINE)
            playback.retry()
            assertNull(playback.state.value.failure)
        }

    @Test
    fun aFirstFrameAfterAPlayerErrorStaysShownIfItWasShownBefore() =
        playbackTest {
            val playback = opening()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.FirstFrame)
            engine.report(EngineReport.PlayerError)
            assertTrue(playback.state.value.firstFrameShown, "the first frame stays shown for the life of the playback")
            assertEquals(Failure.Unavailable, playback.state.value.failure)
        }

    @Test
    fun retryAfterCouldntPlayIssuesOneFreshRequestOnAFreshPlayer() =
        playbackTest {
            val playback = opening()
            val failed = host.latest(CLIP)
            failed.report(EngineReport.FirstFrame)
            failed.report(EngineReport.Playhead(2_500))
            failed.report(EngineReport.WaitingOnData)
            advance(5_000)
            assertEquals(Failure.CouldntPlay, playback.state.value.failure)

            playback.retry()
            assertEquals(listOf(CLIP), host.serverRetryCancels)
            val fresh = host.latest(CLIP)
            assertNotSame(failed, fresh)
            assertEquals(listOf("open(2500, paused=false)"), fresh.opens)
            assertEquals(Phase.Opening, playback.state.value.phase)

            // The failed player is never reused, and cannot move state.
            failed.report(EngineReport.PlayerError)
            assertEquals(Phase.Opening, playback.state.value.phase)

            // A second tap while the fresh request runs does nothing.
            playback.retry()
            assertEquals(1, host.serverRetryCancels.size)
            assertEquals(2, host.created.size)

            fresh.report(EngineReport.FirstFrame)
            assertEquals(Phase.Playing, playback.state.value.phase)
        }

    @Test
    fun aFailureGivesItsPlayerToAWaiter() =
        playbackTest(ceiling = 1) {
            val failing = opening(CLIP)
            val waiter = opening(OTHER)
            assertEquals(Phase.Waiting, waiter.state.value.phase)
            host.latest(CLIP).report(EngineReport.PlayerError)
            assertEquals(Phase.Opening, waiter.state.value.phase)
            assertEquals(Failure.Unavailable, failing.state.value.failure)
        }

    @Test
    fun rateLimitWaitsAtLeastRetryAfterAndFiveSecondsPlusUpToThreeOfJitter() {
        assertEquals(5_000, RateLimitWait.withJitter(null, 0.0))
        assertEquals(5_000, RateLimitWait.withJitter(2_000, 0.0))
        assertEquals(12_000, RateLimitWait.withJitter(12_000, 0.0))
        assertEquals(6_500, RateLimitWait.withJitter(null, 0.5))
        assertTrue(RateLimitWait.withJitter(null, 0.999_999) < 8_000)
    }

    @Test
    fun rateLimitReloadsItselfAtMostThreeTimesBehindACountdown() =
        playbackTest(jitter = 0.5) {
            val playback = opening()
            repeat(3) { reload ->
                host.latest(CLIP).report(EngineReport.RateLimited(retryAfterMs = 7_000))
                assertEquals(Failure.RateLimited, playback.state.value.failure)
                assertEquals(8_500, playback.state.value.rateLimitWaitMs)
                advance(8_499)
                assertEquals(reload + 1, host.created.size)
                advance(1)
                assertEquals(Phase.Opening, playback.state.value.phase)
                assertEquals(reload + 2, host.created.size)
            }
            assertEquals(3, host.serverRetryCancels.size)

            host.latest(CLIP).report(EngineReport.RateLimited(retryAfterMs = null))
            assertEquals(Failure.RateLimited, playback.state.value.failure)
            assertNull(playback.state.value.rateLimitWaitMs, "no countdown once the reloads are spent")
            advance(600_000)
            assertEquals(4, host.created.size)

            // Retry stays until the reader asks, and then counts afresh.
            playback.retry()
            assertEquals(5, host.created.size)
            host.latest(CLIP).report(EngineReport.RateLimited(retryAfterMs = null))
            assertEquals(6_500, playback.state.value.rateLimitWaitMs)
        }

    @Test
    fun aReaderRetryDuringTheCountdownCancelsTheScheduledReload() =
        playbackTest {
            val playback = opening()
            host.latest(CLIP).report(EngineReport.RateLimited(retryAfterMs = null))
            playback.retry()
            assertEquals(2, host.created.size)
            advance(60_000)
            assertEquals(2, host.created.size)
        }
}
