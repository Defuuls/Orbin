@file:Suppress("ReturnCount")

package com.orbin.media.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.orbin.media.di.VideoMediaDataSource
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.ArrayDeque
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * At most [PlaybackBudgets.POOL_CEILING] players exist at once.
 * One of them may advance its playhead. Releasing a player returns before its decoder is torn down.
 */
object VideoPlayers {
    private val lock = Any()
    private val leases = ArrayList<VideoLease>()
    private val waiting = ArrayList<() -> Unit>()
    private val releases = ArrayDeque<ExoPlayer>()
    private val releaseLock = ReentrantLock()
    private val releaseReady = releaseLock.newCondition()
    private var reserved = 0

    @Suppress("UnsafeOptInUsageError")
    internal var playerFactory: (Context, DefaultMediaSourceFactory, Boolean) -> ExoPlayer =
        { context, sources, muted -> newPlayer(context, sources, muted) }

    internal var mediaSources: ((Context) -> DefaultMediaSourceFactory)? = null

    internal var deliverOnMain: ((() -> Unit) -> Unit) = { block ->
        val main = runCatching { Looper.getMainLooper() }.getOrNull()
        if (main == null || Looper.myLooper() == main) {
            block()
        } else {
            Handler(main).post(block)
        }
    }

    init {
        Thread(
            {
                while (!Thread.currentThread().isInterrupted) {
                    val player =
                        releaseLock.withLock {
                            while (releases.isEmpty()) releaseReady.await()
                            releases.removeFirst()
                        }
                    runCatching { player.release() }
                }
            },
            "orbin-player-release",
        ).apply {
            isDaemon = true
            start()
        }
    }

    fun acquire(
        context: Context,
        mediaSourceFactory: DefaultMediaSourceFactory,
        priority: Float,
        muted: Boolean,
        onEvicted: () -> Unit,
    ): VideoLease? {
        val victim =
            synchronized(lock) {
                if (leases.size + reserved < PlaybackBudgets.POOL_CEILING) {
                    reserved += 1
                    null
                } else {
                    val chosen = victimFor(priority) ?: return null
                    leases.remove(chosen)
                    reserved += 1
                    chosen
                }
            }
        if (victim != null) {
            deliverOnMain(victim.onEvicted)
            enqueueRelease(victim.player)
        }
        val player = playerFactory(context, mediaSourceFactory, muted)
        val lease = VideoLease(player, priority, wanted = true, onEvicted = onEvicted)
        synchronized(lock) {
            reserved -= 1
            leases.add(lease)
        }
        return lease
    }

    fun release(lease: VideoLease) {
        synchronized(lock) { leases.remove(lease) }
        enqueueRelease(lease.player)
        notifyWaiting()
    }

    fun defaultMediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        mediaSources?.let { return it(context) }
        return runCatching { factoryFromGraph(context) }.getOrElse { DefaultMediaSourceFactory(context) }
    }

    internal fun listen(listener: () -> Unit) {
        synchronized(lock) { waiting.add(listener) }
    }

    internal fun heldCount(): Int = synchronized(lock) { leases.size + reserved }

    internal fun claimActive(lease: VideoLease) {
        synchronized(lock) {
            leases.forEach { other ->
                if (other !== lease) other.player.playWhenReady = false
            }
        }
    }

    internal fun resetForTests() {
        val held =
            synchronized(lock) {
                val copy = leases.toList()
                leases.clear()
                waiting.clear()
                reserved = 0
                copy
            }
        held.forEach { enqueueRelease(it.player) }
    }

    internal fun onWantedCleared() {
        notifyWaiting()
    }

    private fun notifyWaiting() {
        val listeners = synchronized(lock) { waiting.toList() }
        if (listeners.isEmpty()) return
        deliverOnMain {
            listeners.forEach { listener -> listener() }
        }
    }

    /**
     * Who gives up a slot when none are free.
     *
     * A surface that may be heard outranks every silent surface, so a heard request takes a
     * silent holder and a silent request never takes a heard one. Between two silent surfaces
     * the spec ranks by on-screen fraction: the request takes the least important wanted player
     * only when [silentFractionTakes] says it covers at least [PlaybackBudgets.silentTakeoverRatio]
     * times as much of the screen. When several holders share that lowest rank, any one of them
     * may be taken. A player nobody wants may be taken by any request.
     */
    private fun victimFor(priority: Float): VideoLease? {
        val unwanted = leases.filter { !it.wanted }
        if (unwanted.isNotEmpty()) return leastOf(unwanted)
        val least = leastOf(leases) ?: return null
        if (!wantedYieldsTo(priority, least.priority)) return null
        return least
    }

    private fun leastOf(candidates: List<VideoLease>): VideoLease? {
        val lowest = candidates.minOfOrNull { it.priority } ?: return null
        return candidates.first { it.priority == lowest }
    }

    private fun wantedYieldsTo(
        request: Float,
        holder: Float,
    ): Boolean {
        val requestHeard = priorityMayBeHeard(request)
        val holderHeard = priorityMayBeHeard(holder)
        if (requestHeard && !holderHeard) return true
        if (!requestHeard && holderHeard) return false
        return silentFractionTakes(shownFractionOf(request), shownFractionOf(holder))
    }

    private fun enqueueRelease(player: ExoPlayer) {
        releaseLock.withLock {
            if (releases.size >= MAX_PENDING_RELEASES) releases.removeFirst()
            releases.addLast(player)
            releaseReady.signalAll()
        }
    }

    @Suppress("UnsafeOptInUsageError")
    private fun newPlayer(
        context: Context,
        sources: DefaultMediaSourceFactory,
        muted: Boolean,
    ): ExoPlayer =
        ExoPlayer
            .Builder(context)
            .setMediaSourceFactory(sources)
            .build()
            .also { player ->
                player.volume = if (muted) 0f else 1f
                player.setAudioAttributes(mediaAudio(), !muted)
            }

    @Suppress("UnsafeOptInUsageError")
    private fun factoryFromGraph(context: Context): DefaultMediaSourceFactory {
        val dataSource =
            EntryPointAccessors
                .fromApplication(context.applicationContext, PlayerSourcePoint::class.java)
                .videoDataSourceFactory()
        return DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource)
    }

    @Suppress("UnsafeOptInUsageError")
    private fun mediaAudio(): AudioAttributes =
        AudioAttributes
            .Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

    private const val MAX_PENDING_RELEASES = 16
}

class VideoLease internal constructor(
    val player: ExoPlayer,
    priority: Float,
    wanted: Boolean,
    internal val onEvicted: () -> Unit,
) {
    var priority: Float = priority
        internal set

    var wanted: Boolean = wanted
        set(value) {
            field = value
            if (!value) VideoPlayers.onWantedCleared()
        }

    fun release() {
        VideoPlayers.release(this)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PlayerSourcePoint {
    @VideoMediaDataSource
    fun videoDataSourceFactory(): DataSource.Factory
}
