package com.orbin.playback

/** Something that happened to a playback: a reader gesture, an engine report, a clock, or the pool. */
sealed interface PlaybackEvent {
    /**
     * A surface declared interest. [newSurface] is true when that surface was not already
     * interested, which clears a user pause and starts or resumes playback.
     */
    data class Interest(
        val newSurface: Boolean,
    ) : PlaybackEvent

    /** The pool gave this playback a player. */
    data object SlotGranted : PlaybackEvent

    /** The pool refused. The playback waits in the pool's queue; this is not a failure. */
    data object SlotRefused : PlaybackEvent

    data object FirstFrameTimeout : PlaybackEvent

    data object StallTimeout : PlaybackEvent

    /** A 429 countdown ran out. */
    data object RateLimitReload : PlaybackEvent

    data object TogglePlay : PlaybackEvent

    /** The finger moved to [ms] during a scrub. The first one starts the scrub. */
    data class ScrubTo(
        val ms: Long,
    ) : PlaybackEvent

    data object ScrubEnd : PlaybackEvent

    /** The decoder went away: the handoff grace ended with nobody interested, or the pool took the player. */
    data object Released : PlaybackEvent

    data object Retry : PlaybackEvent
}

/**
 * What an engine (ExoPlayer, AVPlayer) reports about the player it was given. The driver drops
 * reports from a player it has already let go, so a released or failed player cannot move state.
 *
 * After [PlaybackEffect.Play], an engine that still has no data reports [WaitingOnData] again.
 */
sealed interface EngineReport : PlaybackEvent {
    /** The player is waiting on data. */
    data object WaitingOnData : EngineReport

    /** Some bytes arrived. While stalled after a first frame this restarts the stall clock. */
    data object BytesArrived : EngineReport

    /** Enough data again to play on. */
    data object BytesResumed : EngineReport

    data object FirstFrame : EngineReport

    data class Duration(
        val ms: Long,
    ) : EngineReport

    data class Playhead(
        val ms: Long,
    ) : EngineReport

    /** The clip reached its end with loop off. */
    data object MediaEnded : EngineReport

    /** The origin or loopback answered 429. [retryAfterMs] is the server's Retry-After, if any. */
    data class RateLimited(
        val retryAfterMs: Long?,
    ) : EngineReport

    /** Any other player error, including a loopback 502, 404 or 416. */
    data object PlayerError : EngineReport
}

/** What the driver must do after a transition. Effects run in list order. */
sealed interface PlaybackEffect {
    /** Ask the pool for a player. */
    data object RequestPlayer : PlaybackEffect

    /** Open the source on the granted player, starting at [fromMs]. Paused if the reader paused. */
    data class Open(
        val fromMs: Long,
        val paused: Boolean,
    ) : PlaybackEffect

    data object Play : PlaybackEffect

    data object Pause : PlaybackEffect

    data class SeekTo(
        val ms: Long,
    ) : PlaybackEffect

    /** Give the player back to the pool. Its decoder is torn down off the frame. */
    data object ReleasePlayer : PlaybackEffect

    /** Cancel any local-server retry in flight, so the next open is one fresh request. */
    data object CancelServerRetries : PlaybackEffect

    /** (Re)start the first-frame clock. */
    data object StartFirstFrameClock : PlaybackEffect

    data object CancelFirstFrameClock : PlaybackEffect

    /** (Re)start the stall clock: [PlaybackSpec.stallTimeout] from now, which is the last byte. */
    data object StartStallClock : PlaybackEffect

    data object CancelStallClock : PlaybackEffect

    data class ScheduleRateLimitReload(
        val afterMs: Long,
    ) : PlaybackEffect
}

data class Transition(
    val state: PlaybackState,
    val effects: List<PlaybackEffect> = emptyList(),
)

/**
 * The playback state machine from the specification's States section, as one pure function.
 * Events that do not apply in the current phase leave the state unchanged and do nothing.
 */
@Suppress("TooManyFunctions") // One small function per transition reads closest to the specification's diagram.
object PlaybackMachine {
    /** [rateLimitWaitMs] turns a Retry-After into the full wait, jitter included. */
    fun reduce(
        state: PlaybackState,
        event: PlaybackEvent,
        rateLimitWaitMs: (retryAfterMs: Long?) -> Long = RateLimitWait::fixedPart,
    ): Transition =
        when (event) {
            is PlaybackEvent.Interest -> interest(state, event)
            PlaybackEvent.SlotGranted -> slotGranted(state)
            PlaybackEvent.SlotRefused -> slotRefused(state)
            PlaybackEvent.FirstFrameTimeout -> firstFrameTimeout(state)
            PlaybackEvent.StallTimeout -> stallTimeout(state)
            PlaybackEvent.RateLimitReload -> rateLimitReload(state)
            PlaybackEvent.TogglePlay -> togglePlay(state)
            is PlaybackEvent.ScrubTo -> scrubTo(state, event.ms)
            PlaybackEvent.ScrubEnd -> scrubEnd(state)
            PlaybackEvent.Released -> released(state)
            PlaybackEvent.Retry -> retry(state)
            is EngineReport -> report(state, event, rateLimitWaitMs)
        }

    private fun report(
        state: PlaybackState,
        report: EngineReport,
        rateLimitWaitMs: (Long?) -> Long,
    ): Transition =
        when (report) {
            EngineReport.WaitingOnData -> waitingOnData(state)
            EngineReport.BytesArrived -> bytesArrived(state)
            EngineReport.BytesResumed -> bytesResumed(state)
            EngineReport.FirstFrame -> firstFrame(state)
            is EngineReport.Duration -> Transition(state.copy(durationMs = report.ms.coerceAtLeast(0)))
            is EngineReport.Playhead -> playhead(state, report.ms)
            EngineReport.MediaEnded -> mediaEnded(state)
            is EngineReport.RateLimited -> rateLimited(state, report, rateLimitWaitMs)
            EngineReport.PlayerError -> playerError(state)
        }

    private fun interest(
        state: PlaybackState,
        event: PlaybackEvent.Interest,
    ): Transition {
        val cleared = if (event.newSurface) state.copy(userPaused = false) else state
        return when (state.phase) {
            // Waiting is already queued in the pool; it is not asked again.
            Phase.Idle, Phase.Suspended -> Transition(cleared, listOf(PlaybackEffect.RequestPlayer))
            Phase.Paused ->
                if (event.newSurface && cleared.scrubTargetMs == null) {
                    Transition(cleared.copy(phase = Phase.Playing), listOf(PlaybackEffect.Play))
                } else {
                    Transition(cleared)
                }
            Phase.Opening, Phase.Buffering ->
                if (state.userPaused &&
                    event.newSurface
                ) {
                    Transition(cleared, listOf(PlaybackEffect.Play))
                } else {
                    Transition(cleared)
                }
            else -> Transition(cleared)
        }
    }

    private fun slotGranted(state: PlaybackState): Transition =
        when (state.phase) {
            Phase.Idle, Phase.Waiting, Phase.Suspended -> open(state)
            else -> Transition(state)
        }

    private fun slotRefused(state: PlaybackState): Transition =
        when (state.phase) {
            Phase.Idle, Phase.Suspended -> Transition(state.copy(phase = Phase.Waiting))
            else -> Transition(state)
        }

    /** Enter Opening on a granted player, at the remembered playhead. The first-frame clock starts here, never in Waiting. */
    private fun open(state: PlaybackState): Transition =
        Transition(
            state.copy(phase = Phase.Opening, attemptHasFrame = false),
            listOf(
                PlaybackEffect.Open(state.playheadMs, paused = state.userPaused),
                PlaybackEffect.StartFirstFrameClock,
            ),
        )

    private fun waitingOnData(state: PlaybackState): Transition =
        when {
            state.phase == Phase.Opening -> Transition(state.copy(phase = Phase.Buffering))
            state.phase == Phase.Playing ->
                Transition(
                    state.copy(phase = Phase.Buffering),
                    listOf(PlaybackEffect.StartStallClock),
                )
            else -> Transition(state)
        }

    private fun bytesArrived(state: PlaybackState): Transition =
        if (state.phase == Phase.Buffering && state.attemptHasFrame) {
            Transition(state, listOf(PlaybackEffect.StartStallClock))
        } else {
            Transition(state)
        }

    private fun bytesResumed(state: PlaybackState): Transition =
        if (state.phase == Phase.Buffering && state.attemptHasFrame) {
            Transition(state.copy(phase = Phase.Playing), listOf(PlaybackEffect.CancelStallClock))
        } else {
            Transition(state)
        }

    private fun firstFrame(state: PlaybackState): Transition =
        when (state.phase) {
            Phase.Opening, Phase.Buffering ->
                Transition(
                    state.copy(
                        phase = if (state.userPaused) Phase.Paused else Phase.Playing,
                        firstFrameShown = true,
                        attemptHasFrame = true,
                    ),
                    listOf(PlaybackEffect.CancelFirstFrameClock),
                )
            // Only a player that is still held can show a frame. A late one never clears a message.
            else -> Transition(state)
        }

    private fun playhead(
        state: PlaybackState,
        ms: Long,
    ): Transition =
        // The polled playhead does not move during a scrub.
        if (state.scrubTargetMs == null &&
            state.holdsPlayer
        ) {
            Transition(state.copy(playheadMs = ms.coerceAtLeast(0)))
        } else {
            Transition(state)
        }

    private fun firstFrameTimeout(state: PlaybackState): Transition =
        if ((state.phase == Phase.Opening || state.phase == Phase.Buffering) && !state.attemptHasFrame) {
            fail(state, Phase.CouldntPlay)
        } else {
            Transition(state)
        }

    private fun stallTimeout(state: PlaybackState): Transition =
        if (state.phase == Phase.Buffering &&
            state.attemptHasFrame
        ) {
            fail(state, Phase.CouldntPlay)
        } else {
            Transition(state)
        }

    private fun playerError(state: PlaybackState): Transition =
        if (state.holdsPlayer) fail(state, Phase.Unavailable) else Transition(state)

    /** A failure stops and returns the player. It is never reused: Retry asks for a fresh one. */
    private fun fail(
        state: PlaybackState,
        phase: Phase,
    ): Transition =
        Transition(
            state.copy(phase = phase, scrubTargetMs = null, scrubWasPlaying = null),
            listOf(
                PlaybackEffect.CancelFirstFrameClock,
                PlaybackEffect.CancelStallClock,
                PlaybackEffect.Pause,
                PlaybackEffect.ReleasePlayer,
            ),
        )

    private fun rateLimited(
        state: PlaybackState,
        event: EngineReport.RateLimited,
        waitMs: (Long?) -> Long,
    ): Transition {
        if (!state.holdsPlayer) return Transition(state)
        val failed = fail(state, Phase.RateLimited)
        if (state.rateLimitReloads >= PlaybackSpec.RATE_LIMIT_RELOADS) {
            // Out of automatic reloads: Retry stays until the reader asks.
            return failed.copy(state = failed.state.copy(rateLimitWaitMs = null))
        }
        val wait = waitMs(event.retryAfterMs)
        return Transition(
            failed.state.copy(rateLimitWaitMs = wait),
            failed.effects + PlaybackEffect.ScheduleRateLimitReload(wait),
        )
    }

    private fun rateLimitReload(state: PlaybackState): Transition =
        if (state.phase == Phase.RateLimited && state.rateLimitWaitMs != null) {
            freshRequest(state.copy(rateLimitReloads = state.rateLimitReloads + 1))
        } else {
            Transition(state)
        }

    private fun retry(state: PlaybackState): Transition =
        if (state.isFailed) freshRequest(state.copy(rateLimitReloads = 0)) else Transition(state)

    /** One fresh request: cancel server retries, then ask the pool for a new player. */
    private fun freshRequest(state: PlaybackState): Transition =
        Transition(
            state.copy(phase = Phase.Idle, attemptHasFrame = false, rateLimitWaitMs = null),
            listOf(PlaybackEffect.CancelServerRetries, PlaybackEffect.RequestPlayer),
        )

    private fun togglePlay(state: PlaybackState): Transition =
        when {
            state.phase == Phase.Playing || (state.phase == Phase.Buffering && state.attemptHasFrame) ->
                Transition(
                    state.copy(phase = Phase.Paused, userPaused = true),
                    listOf(PlaybackEffect.CancelStallClock, PlaybackEffect.Pause),
                )
            // Still loading: remember the choice and keep loading, so the first-frame clock still holds.
            state.phase == Phase.Opening || state.phase == Phase.Buffering ->
                Transition(
                    state.copy(userPaused = !state.userPaused),
                    listOf(if (state.userPaused) PlaybackEffect.Play else PlaybackEffect.Pause),
                )
            state.phase == Phase.Paused ->
                Transition(state.copy(phase = Phase.Playing, userPaused = false), listOf(PlaybackEffect.Play))
            state.phase == Phase.Ended ->
                Transition(
                    state.copy(phase = Phase.Playing, userPaused = false, playheadMs = 0),
                    listOf(PlaybackEffect.SeekTo(0), PlaybackEffect.Play),
                )
            // No player: one is started.
            state.phase == Phase.Idle || state.phase == Phase.Suspended ->
                Transition(state.copy(userPaused = false), listOf(PlaybackEffect.RequestPlayer))
            // Waiting is already queued; failures leave only through Retry.
            else -> Transition(state)
        }

    private fun scrubTo(
        state: PlaybackState,
        ms: Long,
    ): Transition {
        if (!state.holdsPlayer) return Transition(state)
        val target = state.durationMs?.let { ms.coerceIn(0, it) } ?: ms.coerceAtLeast(0)
        if (state.scrubTargetMs != null) return Transition(state.copy(scrubTargetMs = target))
        val wasPlaying = state.phase == Phase.Playing || state.phase == Phase.Buffering
        return Transition(
            state.copy(
                scrubTargetMs = target,
                scrubWasPlaying = wasPlaying,
                phase = if (state.phase == Phase.Playing) Phase.Paused else state.phase,
            ),
            listOf(PlaybackEffect.CancelStallClock, PlaybackEffect.Pause),
        )
    }

    private fun scrubEnd(state: PlaybackState): Transition {
        val target = state.scrubTargetMs ?: return Transition(state)
        val wasPlaying = state.scrubWasPlaying == true
        val landed = state.copy(scrubTargetMs = null, scrubWasPlaying = null, playheadMs = target)
        val effects = mutableListOf<PlaybackEffect>(PlaybackEffect.SeekTo(target))
        val resume = wasPlaying && !state.userPaused
        val next =
            when {
                resume && (state.phase == Phase.Paused || state.phase == Phase.Ended) ->
                    landed.copy(
                        phase = Phase.Playing,
                    )
                // Scrubbing back from the end of a clip that was not playing leaves it paused there.
                state.phase == Phase.Ended && target < (state.durationMs ?: Long.MAX_VALUE) ->
                    landed.copy(
                        phase = Phase.Paused,
                    )
                else -> landed
            }
        if (resume) effects += PlaybackEffect.Play
        return Transition(next, effects)
    }

    private fun mediaEnded(state: PlaybackState): Transition =
        if (state.phase == Phase.Playing) Transition(state.copy(phase = Phase.Ended)) else Transition(state)

    /** Eviction or the end of the grace: remember the playhead, report not playing and not waiting. */
    private fun released(state: PlaybackState): Transition =
        if (state.holdsPlayer || state.phase == Phase.Waiting) {
            Transition(
                state.copy(phase = Phase.Suspended, scrubTargetMs = null, scrubWasPlaying = null),
                listOf(PlaybackEffect.CancelFirstFrameClock, PlaybackEffect.CancelStallClock),
            )
        } else {
            // A failure stays on screen; releasing the decoder does not clear it.
            Transition(state)
        }
}

/** The 429 wait: at least the server's Retry-After and at least five seconds, plus up to three seconds of jitter. */
object RateLimitWait {
    fun fixedPart(retryAfterMs: Long?): Long =
        maxOf(retryAfterMs ?: 0L, PlaybackSpec.rateLimitMinimumWait.inWholeMilliseconds)

    /** [jitter01] is a uniform sample in `[0, 1)`. */
    fun withJitter(
        retryAfterMs: Long?,
        jitter01: Double,
    ): Long {
        require(jitter01 >= 0.0 && jitter01 < 1.0) { "jitter sample must be in [0, 1), was $jitter01" }
        return fixedPart(retryAfterMs) + (PlaybackSpec.rateLimitJitter.inWholeMilliseconds * jitter01).toLong()
    }
}
