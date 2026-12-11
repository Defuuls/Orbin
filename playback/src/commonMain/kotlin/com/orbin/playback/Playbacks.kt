package com.orbin.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Mute, speed and loop. They apply to the live player at once and are kept for the next one. */
data class PlaybackSettings(
    val muted: Boolean,
    val speed: Float = 1f,
    val loop: Boolean = true,
)

/**
 * Every shared playback in the process, one per source, and the one player pool they share.
 *
 * Main-thread confined: every call, and [scope]'s dispatcher, must be the main thread. Timers run
 * on [scope], so tests drive the clocks with virtual time.
 */
class Playbacks<S : Any>(
    private val scope: CoroutineScope,
    private val host: EngineHost<S>,
    ceiling: Int = PlaybackSpec.PLAYERS,
    /** A uniform sample in `[0, 1)` for the 429 jitter. */
    private val jitter: () -> Double = { Random.nextDouble() },
) {
    private val pool = PlayerPool<SharedPlayback>(ceiling)
    private val live = HashMap<S, SharedPlayback>()

    /** Live players right now. Never above the pool's ceiling. */
    val playerCount: Int get() = pool.holderCount

    /**
     * Hold one reference to [source]'s playback. The first request sets the initial mute; a later
     * request for the same source changes nothing. The last [PlaybackLease.release] destroys it.
     */
    fun acquire(
        source: S,
        muted: Boolean,
    ): PlaybackLease {
        val playback = live.getOrPut(source) { SharedPlayback(source, muted) }
        playback.references++
        return PlaybackLease(playback)
    }

    internal fun applyPool(changes: List<PoolChange<SharedPlayback>>) {
        for (change in changes) {
            when (change) {
                is PoolChange.Granted -> change.key.onGranted()
                is PoolChange.Evicted -> change.key.onEvicted()
                is PoolChange.Refused -> change.key.dispatch(PlaybackEvent.SlotRefused)
            }
        }
    }

    /** One reference to a shared playback. Releasing twice is harmless. */
    inner class PlaybackLease internal constructor(
        val playback: SharedPlayback,
    ) {
        private var released = false

        fun release() {
            if (released) return
            released = true
            playback.references--
            if (playback.references == 0) playback.destroy()
        }
    }

    /** The one playback of [source]. Every surface showing that source observes this. */
    inner class SharedPlayback internal constructor(
        val source: S,
        initialMute: Boolean,
    ) {
        internal var references = 0
        private var destroyed = false

        private val _state = MutableStateFlow(PlaybackState())
        val state: StateFlow<PlaybackState> = _state.asStateFlow()

        private val _settings = MutableStateFlow(PlaybackSettings(muted = initialMute))
        val settings: StateFlow<PlaybackSettings> = _settings.asStateFlow()

        private val _player = MutableStateFlow<PlayerEngine?>(null)

        /** The player held right now, or null. Never a player the core has let go. */
        val player: StateFlow<PlayerEngine?> = _player.asStateFlow()

        /** This playback, as the pool knows it. */
        private val key: SharedPlayback get() = this

        private val surfaces = LinkedHashMap<Any, Importance>()
        private var engineGeneration = 0
        private val inbox = ArrayDeque<PlaybackEvent>()
        private var draining = false

        private var graceJob: Job? = null
        private var firstFrameJob: Job? = null
        private var stallJob: Job? = null
        private var indicatorJob: Job? = null
        private var rateLimitJob: Job? = null

        // Reader and surface calls.

        /** [surface] wants this playback with [importance]. Repeat calls update the importance. */
        fun want(
            surface: Any,
            importance: Importance,
        ) {
            if (destroyed) return
            val newSurface = surface !in surfaces
            surfaces[surface] = importance
            cancelGrace()
            when {
                pool.holds(key) -> applyPool(pool.request(key, strongest()))
                pool.isWaiting(key) -> pool.update(key, strongest())
            }
            applyVolume()
            dispatch(PlaybackEvent.Interest(newSurface))
        }

        fun unwant(surface: Any) {
            if (destroyed || surfaces.remove(surface) == null) return
            if (surfaces.isEmpty()) {
                applyVolume()
                reconcileInterest()
            } else {
                if (pool.holds(key) ||
                    pool.isWaiting(key)
                ) {
                    pool.update(key, strongest())
                }
                applyVolume()
            }
        }

        fun togglePlay() = dispatch(PlaybackEvent.TogglePlay)

        fun scrubTo(ms: Long) = dispatch(PlaybackEvent.ScrubTo(ms))

        fun scrubEnd() = dispatch(PlaybackEvent.ScrubEnd)

        fun retry() = dispatch(PlaybackEvent.Retry)

        fun setMuted(muted: Boolean) = updateSettings(_settings.value.copy(muted = muted))

        fun setSpeed(speed: Float) {
            require(speed > 0f) { "speed must be positive, was $speed" }
            updateSettings(_settings.value.copy(speed = speed))
        }

        fun setLoop(loop: Boolean) = updateSettings(_settings.value.copy(loop = loop))

        private fun updateSettings(next: PlaybackSettings) {
            if (destroyed) return
            _settings.value = next
            _player.value?.let {
                it.setSpeed(next.speed)
                it.setLooping(next.loop)
            }
            applyVolume()
        }

        // Pool callbacks.

        internal fun onGranted() = dispatch(PlaybackEvent.SlotGranted)

        internal fun onEvicted() {
            cancelGrace()
            dropEngine()
            dispatch(PlaybackEvent.Released)
        }

        // The machine.

        internal fun dispatch(event: PlaybackEvent) {
            if (destroyed) return
            inbox.addLast(event)
            if (draining) return
            draining = true
            try {
                while (inbox.isNotEmpty()) {
                    val transition =
                        PlaybackMachine.reduce(_state.value, inbox.removeFirst()) { retryAfterMs ->
                            RateLimitWait.withJitter(retryAfterMs, jitter())
                        }
                    _state.value = transition.state
                    transition.effects.forEach(::run)
                }
            } finally {
                draining = false
            }
            syncLoadingIndicator()
            reconcileInterest()
        }

        private fun run(effect: PlaybackEffect) {
            when (effect) {
                PlaybackEffect.RequestPlayer -> applyPool(pool.request(key, strongest()))
                is PlaybackEffect.Open -> engineForOpen().open(effect.fromMs, effect.paused)
                PlaybackEffect.Play -> _player.value?.play()
                PlaybackEffect.Pause -> _player.value?.pause()
                is PlaybackEffect.SeekTo -> _player.value?.seekTo(effect.ms)
                PlaybackEffect.ReleasePlayer -> {
                    dropEngine()
                    applyPool(pool.release(key))
                }
                PlaybackEffect.CancelServerRetries -> host.cancelServerRetries(source)
                PlaybackEffect.StartFirstFrameClock ->
                    firstFrameJob =
                        restart(firstFrameJob, PlaybackSpec.firstFrameTimeout, PlaybackEvent.FirstFrameTimeout)
                PlaybackEffect.CancelFirstFrameClock -> firstFrameJob = firstFrameJob.cancelled()
                PlaybackEffect.StartStallClock ->
                    stallJob =
                        restart(stallJob, PlaybackSpec.stallTimeout, PlaybackEvent.StallTimeout)
                PlaybackEffect.CancelStallClock -> stallJob = stallJob.cancelled()
                is PlaybackEffect.ScheduleRateLimitReload ->
                    rateLimitJob = restart(rateLimitJob, effect.afterMs.milliseconds, PlaybackEvent.RateLimitReload)
            }
        }

        private fun engineForOpen(): PlayerEngine {
            _player.value?.let { return it }
            val generation = ++engineGeneration
            val settings = _settings.value
            val engine =
                host.create(source, requestsAudioFocus = !settings.muted) { report ->
                    if (generation == engineGeneration && _player.value != null) dispatch(report)
                }
            engine.setSpeed(settings.speed)
            engine.setLooping(settings.loop)
            _player.value = engine
            applyVolume()
            return engine
        }

        private fun dropEngine() {
            val engine = _player.value ?: return
            engineGeneration++
            _player.value = null
            host.release(engine)
        }

        private fun restart(
            job: Job?,
            after: Duration,
            event: PlaybackEvent,
        ): Job {
            job?.cancel()
            return scope.launch {
                delay(after)
                dispatch(event)
            }
        }

        /** The loading indicator may appear after 300 ms of waiting on data. It is never a failure. */
        private fun syncLoadingIndicator() {
            if (_state.value.isWaitingOnData) {
                if (indicatorJob == null && !_state.value.loadingIndicator) {
                    indicatorJob =
                        scope.launch {
                            delay(PlaybackSpec.loadingIndicatorDelay)
                            indicatorJob = null
                            if (!destroyed &&
                                _state.value.isWaitingOnData
                            ) {
                                _state.value = _state.value.copy(loadingIndicator = true)
                            }
                        }
                }
            } else {
                indicatorJob = indicatorJob.cancelled()
                if (_state.value.loadingIndicator) _state.value = _state.value.copy(loadingIndicator = false)
            }
        }

        /**
         * Runs after every batch of events. With no surface interested: leave the pool's queue, and keep a held player only for the
         * handoff grace. The grace is not a hold: if someone is waiting, the pool takes it now.
         */
        private fun reconcileInterest() {
            if (destroyed) return
            // A slot the machine did not open on (it was no longer asking) goes straight back.
            if (pool.holds(key) && !_state.value.holdsPlayer) applyPool(pool.release(key))
            if (surfaces.isEmpty()) leaveWhenNobodyWants()
        }

        private fun leaveWhenNobodyWants() {
            when {
                pool.isWaiting(key) -> {
                    applyPool(pool.unwant(key))
                    dispatch(PlaybackEvent.Released)
                }
                pool.holds(key) && graceJob == null -> {
                    applyPool(pool.unwant(key))
                    if (pool.holds(key)) {
                        graceJob =
                            scope.launch {
                                delay(PlaybackSpec.handoffGrace)
                                graceJob = null
                                if (!destroyed && surfaces.isEmpty() && pool.holds(key)) {
                                    dropEngine()
                                    dispatch(PlaybackEvent.Released)
                                    applyPool(pool.release(key))
                                }
                            }
                    }
                }
            }
        }

        private fun cancelGrace() {
            graceJob = graceJob.cancelled()
        }

        private fun strongest(): Importance = surfaces.values.maxByOrNull { it.rank } ?: Importance.NONE

        /** Audible interest plays at full volume even when muted; otherwise silence. Inline is always silent. */
        private fun applyVolume() {
            _player.value?.setVolume(if (surfaces.values.any { it.audible }) 1f else 0f)
        }

        /** The last release. Does not wait for the handoff grace. */
        internal fun destroy() {
            if (destroyed) return
            listOf(graceJob, firstFrameJob, stallJob, indicatorJob, rateLimitJob).forEach { it?.cancel() }
            dropEngine()
            destroyed = true
            surfaces.clear()
            inbox.clear()
            live.remove(source)
            applyPool(pool.release(key))
        }
    }
}

/** Cancels the job, if any, and returns null to store in its place. */
private fun Job?.cancelled(): Job? {
    this?.cancel()
    return null
}
