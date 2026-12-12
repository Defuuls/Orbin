package com.orbin.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SharedPlaybackTest {
    @Test
    fun t01_oneSourceSharesOnePlaybackAndTheLastReleaseStartsOver() =
        playbackTest {
            val first = hub.acquire(CLIP, muted = true)
            val second = hub.acquire(CLIP, muted = true)
            val other = hub.acquire(OTHER, muted = true)
            assertSame(first.playback, second.playback)
            assertNotSame(first.playback, other.playback)

            first.playback.want("inline", INLINE)
            host.latest(CLIP).report(EngineReport.FirstFrame)
            host.latest(CLIP).report(EngineReport.Playhead(4_000))
            first.playback.setSpeed(2f)
            first.release()
            first.release() // A second release of the same lease is harmless.
            assertEquals(4_000, second.playback.state.value.playheadMs)

            second.release()
            val fresh = hub.acquire(CLIP, muted = false).playback
            assertNotSame(first.playback, fresh)
            assertEquals(PlaybackState(), fresh.state.value)
            assertEquals(PlaybackSettings(muted = false, speed = 1f, loop = true), fresh.settings.value)
            assertNull(fresh.player.value)
        }

    @Test
    fun t02_aSecondRequestChangesNoSetting() =
        playbackTest {
            val playback = hub.acquire(CLIP, muted = true).playback
            playback.setSpeed(2f)
            playback.setLoop(false)
            hub.acquire(CLIP, muted = false)
            assertEquals(PlaybackSettings(muted = true, speed = 2f, loop = false), playback.settings.value)
        }

    @Test
    fun theLastReleaseDestroysAtOnceWithoutWaitingForTheGrace() =
        playbackTest {
            val lease = hub.acquire(CLIP, muted = true)
            lease.playback.want("inline", INLINE)
            val engine = host.latest(CLIP)
            lease.release()
            assertTrue(engine.released)
            assertEquals(0, hub.playerCount)
            // A destroyed playback ignores late callers and late reports.
            lease.playback.want("inline", INLINE)
            engine.report(EngineReport.FirstFrame)
            assertEquals(1, host.created.size)
        }

    @Test
    fun aHandoffWithinTheGraceKeepsTheSamePlayerAndDoesNotRestart() =
        playbackTest {
            val playback = playing()
            val engine = host.latest(CLIP)
            host.latest(CLIP).report(EngineReport.Playhead(1_500))

            // Inline goes away; fullscreen arrives inside the grace.
            playback.unwant("inline")
            advance(200)
            playback.want("viewer", FULLSCREEN)
            // And back again, inside a fresh grace.
            playback.unwant("viewer")
            advance(219)
            playback.want("inline", INLINE)
            advance(10_000)

            assertSame(engine, playback.player.value)
            assertFalse(engine.released)
            assertEquals(listOf("open(0, paused=false)"), engine.opens)
            assertFalse("seekTo(0)" in engine.calls)
            assertEquals(1, host.created.size)
            assertEquals(Phase.Playing, playback.state.value.phase)
            assertEquals(1_500, playback.state.value.playheadMs)
        }

    @Test
    fun theGraceIsTheFullViewerOpenTokenNotTheReducedMotionCrossfade() =
        playbackTest {
            assertEquals(220, PlaybackSpec.handoffGrace.inWholeMilliseconds)
            val playback = playing()
            playback.unwant("inline")
            advance(150) // Longer than the 120 ms crossfade.
            playback.want("viewer", FULLSCREEN)
            assertFalse(host.latest(CLIP).released)
        }

    @Test
    fun t04_afterTheGraceTheDecoderIsReleasedAndALaterInterestResumesAtThePlayhead() =
        playbackTest {
            val playback = playing()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.Playhead(4_200))
            playback.unwant("inline")

            advance(219)
            assertFalse(engine.released)
            advance(1)
            assertTrue(engine.released)
            val suspended = playback.state.value
            assertEquals(Phase.Suspended, suspended.phase)
            assertFalse(suspended.isPlaying)
            assertFalse(suspended.isWaitingOnData)
            assertNull(playback.player.value)
            assertTrue(suspended.firstFrameShown, "releasing the decoder does not clear the first frame")
            assertEquals(0, hub.playerCount)

            playback.want("inline", INLINE)
            assertEquals(listOf("open(4200, paused=false)"), host.latest(CLIP).opens)
            assertNotSame(engine, host.latest(CLIP))
        }

    @Test
    fun t05_speedAndLoopApplyToTheLivePlayerAndAreKeptForTheNext() =
        playbackTest {
            val playback = playing()
            val engine = host.latest(CLIP)
            assertEquals(1f, engine.speed)
            assertEquals(true, engine.loop)
            playback.setSpeed(1.5f)
            playback.setLoop(false)
            assertEquals(1.5f, engine.speed)
            assertEquals(false, engine.loop)
            assertEquals(1, host.created.size)

            playback.unwant("inline")
            advance(220)
            playback.want("inline", INLINE)
            assertEquals(1.5f, host.latest(CLIP).speed)
            assertEquals(false, host.latest(CLIP).loop)
        }

    @Test
    fun pausingHoldsAUserPauseAndResumeFromTheEndStartsAtZero() =
        playbackTest {
            val playback = playing()
            val engine = host.latest(CLIP)
            playback.togglePlay()
            assertEquals(Phase.Paused, playback.state.value.phase)
            assertTrue(playback.state.value.userPaused)
            // Importance updates from the same surface do not overwrite the pause.
            playback.want("inline", silent(0.1f))
            playback.want("inline", INLINE)
            assertEquals(Phase.Paused, playback.state.value.phase)

            playback.togglePlay()
            assertEquals(Phase.Playing, playback.state.value.phase)
            assertFalse(playback.state.value.userPaused)

            engine.report(EngineReport.Playhead(9_000))
            engine.report(EngineReport.MediaEnded)
            assertEquals(Phase.Ended, playback.state.value.phase)
            playback.togglePlay()
            assertEquals(Phase.Playing, playback.state.value.phase)
            assertEquals(0, playback.state.value.playheadMs)
            assertEquals(listOf("seekTo(0)", "play"), engine.calls.takeLast(2))
        }

    @Test
    fun aNewSurfaceClearsAUserPause() =
        playbackTest {
            val playback = playing()
            playback.togglePlay()
            playback.want("viewer", FULLSCREEN)
            assertEquals(Phase.Playing, playback.state.value.phase)
            assertFalse(playback.state.value.userPaused)
        }

    @Test
    fun resumingWithNoPlayerStartsOne() =
        playbackTest {
            val playback = playing()
            playback.togglePlay()
            playback.unwant("inline")
            advance(220)
            assertEquals(Phase.Suspended, playback.state.value.phase)
            playback.togglePlay()
            assertEquals(Phase.Opening, playback.state.value.phase)
            assertEquals(2, host.created.size)
        }

    @Test
    fun aPauseWhileLoadingStillLoadsAndLandsPaused() =
        playbackTest {
            val playback = hub.acquire(CLIP, muted = true).playback
            playback.want("inline", INLINE)
            playback.togglePlay()
            assertEquals(Phase.Opening, playback.state.value.phase)
            host.latest(CLIP).report(EngineReport.FirstFrame)
            assertEquals(Phase.Paused, playback.state.value.phase)
            assertNull(playback.state.value.failure)
        }

    @Test
    fun t07_aScrubClampsHoldsThePolledPlayheadAndResumesOnlyIfItWasPlaying() =
        playbackTest {
            val playback = playing()
            val engine = host.latest(CLIP)
            engine.report(EngineReport.Duration(10_000))
            engine.report(EngineReport.Playhead(2_000))

            playback.scrubTo(4_000)
            assertEquals(Phase.Paused, playback.state.value.phase)
            assertEquals("pause", engine.calls.last())
            playback.scrubTo(15_000)
            assertEquals(10_000, playback.state.value.scrubTargetMs)
            engine.report(EngineReport.Playhead(2_100))
            assertEquals(2_000, playback.state.value.playheadMs, "the polled playhead does not follow the finger")

            playback.scrubEnd()
            assertNull(playback.state.value.scrubTargetMs)
            assertEquals(listOf("seekTo(10000)", "play"), engine.calls.takeLast(2))
            assertEquals(Phase.Playing, playback.state.value.phase)

            // Paused by the reader before the scrub: it stays paused.
            playback.togglePlay()
            playback.scrubTo(3_000)
            playback.scrubEnd()
            assertEquals(Phase.Paused, playback.state.value.phase)
            assertEquals("seekTo(3000)", engine.calls.last())
        }

    @Test
    fun t07_aScrubWithAnUnknownDurationClampsAtZero() =
        playbackTest {
            val playback = playing()
            playback.scrubTo(-500)
            assertEquals(0, playback.state.value.scrubTargetMs)
            playback.scrubTo(99_000)
            assertEquals(99_000, playback.state.value.scrubTargetMs)
        }

    @Test
    fun t07_aReaderPauseDuringTheScrubIsKept() =
        playbackTest {
            val playback = playing()
            playback.scrubTo(1_000)
            playback.togglePlay() // Resumes; the reader then pauses again before letting go.
            playback.togglePlay()
            playback.scrubEnd()
            assertEquals(Phase.Paused, playback.state.value.phase)
        }

    @Test
    fun t08_inlineIsSilentAndAudibleInterestPlaysAtFullVolumeEvenWhenMuted() =
        playbackTest {
            val playback = playing(muted = false)
            val engine = host.latest(CLIP)
            assertEquals(0f, engine.volume, "inline stays silent even when unmuted")
            playback.setMuted(true)
            playback.want("viewer", FULLSCREEN)
            assertEquals(1f, engine.volume)
            playback.unwant("viewer")
            assertEquals(0f, engine.volume)
            assertTrue(playback.settings.value.muted)
        }

    @Test
    fun onlyAPlayerUnmutedAtCreationAsksForAudioFocus() =
        playbackTest {
            playing(source = CLIP, muted = true)
            playing(source = OTHER, muted = false)
            assertFalse(host.latest(CLIP).requestsAudioFocus)
            assertTrue(host.latest(OTHER).requestsAudioFocus)
        }

    @Test
    fun t10_theOwnerWhoLosesThePlayerIsToldAndALaterInterestResumesAtTheStoredPlayhead() =
        playbackTest(ceiling = 1) {
            val loser = playing(source = CLIP, importance = silent(0.2f))
            val lost = host.latest(CLIP)
            lost.report(EngineReport.Playhead(3_000))

            val winner = hub.acquire(OTHER, muted = true)
            winner.playback.want("other", silent(0.5f))

            assertTrue(lost.released)
            assertNull(loser.player.value)
            assertEquals(Phase.Suspended, loser.state.value.phase)
            assertNull(loser.state.value.failure)
            assertEquals(Phase.Opening, winner.playback.state.value.phase)
            assertEquals(1, hub.playerCount)

            // Late reports from the lost player change nothing.
            lost.report(EngineReport.Playhead(9_999))
            assertEquals(3_000, loser.state.value.playheadMs)

            winner.release()
            loser.want("inline", silent(0.2f))
            assertEquals(listOf("open(3000, paused=false)"), host.latest(CLIP).opens)
        }

    @Test
    fun t10_aSilentRequestShortOfTheRatioChangesNoPlayer() =
        playbackTest(ceiling = 1) {
            val holder = playing(source = CLIP, importance = silent(0.2f))
            val engine = host.latest(CLIP)
            val request = hub.acquire(OTHER, muted = true).playback
            request.want("other", silent(0.39f))
            assertSame(engine, holder.player.value)
            assertEquals(Phase.Waiting, request.state.value.phase)
            assertNull(request.state.value.failure)
        }

    @Test
    fun t38_aRefusedSurfaceGetsAPlayerWhenOneIsReleased() =
        playbackTest(ceiling = 1) {
            val holder = hub.acquire(CLIP, muted = true)
            holder.playback.want("viewer", FULLSCREEN)
            val waiter = hub.acquire(OTHER, muted = true).playback
            waiter.want("inline", INLINE)
            assertEquals(Phase.Waiting, waiter.state.value.phase)
            assertNull(waiter.state.value.failure)
            assertNull(waiter.player.value)

            holder.release()
            assertEquals(Phase.Opening, waiter.state.value.phase)
            assertEquals(listOf("open(0, paused=false)"), host.latest(OTHER).opens)
        }

    @Test
    fun t38_aRefusedSurfaceGetsAPlayerAsSoonAsTheHolderIsNoLongerWanted() =
        playbackTest(ceiling = 1) {
            val holder = playing(source = CLIP, surface = "viewer", importance = FULLSCREEN)
            val waiter = hub.acquire(OTHER, muted = true).playback
            waiter.want("inline", INLINE)
            holder.unwant("viewer") // The grace is not a hold while someone waits.
            assertTrue(host.latest(CLIP).released)
            assertEquals(Phase.Suspended, holder.state.value.phase)
            assertEquals(Phase.Opening, waiter.state.value.phase)
        }

    @Test
    fun aWaiterThatLosesInterestLeavesTheQueue() =
        playbackTest(ceiling = 1) {
            val holder = hub.acquire(CLIP, muted = true)
            holder.playback.want("viewer", FULLSCREEN)
            val waiter = hub.acquire(OTHER, muted = true).playback
            waiter.want("inline", INLINE)
            waiter.unwant("inline")
            assertEquals(Phase.Suspended, waiter.state.value.phase)
            holder.release()
            assertNull(waiter.player.value)
            assertEquals(0, hub.playerCount)
        }

    @Test
    fun livePlayersNeverExceedTheCeiling() =
        playbackTest {
            val playbacks = (0 until 12).map { hub.acquire("https://example.test/$it.mp4", muted = true).playback }
            playbacks.forEachIndexed { i, playback ->
                playback.want("s$i", silent((i % 10 + 1) / 10f))
                assertTrue(hub.playerCount <= PlaybackSpec.PLAYERS)
                assertTrue(host.live.size <= PlaybackSpec.PLAYERS)
            }
            playbacks.forEachIndexed { i, playback -> playback.unwant("s$i") }
            advance(220)
            assertEquals(0, host.live.size)
        }
}
