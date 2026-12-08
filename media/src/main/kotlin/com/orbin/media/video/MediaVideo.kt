package com.orbin.media.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.orbin.media.di.VideoMediaEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * One shared playback for a source. Surfaces declare interest; they do not own the decoder.
 */
@Suppress("TooManyFunctions")
class MediaVideo internal constructor(
    val source: String,
    initialMuted: Boolean,
    private val clock: TaskClock,
    private val suppliedServer: VideoServer?,
    private val engineFactory: ((EngineSignals) -> PlaybackEngine)?,
) {
    private val machine = PlaybackMachine(initialMuted, clock)
    private val playingFlow = MutableStateFlow(false)
    private val bufferingFlow = MutableStateFlow(false)
    private val firstFrameFlow = MutableStateFlow(false)
    private val failedFlow = MutableStateFlow(false)
    private val positionFlow = MutableStateFlow(0L)
    private val durationFlow = MutableStateFlow(0L)
    private val scrubFlow = MutableStateFlow<Long?>(null)
    private val playerFlow = MutableStateFlow<Player?>(null)
    private val messageFlow = MutableStateFlow<String?>(null)
    private val loadingFlow = MutableStateFlow(false)
    private var engine: PlaybackEngine? = null
    private var resolved: String? = null
    private var originFetches: Int = 0
    private var destroyed = false
    private var pollsArmed = false
    private var retryFresh = false
    private val signals =
        object : EngineSignals {
            override fun buffering(active: Boolean) =
                onMain {
                    machine.onBuffering(active)
                    publish()
                }

            override fun firstFrame() =
                onMain {
                    machine.onFirstFrame()
                    publish()
                }

            override fun unavailable() =
                onMain {
                    machine.onUnavailable()
                    publish()
                }

            override fun ended() =
                onMain {
                    machine.onEnded()
                    publish()
                }

            override fun timeline(
                positionMs: Long,
                durationMs: Long,
            ) = onMain {
                machine.tick(positionMs, durationMs)
                publish()
            }
        }

    var muted: Boolean
        get() = machine.muted
        set(value) {
            machine.muted = value
            applyTransport()
        }

    var rate: Float
        get() = machine.speed
        set(value) {
            machine.speed = value
            applyTransport()
        }

    var loop: Boolean
        get() = machine.loop
        set(value) {
            machine.loop = value
            applyTransport()
        }

    val isPlaying: StateFlow<Boolean> = playingFlow
    val isBuffering: StateFlow<Boolean> = bufferingFlow
    val hasFirstFrame: StateFlow<Boolean> = firstFrameFlow
    val failed: StateFlow<Boolean> = failedFlow
    val positionMs: StateFlow<Long> = positionFlow
    val durationMs: StateFlow<Long> = durationFlow
    val scrubPositionMs: StateFlow<Long?> = scrubFlow
    val player: StateFlow<Player?> = playerFlow
    val failureMessage: StateFlow<String?> = messageFlow
    val showLoading: StateFlow<Boolean> = loadingFlow
    val currentPlayer: Player?
        get() = engine?.player
    val priority: Float
        get() = machine.priority
    val allowsPictureInPicture: Boolean
        get() = machine.pipPermitted

    fun want(
        context: Context,
        owner: Any,
        audible: Boolean = false,
        shownFraction: Float = 1f,
    ) {
        onMain {
            if (destroyed) return@onMain
            val play = machine.want(owner, audible, shownFraction, playerHeld = engine != null)
            publish()
            if (!play) {
                applyTransport()
                return@onMain
            }
            if (engine == null) {
                acquire(context)
            } else {
                applyTransport()
            }
        }
    }

    fun unwant(owner: Any) {
        onMain {
            if (destroyed) return@onMain
            machine.unwant(owner)
            publish()
        }
    }

    fun togglePlay(context: Context) {
        onMain {
            if (destroyed) return@onMain
            when (machine.toggle()) {
                ToggleAction.PAUSE -> applyTransport()
                ToggleAction.PLAY -> if (engine == null) acquire(context) else applyTransport()
                ToggleAction.RESTART -> {
                    engine?.seek(0L)
                    if (engine == null) acquire(context) else applyTransport()
                }
            }
            publish()
        }
    }

    fun startScrub() =
        onMain {
            machine.startScrub()
            applyTransport()
            publish()
        }

    fun scrubTo(targetMs: Long) =
        onMain {
            machine.scrubTo(targetMs)
            publish()
        }

    fun endScrub() =
        onMain {
            val target = machine.endScrub()
            engine?.seek(target)
            applyTransport()
            publish()
        }

    fun prefetch(context: Context) {
        if (!isRemote(source)) return
        val server = server(context) ?: return
        thread(isDaemon = true, name = "playback-prefetch") {
            runBlocking { server.prefetch(source) }
        }
    }

    fun retry(context: Context) {
        onMain {
            if (destroyed) return@onMain
            retryFresh = true
            resolved = null
            releaseEngine()
            machine.retry()
            publish()
            acquire(context)
        }
    }

    /** Rotation and other configuration changes keep this player and do not open a new origin fetch. */
    fun configurationChanged() = onMain { applyTransport() }

    fun setForeground(active: Boolean) =
        onMain {
            machine.setForeground(active)
            applyTransport()
            publish()
        }

    fun release(owner: Any) {
        onMain {
            machine.unwant(owner)
            val last =
                synchronized(registry) {
                    val holder = registry[source] ?: return@onMain
                    holder.refs -= 1
                    if (holder.refs <= 0) {
                        registry.remove(source)
                        true
                    } else {
                        false
                    }
                }
            if (last) {
                destroyed = true
                machine.discard()
                releaseEngine()
                publish()
            }
        }
    }

    internal fun originFetchCount(): Int = originFetches

    private fun acquire(context: Context) {
        val factory = engineFactory
        if (factory != null) {
            engine = factory(signals)
            machine.grantPlayer()
            load(context)
            publish()
            return
        }
        val app = context.applicationContext
        val mediaSource = VideoPlayers.defaultMediaSourceFactory(app)
        val rank = machine.rank()
        val lease =
            VideoPlayers.acquire(
                context = app,
                mediaSourceFactory = mediaSource,
                priority = rank.priority,
                muted = machine.volume == PlaybackMachine.SILENT_VOLUME,
                onEvicted = { onMain { onEvicted(context) } },
                onGranted = { granted -> onMain { accept(context, LeaseEngine(granted, signals)) } },
            )
        if (lease == null) {
            machine.poolRefused()
            publish()
            return
        }
        accept(context, LeaseEngine(lease, signals))
    }

    private fun accept(
        context: Context,
        created: PlaybackEngine,
    ) {
        if (destroyed) {
            created.release()
            return
        }
        engine = created
        machine.grantPlayer()
        load(context)
        publish()
    }

    private fun onEvicted(context: Context) {
        engine = null
        machine.evicted()
        publish()
        if (!destroyed && machine.phase == PlaybackPhase.Waiting) acquire(context)
    }

    private fun load(context: Context) {
        val existing = resolved
        if (existing != null) {
            startEngine(existing)
            return
        }
        val server = server(context)
        thread(isDaemon = true, name = "playback-resolve") {
            val target =
                if (server == null || !isRemote(source)) {
                    source
                } else if (retryFresh) {
                    retryFresh = false
                    originFetches += 1
                    runBlocking { server.retry(source) }
                } else {
                    originFetches += 1
                    runBlocking { server.source(source) }
                }
            onMain {
                if (destroyed) return@onMain
                resolved = target
                if (server?.couldntPlay(source) == true) {
                    machine.showCouldntPlay()
                    publish()
                    return@onMain
                }
                startEngine(target)
            }
        }
    }

    private fun startEngine(target: String) {
        val created = engine ?: return
        created.load(
            uri = target,
            startMs = machine.rememberedMs,
            speed = machine.speed,
            loop = machine.loop,
            volume = machine.volume,
            play = machine.playing,
        )
        armPoll()
        publish()
    }

    private fun applyTransport() {
        engine?.apply(speed = machine.speed, loop = machine.loop, volume = machine.volume, play = machine.playing)
        if (machine.playing) {
            (engine as? LeaseEngine)?.claimActive()
        }
    }

    private fun armPoll() {
        if (pollsArmed) return
        pollsArmed = true
        schedulePoll()
    }

    private fun schedulePoll() {
        clock.schedule(PlaybackBudgets.PLAYHEAD_POLL_MS) {
            if (destroyed) return@schedule
            engine?.let { machine.tick(it.positionMs(), it.durationMs()) }
            publish()
            schedulePoll()
        }
    }

    private fun releaseEngine() {
        engine?.release()
        engine = null
        playerFlow.value = null
    }

    private fun publish() {
        playingFlow.value = machine.playing
        bufferingFlow.value = machine.buffering
        firstFrameFlow.value = machine.hasFirstFrame
        failedFlow.value = machine.failed
        positionFlow.value = machine.positionMs
        durationFlow.value = machine.durationMs
        scrubFlow.value = machine.scrubMs
        playerFlow.value = engine?.player
        messageFlow.value = machine.message
        loadingFlow.value = machine.showLoading
    }

    private fun server(context: Context): VideoServer? =
        suppliedServer
            ?: runCatching {
                EntryPointAccessors
                    .fromApplication(
                        context.applicationContext,
                        VideoMediaEntryPoint::class.java,
                    ).videoServer()
            }.getOrNull()

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else Handler(Looper.getMainLooper()).post(block)
    }

    companion object {
        private val registry = ConcurrentHashMap<String, Holder>()

        fun obtain(
            source: String,
            muted: Boolean = true,
        ): MediaVideo = open(source, muted, clock = MainTaskClock(), server = null, engineFactory = null)

        internal fun open(
            source: String,
            muted: Boolean = true,
            clock: TaskClock,
            server: VideoServer?,
            engineFactory: ((EngineSignals) -> PlaybackEngine)?,
        ): MediaVideo =
            synchronized(registry) {
                val existing = registry[source]
                if (existing != null) {
                    existing.refs += 1
                    existing.video
                } else {
                    val created = MediaVideo(source, muted, clock, server, engineFactory)
                    registry[source] = Holder(created, 1)
                    created
                }
            }
    }

    private class Holder(
        val video: MediaVideo,
        var refs: Int,
    )
}

internal fun isRemote(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")

internal interface EngineSignals {
    fun buffering(active: Boolean)

    fun firstFrame()

    fun unavailable()

    fun ended()

    fun timeline(
        positionMs: Long,
        durationMs: Long,
    )
}

internal interface PlaybackEngine {
    val player: Player?

    fun load(
        uri: String,
        startMs: Long,
        speed: Float,
        loop: Boolean,
        volume: Float,
        play: Boolean,
    )

    fun apply(
        speed: Float,
        loop: Boolean,
        volume: Float,
        play: Boolean,
    )

    fun seek(ms: Long)

    fun positionMs(): Long

    fun durationMs(): Long

    fun release()
}

internal class MainTaskClock : TaskClock {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(
        delayMs: Long,
        block: () -> Unit,
    ): ClockTask {
        val runnable = Runnable { block() }
        handler.postDelayed(runnable, delayMs)
        return ClockTask { handler.removeCallbacks(runnable) }
    }
}

@Suppress("UnsafeOptInUsageError")
internal class LeaseEngine(
    private val lease: VideoLease,
    signals: EngineSignals,
) : PlaybackEngine {
    override val player: Player = lease.player

    init {
        player.addListener(
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    signals.buffering(playbackState == Player.STATE_BUFFERING)
                    signals.timeline(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
                    if (playbackState == Player.STATE_ENDED) signals.ended()
                }

                override fun onRenderedFirstFrame() {
                    signals.firstFrame()
                }

                override fun onPlayerError(error: PlaybackException) {
                    signals.unavailable()
                }
            },
        )
    }

    override fun load(
        uri: String,
        startMs: Long,
        speed: Float,
        loop: Boolean,
        volume: Float,
        play: Boolean,
    ) {
        player.setMediaItem(MediaItem.fromUri(uri))
        apply(speed, loop, volume, play)
        player.prepare()
        if (startMs > 0L) player.seekTo(startMs)
    }

    override fun apply(
        speed: Float,
        loop: Boolean,
        volume: Float,
        play: Boolean,
    ) {
        player.setPlaybackSpeed(speed)
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.volume = volume
        if (play) claimActive() else player.playWhenReady = false
    }

    override fun seek(ms: Long) {
        player.seekTo(ms.coerceAtLeast(0L))
    }

    override fun positionMs(): Long = player.currentPosition.coerceAtLeast(0L)

    override fun durationMs(): Long = player.duration.coerceAtLeast(0L)

    override fun release() {
        lease.release()
    }

    fun claimActive() {
        VideoPlayers.setAdvancing(lease, true)
    }
}
