package com.orbin.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The pure reducer, for rules a driver test cannot reach cheaply. */
class PlaybackMachineTest {
    private val everyEvent: List<PlaybackEvent> =
        listOf(
            PlaybackEvent.Interest(newSurface = true),
            PlaybackEvent.Interest(newSurface = false),
            PlaybackEvent.SlotGranted,
            PlaybackEvent.SlotRefused,
            PlaybackEvent.FirstFrameTimeout,
            PlaybackEvent.StallTimeout,
            PlaybackEvent.RateLimitReload,
            PlaybackEvent.TogglePlay,
            PlaybackEvent.ScrubTo(1_000),
            PlaybackEvent.ScrubEnd,
            PlaybackEvent.Released,
            PlaybackEvent.Retry,
            EngineReport.WaitingOnData,
            EngineReport.BytesArrived,
            EngineReport.BytesResumed,
            EngineReport.FirstFrame,
            EngineReport.Duration(9_000),
            EngineReport.Playhead(5_000),
            EngineReport.MediaEnded,
            EngineReport.RateLimited(retryAfterMs = null),
            EngineReport.PlayerError,
        )

    private fun reduce(
        state: PlaybackState,
        event: PlaybackEvent,
    ) = PlaybackMachine.reduce(state, event)

    @Test
    fun t55_aShownFailureIsLeftOnlyByRetryOrItsOwnCountdown() {
        for (phase in listOf(Phase.CouldntPlay, Phase.Unavailable)) {
            val failed = PlaybackState(phase = phase, playheadMs = 1_200)
            for (event in everyEvent - PlaybackEvent.Retry) {
                val next = reduce(failed, event).state
                assertEquals(phase, next.phase, "$phase after $event")
                assertEquals(failed.firstFrameShown, next.firstFrameShown, "$phase after $event")
            }
            assertEquals(Phase.Idle, reduce(failed, PlaybackEvent.Retry).state.phase)
        }
    }

    @Test
    fun aRateLimitIsLeftByRetryOrAScheduledReloadOnly() {
        val limited = PlaybackState(phase = Phase.RateLimited, rateLimitWaitMs = 5_000)
        val leaves = setOf<PlaybackEvent>(PlaybackEvent.Retry, PlaybackEvent.RateLimitReload)
        for (event in everyEvent - leaves) {
            assertEquals(Phase.RateLimited, reduce(limited, event).state.phase, "after $event")
        }
        val reload = reduce(limited, PlaybackEvent.RateLimitReload)
        assertEquals(1, reload.state.rateLimitReloads)
        assertEquals(listOf(PlaybackEffect.CancelServerRetries, PlaybackEffect.RequestPlayer), reload.effects)
        assertEquals(
            Phase.RateLimited,
            reduce(limited.copy(rateLimitWaitMs = null), PlaybackEvent.RateLimitReload).state.phase,
        )
    }

    @Test
    fun everyFailureStopsAndReturnsThePlayer() {
        val opening = PlaybackState(phase = Phase.Opening)
        val failures =
            listOf(
                PlaybackEvent.FirstFrameTimeout to Phase.CouldntPlay,
                EngineReport.PlayerError to Phase.Unavailable,
                EngineReport.RateLimited(retryAfterMs = null) to Phase.RateLimited,
            )
        for ((event, phase) in failures) {
            val transition = reduce(opening, event)
            assertEquals(phase, transition.state.phase)
            assertTrue(PlaybackEffect.Pause in transition.effects, "$event pauses")
            assertTrue(PlaybackEffect.ReleasePlayer in transition.effects, "$event returns the player")
            assertTrue(
                transition.effects.indexOf(PlaybackEffect.Pause) <
                    transition.effects.indexOf(PlaybackEffect.ReleasePlayer),
                "$event pauses before it returns the player",
            )
        }
    }

    @Test
    fun theFirstFrameClockStartsOnlyOnEnteringOpening() {
        for (phase in Phase.entries) {
            val transition = reduce(PlaybackState(phase = phase), PlaybackEvent.SlotGranted)
            val starts = PlaybackEffect.StartFirstFrameClock in transition.effects
            assertEquals(
                transition.state.phase == Phase.Opening && phase != Phase.Opening,
                starts,
                "SlotGranted in $phase",
            )
        }
        for (phase in Phase.entries) {
            for (event in everyEvent - PlaybackEvent.SlotGranted) {
                val transition = reduce(PlaybackState(phase = phase), event)
                assertTrue(PlaybackEffect.StartFirstFrameClock !in transition.effects, "$event in $phase")
            }
        }
    }

    @Test
    fun releasingTheDecoderSuspendsAtThePlayheadAndClearsNoFlag() {
        val playing =
            PlaybackState(phase = Phase.Playing, firstFrameShown = true, attemptHasFrame = true, playheadMs = 7_000)
        val released = reduce(playing, PlaybackEvent.Released).state
        assertEquals(Phase.Suspended, released.phase)
        assertEquals(7_000, released.playheadMs)
        assertTrue(released.firstFrameShown)
        val reopened = reduce(released, PlaybackEvent.SlotGranted)
        assertEquals(PlaybackEffect.Open(7_000, paused = false), reopened.effects.first())
    }

    @Test
    fun aUserPauseSurvivesReleaseAndReopensPaused() {
        val paused = PlaybackState(phase = Phase.Paused, userPaused = true, playheadMs = 3_000)
        val suspended = reduce(paused, PlaybackEvent.Released).state
        val sameSurface = reduce(suspended, PlaybackEvent.Interest(newSurface = false))
        assertEquals(listOf<PlaybackEffect>(PlaybackEffect.RequestPlayer), sameSurface.effects)
        val reopened = reduce(sameSurface.state, PlaybackEvent.SlotGranted)
        assertEquals(PlaybackEffect.Open(3_000, paused = true), reopened.effects.first())
    }

    @Test
    fun negativeEngineValuesAreClampedAtZero() {
        val playing = PlaybackState(phase = Phase.Playing)
        assertEquals(0, reduce(playing, EngineReport.Playhead(-5)).state.playheadMs)
        assertEquals(0, reduce(playing, EngineReport.Duration(-5)).state.durationMs)
    }
}
