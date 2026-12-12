package com.orbin.playback.android

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.orbin.playback.EngineHost
import com.orbin.playback.EngineReport
import com.orbin.playback.PlayerEngine

/** Builds one ExoPlayer. [requestsAudioFocus] is the mute at creation: only an unmuted player asks for focus. */
@OptIn(UnstableApi::class)
fun interface ExoPlayerFactory {
    fun create(
        requestsAudioFocus: Boolean,
        mediaSourceFactory: MediaSource.Factory,
    ): ExoPlayer
}

/** The production [ExoPlayerFactory]: the main looper, [PlayerBuffering]'s limits, media audio. */
@OptIn(UnstableApi::class)
class DefaultExoPlayerFactory(
    private val context: Context,
) : ExoPlayerFactory {
    override fun create(
        requestsAudioFocus: Boolean,
        mediaSourceFactory: MediaSource.Factory,
    ): ExoPlayer =
        ExoPlayer
            .Builder(context)
            .setLooper(Looper.getMainLooper())
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(PlayerBuffering.loadControl())
            .setAudioAttributes(MEDIA_AUDIO, requestsAudioFocus)
            .build()

    private companion object {
        val MEDIA_AUDIO: AudioAttributes =
            AudioAttributes
                .Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
    }
}

/**
 * The Android [EngineHost]: makes an [ExoEngine] per grant and tears it down off the frame.
 * Main thread only, like the core that calls it.
 *
 * Where a source is opened from is injected: [sourceUri] turns a source into the URI the player
 * opens, and [dataSourceFactory] reads it. PR3 swaps in the loopback server's resolver and its
 * retry cancellation through these seams without changing this class.
 */
@OptIn(UnstableApi::class)
class ExoEngineHost(
    private val playerFactory: ExoPlayerFactory,
    private val dataSourceFactory: DataSource.Factory,
    private val sourceUri: (String) -> Uri = Uri::parse,
    private val cancelRetries: (String) -> Unit = {},
    private val mediaSources: (DataSource.Factory) -> MediaSource.Factory = ::DefaultMediaSourceFactory,
    private val scheduler: MainScheduler = HandlerScheduler(),
    private val wallClockMs: () -> Long = System::currentTimeMillis,
    /** Told when a player cannot be built, so the app can log it. The reader sees Video unavailable. */
    private val onPlayerBuildFailure: (RuntimeException) -> Unit = {},
) : EngineHost<String> {
    private val releases = DeferredReleases(scheduler)

    /** Teardowns waiting to run. Bounded by [DeferredReleases.CAPACITY]. */
    val pendingReleases: Int get() = releases.pendingCount

    // A player that cannot be built must not crash the screen; it shows Video unavailable instead.
    @Suppress("TooGenericExceptionCaught")
    override fun create(
        source: String,
        requestsAudioFocus: Boolean,
        report: (EngineReport) -> Unit,
    ): PlayerEngine {
        val bytes = ByteReports(scheduler) { report(EngineReport.BytesArrived) }
        val sources = mediaSources(countingBytes(dataSourceFactory, bytes)).setLoadErrorHandlingPolicy(NoPlayerRetries)
        // Only building the player is guarded: a mistake in this module's own setup must still fail loudly.
        val player =
            try {
                playerFactory.create(requestsAudioFocus, sources)
            } catch (error: RuntimeException) {
                onPlayerBuildFailure(error)
                bytes.close()
                return UnavailableEngine(scheduler, report)
            }
        return ExoEngine(player, sourceUri(source), scheduler, bytes, wallClockMs, report)
    }

    override fun release(engine: PlayerEngine) {
        when (engine) {
            // A second release of the same engine must not release its player twice.
            is ExoEngine -> if (engine.close()) releases.enqueue { engine.player.release() }
            is UnavailableEngine -> engine.close()
            else -> error("not an engine this host made: $engine")
        }
    }

    override fun cancelServerRetries(source: String) = cancelRetries(source)

    internal companion object {
        /** [base], with every data source it makes reporting its bytes to [bytes]. */
        fun countingBytes(
            base: DataSource.Factory,
            bytes: ByteReports,
        ): DataSource.Factory = DataSource.Factory { base.createDataSource().apply { addTransferListener(bytes) } }
    }
}
