package com.orbin.app.ch

import android.content.Context
import androidx.media3.common.Player
import com.orbin.media.di.VideoMediaEntryPoint
import com.orbin.media.video.MediaVideo
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * The loopback server and cache as the CH scenarios drive it: exactly the caller-compatibility
 * signatures from `docs/media/video-playback-spec.md`, nothing more.
 *
 * Each implementation under comparison supplies one binding. Scenarios are written once against
 * this interface and run against every binding, so old and new are measured by the same code.
 */
interface ChServer {
    fun maxCacheBytes(): Long

    suspend fun setMaxCacheBytes(bytes: Long)

    suspend fun source(url: String): String

    fun watch(url: String)

    fun unwatch(url: String)

    suspend fun prefetch(url: String)

    suspend fun cachedFile(url: String): File?

    suspend fun downloadedFile(url: String): File?

    suspend fun evict(url: String)

    suspend fun cacheSize(): Long

    suspend fun clearCache()

    suspend fun purgeUnwatched()

    fun close()
}

/**
 * One shared playback as the CH scenarios drive it: the caller-compatibility `MediaVideo` surface.
 * Every call must be made on the main thread.
 */
interface ChPlayback {
    val source: String
    var muted: Boolean
    var rate: Float
    var loop: Boolean
    val isPlaying: StateFlow<Boolean>
    val isBuffering: StateFlow<Boolean>
    val hasFirstFrame: StateFlow<Boolean>
    val failed: StateFlow<Boolean>
    val positionMs: StateFlow<Long>
    val durationMs: StateFlow<Long>
    val scrubPositionMs: StateFlow<Long?>
    val player: StateFlow<Player?>

    fun want(
        context: Context,
        owner: Any,
        audible: Boolean = false,
        shownFraction: Float = 1f,
    )

    fun unwant(owner: Any)

    fun togglePlay(context: Context)

    fun startScrub()

    fun scrubTo(targetMs: Long)

    fun endScrub()

    fun release(owner: Any)
}

/** One implementation under comparison. */
interface ChSubject {
    /** `old` or `new`; part of every recording's file name. */
    val name: String

    fun server(context: Context): ChServer

    /** Asks for the shared playback of [source]. Main thread only. */
    fun playback(
        source: String,
        muted: Boolean = true,
    ): ChPlayback
}

/**
 * The implementation that ships today, reached only through the app's Hilt graph and the
 * caller-compatibility signatures. No CH code may import anything from `com.orbin.media.video`
 * except `MediaVideo`, and only here.
 */
object ShippedSubject : ChSubject {
    override val name = "old"

    override fun server(context: Context): ChServer {
        val server =
            EntryPointAccessors
                .fromApplication(context.applicationContext, VideoMediaEntryPoint::class.java)
                .videoServer()
        return object : ChServer {
            override fun maxCacheBytes() = server.maxCacheBytes()

            override suspend fun setMaxCacheBytes(bytes: Long) = server.setMaxCacheBytes(bytes)

            override suspend fun source(url: String) = server.source(url)

            override fun watch(url: String) = server.watch(url)

            override fun unwatch(url: String) = server.unwatch(url)

            override suspend fun prefetch(url: String) = server.prefetch(url)

            override suspend fun cachedFile(url: String) = server.cachedFile(url)

            override suspend fun downloadedFile(url: String) = server.downloadedFile(url)

            override suspend fun evict(url: String) = server.evict(url)

            override suspend fun cacheSize() = server.cacheSize()

            override suspend fun clearCache() = server.clearCache()

            override suspend fun purgeUnwatched() = server.purgeUnwatched()

            override fun close() = server.close()
        }
    }

    override fun playback(
        source: String,
        muted: Boolean,
    ): ChPlayback {
        val video = MediaVideo.obtain(source, muted)
        return object : ChPlayback {
            override val source get() = video.source
            override var muted
                get() = video.muted
                set(value) {
                    video.muted = value
                }
            override var rate
                get() = video.rate
                set(value) {
                    video.rate = value
                }
            override var loop
                get() = video.loop
                set(value) {
                    video.loop = value
                }
            override val isPlaying get() = video.isPlaying
            override val isBuffering get() = video.isBuffering
            override val hasFirstFrame get() = video.hasFirstFrame
            override val failed get() = video.failed
            override val positionMs get() = video.positionMs
            override val durationMs get() = video.durationMs
            override val scrubPositionMs get() = video.scrubPositionMs
            override val player get() = video.player

            override fun want(
                context: Context,
                owner: Any,
                audible: Boolean,
                shownFraction: Float,
            ) = video.want(context, owner, audible, shownFraction)

            override fun unwant(owner: Any) = video.unwant(owner)

            override fun togglePlay(context: Context) = video.togglePlay(context)

            override fun startScrub() = video.startScrub()

            override fun scrubTo(targetMs: Long) = video.scrubTo(targetMs)

            override fun endScrub() = video.endScrub()

            override fun release(owner: Any) = video.release(owner)
        }
    }
}

/** Every implementation the scenarios run against. The clean-room implementation joins in PR6. */
val chSubjects: List<ChSubject> = listOf(ShippedSubject)
