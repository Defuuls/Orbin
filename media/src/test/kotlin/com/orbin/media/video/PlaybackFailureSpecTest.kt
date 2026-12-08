package com.orbin.media.video

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.google.common.truth.Truth.assertThat
import com.orbin.ui.tokens.OrbinMotion
import com.orbin.ui.tokens.viewerMotionSpec
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger

/**
 * A late first frame recovers only an internal fault that has not been shown.
 * Once Couldn't play and Retry are on screen, that frame leaves the notice in place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackFailureSpecTest {
    private val clock = ManualPlaybackClock()
    private val freshRequests = AtomicInteger()
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        freshRequests.set(0)
        MediaVideo.clockFactory = { clock }
        MediaVideo.freshRequests = { freshRequests.incrementAndGet() }
        VideoPlayers.mediaSources = { DefaultMediaSourceFactory(it) }
        VideoPlayers.playerFactory = { _, _, _ -> standInPlayer() }
        VideoPlayers.deliverOnMain = { action -> action() }
    }

    @After
    fun tearDown() {
        MediaVideo.resetForTests()
        VideoPlayers.resetForTests()
        MediaVideo.freshRequests = {}
        MediaVideo.clockFactory = { HandlerPlaybackClockFactory() }
    }

    @Test
    fun lateFirstFrameAfterInternalFailureMovesToPlaying() {
        val video = MediaVideo.obtain("https://cdn.example/internal.mp4")
        video.want(context, owner = "card")
        video.noteDecoderFault()

        assertThat(video.failed.value).isTrue()
        assertThat(video.readerMessage.value).isNull()
        assertThat(video.hasFirstFrame.value).isFalse()

        video.noteFirstFrame()
        video.drainPresentQueue()

        assertThat(video.failed.value).isFalse()
        assertThat(video.hasFirstFrame.value).isTrue()
        assertThat(video.isPlaying.value).isTrue()
        assertThat(video.readerMessage.value).isNull()
        assertThat(freshRequests.get()).isEqualTo(0)
    }

    @Test
    fun lateFirstFrameDoesNotClearVisibleCouldntPlayOnlyRetryDoes() {
        val video = MediaVideo.obtain("https://cdn.example/stalled.mp4")
        video.want(context, owner = "viewer")
        val failedPlayer = video.currentPlayer
        clock.advance(PlaybackBudgets.firstFrameTimeout)

        assertThat(video.readerMessage.value).isEqualTo(PlaybackBudgets.COULDNT_PLAY)
        assertThat(video.failed.value).isTrue()

        video.noteFirstFrame()

        assertThat(video.readerMessage.value).isEqualTo(PlaybackBudgets.COULDNT_PLAY)
        assertThat(video.failed.value).isTrue()
        assertThat(video.isPlaying.value).isFalse()
        assertThat(video.hasFirstFrame.value).isFalse()
        assertThat(freshRequests.get()).isEqualTo(0)

        video.retry(context)

        assertThat(freshRequests.get()).isEqualTo(1)
        assertThat(video.readerMessage.value).isNull()
        assertThat(video.failed.value).isFalse()
        assertThat(video.requestGeneration).isEqualTo(1)
        assertThat(video.currentPlayer).isNotSameInstanceAs(failedPlayer)

        video.retry(context)

        assertThat(freshRequests.get()).isEqualTo(1)
    }

    @Test
    fun spec01_twoRequestsShareOnePlaybackUntilTheLastRelease() {
        val first = MediaVideo.obtain("https://cdn.example/shared.mp4", muted = true)
        val second = MediaVideo.obtain("https://cdn.example/shared.mp4", muted = false)
        val other = MediaVideo.obtain("https://cdn.example/other.mp4")

        assertThat(second).isSameInstanceAs(first)
        assertThat(other).isNotSameInstanceAs(first)
        first.release("one")
        second.release("two")
        val fresh = MediaVideo.obtain("https://cdn.example/shared.mp4")

        assertThat(fresh).isNotSameInstanceAs(first)
        assertThat(fresh.positionMs.value).isEqualTo(0L)
    }

    @Test
    fun spec02_secondRequestDoesNotChangeMuteRateOrLoop() {
        val first = MediaVideo.obtain("https://cdn.example/settings.mp4", muted = true)
        first.muted = false
        first.rate = 1.5f
        first.loop = false
        val second = MediaVideo.obtain("https://cdn.example/settings.mp4", muted = true)

        assertThat(second.muted).isFalse()
        assertThat(second.rate).isEqualTo(1.5f)
        assertThat(second.loop).isFalse()
    }

    @Test
    fun spec03_and_spec52_handoffWithinViewerOpenKeepsThePlayer() {
        val video = MediaVideo.obtain("https://cdn.example/handoff.mp4")
        video.want(context, owner = "inline")
        val player = video.currentPlayer
        video.unwant("inline")
        clock.advance(PlaybackBudgets.handoffGraceMs() - 1)
        video.want(context, owner = "viewer", audible = true)

        assertThat(video.currentPlayer).isSameInstanceAs(player)
        assertThat(PlaybackBudgets.handoffGraceMs()).isEqualTo(OrbinMotion.viewerOpen.toLong())
        assertThat(OrbinMotion.viewerReducedCrossfade).isEqualTo(120)
        assertThat(PlaybackBudgets.handoffGraceMs()).isGreaterThan(OrbinMotion.viewerReducedCrossfade.toLong())
        viewerMotionSpec<Float>(opening = false, reduceMotion = true)
    }

    @Test
    fun spec41_indicatorAt300msAndCouldntPlayAt3s() {
        assertThat(PlaybackBudgets.loadingIndicatorDelay).isEqualTo(300L)
        assertThat(PlaybackBudgets.firstFrameTimeout).isEqualTo(3_000L)
        val video = MediaVideo.obtain("https://cdn.example/opening.mp4")
        video.want(context, owner = "viewer")

        clock.advance(299)
        assertThat(video.loadingIndicator.value).isFalse()
        assertThat(video.readerMessage.value).isNull()

        clock.advance(1)
        assertThat(video.loadingIndicator.value).isTrue()
        assertThat(video.failed.value).isFalse()
        assertThat(video.readerMessage.value).isNull()

        clock.advance(2_699)
        assertThat(video.readerMessage.value).isNull()
        assertThat(video.failed.value).isFalse()

        clock.advance(1)
        assertThat(video.readerMessage.value).isEqualTo(PlaybackBudgets.COULDNT_PLAY)
        assertThat(freshRequests.get()).isEqualTo(0)
    }

    @Test
    fun spec53_openingFailsAt3sAndWaitingDoesNotStartTheClock() {
        assertThat(PlaybackBudgets.firstFrameTimeout).isEqualTo(3_000L)
        val opening = MediaVideo.obtain("https://cdn.example/stays-opening.mp4")
        opening.want(context, owner = "viewer")
        clock.advance(2_999)
        assertThat(opening.readerMessage.value).isNull()
        clock.advance(1)
        assertThat(opening.readerMessage.value).isEqualTo(PlaybackBudgets.COULDNT_PLAY)

        repeat(PlaybackBudgets.POOL_CEILING) {
            VideoPlayers.acquire(
                context,
                VideoPlayers.defaultMediaSourceFactory(context),
                priority = interestRank(audible = false, shownFraction = 1f),
                muted = true,
                onEvicted = {},
            )
        }
        val waiting = MediaVideo.obtain("https://cdn.example/waiting.mp4")
        waiting.want(context, owner = "queued", shownFraction = 1f)
        clock.advance(3_000)
        assertThat(waiting.loadingIndicator.value).isFalse()
        assertThat(waiting.readerMessage.value).isNull()
        assertThat(waiting.failed.value).isFalse()
        assertThat(waiting.currentPlayer).isNull()
    }

    @Test
    fun spec42_stallTimeoutIs5sAndOnlyAfterTheFirstFrame() {
        assertThat(PlaybackBudgets.stallTimeout).isEqualTo(5_000L)
        val video = MediaVideo.obtain("https://cdn.example/stall.mp4")
        video.want(context, owner = "viewer")
        video.noteBytesStopped()
        clock.advance(2_999)
        assertThat(video.readerMessage.value).isNull()

        video.noteFirstFrame()
        video.noteBytesStopped()
        clock.advance(4_999)
        assertThat(video.readerMessage.value).isNull()
        clock.advance(1)

        assertThat(video.readerMessage.value).isEqualTo(PlaybackBudgets.COULDNT_PLAY)
        assertThat(freshRequests.get()).isEqualTo(0)
    }

    @Test
    fun silentTakeoverRatioMatchesTheSpecCases() {
        assertThat(PlaybackBudgets.silentTakeoverRatio).isEqualTo(2.0)

        val exact = poolWithLeast(0.20f)
        val tookExact = request(0.40f)
        assertThat(tookExact).isNotNull()
        assertThat(exact.victim.evicted).isTrue()
        releaseAll(exact, tookExact)

        val under = poolWithLeast(0.20f)
        assertThat(request(0.39f)).isNull()
        assertThat(under.victim.evicted).isFalse()
        releaseAll(under, null)

        val near = poolWithLeast(0.50f)
        assertThat(request(0.51f)).isNull()
        assertThat(near.victim.evicted).isFalse()
        releaseAll(near, null)

        val sliver = poolWithLeast(0.05f)
        val tookFull = request(1f)
        assertThat(tookFull).isNotNull()
        assertThat(sliver.victim.evicted).isTrue()
        releaseAll(sliver, tookFull)

        val zero = poolWithLeast(0f)
        val tookVisible = request(0.01f)
        assertThat(tookVisible).isNotNull()
        assertThat(zero.victim.evicted).isTrue()
        releaseAll(zero, tookVisible)

        val silent = holdSilent(shown = 1f, count = PlaybackBudgets.POOL_CEILING)
        val heard = request(interestRank(audible = true, shownFraction = 0f))
        assertThat(heard).isNotNull()
        assertThat(silent.count { it.evicted }).isEqualTo(1)
        releaseHeld(silent, heard)

        val audible = holdAudible(count = PlaybackBudgets.POOL_CEILING)
        assertThat(request(1f)).isNull()
        assertThat(audible.map { it.evicted }).doesNotContain(true)
        audible.forEach { it.lease.release() }
    }

    @Test
    fun spec11_releaseReturnsBeforeDecoderTeardownAndCeilingIsFour() {
        VideoPlayers.playerFactory = { _, _, _ ->
            standInPlayer(onRelease = { Thread.sleep(200) })
        }
        val held = mutableListOf<VideoLease>()
        repeat(PlaybackBudgets.POOL_CEILING) {
            held +=
                checkNotNull(
                    VideoPlayers.acquire(
                        context,
                        VideoPlayers.defaultMediaSourceFactory(context),
                        priority = 1f,
                        muted = true,
                        onEvicted = {},
                    ),
                )
        }
        assertThat(
            VideoPlayers.acquire(
                context,
                VideoPlayers.defaultMediaSourceFactory(context),
                priority = 1f,
                muted = true,
                onEvicted = {},
            ),
        ).isNull()
        val started = System.nanoTime()
        held.forEach { it.release() }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertThat(elapsedMs).isLessThan(200L)
        assertThat(VideoPlayers.heldCount()).isEqualTo(0)
        assertThat(PlaybackBudgets.POOL_CEILING).isEqualTo(4)
    }

    private fun holdSilent(
        shown: Float,
        count: Int,
    ): List<HeldLease> =
        List(count) {
            val held = HeldLease()
            held.lease =
                checkNotNull(
                    VideoPlayers.acquire(
                        context,
                        VideoPlayers.defaultMediaSourceFactory(context),
                        priority = interestRank(audible = false, shownFraction = shown),
                        muted = true,
                        onEvicted = { held.evicted = true },
                    ),
                )
            held
        }

    private fun poolWithLeast(shown: Float): SilentPool {
        val victim = holdSilent(shown = shown, count = 1).single()
        val others = holdSilent(shown = 0.95f, count = PlaybackBudgets.POOL_CEILING - 1)
        return SilentPool(victim, others)
    }

    private fun holdAudible(count: Int): List<HeldLease> =
        List(count) {
            val held = HeldLease()
            held.lease =
                checkNotNull(
                    VideoPlayers.acquire(
                        context,
                        VideoPlayers.defaultMediaSourceFactory(context),
                        priority = interestRank(audible = true, shownFraction = 1f),
                        muted = false,
                        onEvicted = { held.evicted = true },
                    ),
                )
            held
        }

    private fun releaseAll(
        pool: SilentPool,
        taken: VideoLease?,
    ) {
        taken?.release()
        if (!pool.victim.evicted) pool.victim.lease.release()
        pool.others.forEach { if (!it.evicted) it.lease.release() }
    }

    private fun releaseHeld(
        held: List<HeldLease>,
        taken: VideoLease?,
    ) {
        taken?.release()
        held.forEach { if (!it.evicted) it.lease.release() }
    }

    private fun request(priority: Float): VideoLease? =
        VideoPlayers.acquire(
            context,
            VideoPlayers.defaultMediaSourceFactory(context),
            priority = priority,
            muted = true,
            onEvicted = {},
        )

    private class HeldLease {
        lateinit var lease: VideoLease
        var evicted: Boolean = false
    }

    private class SilentPool(
        val victim: HeldLease,
        val others: List<HeldLease>,
    )
}

internal class ManualPlaybackClock : PlaybackClock {
    private var now = 0L
    private val tasks = mutableListOf<Scheduled>()

    override fun schedule(
        delayMs: Long,
        action: () -> Unit,
    ): () -> Unit {
        val task = Scheduled(now + delayMs, action)
        tasks.add(task)
        return { tasks.remove(task) }
    }

    fun advance(ms: Long) {
        now += ms
        val due = tasks.filter { it.atMs <= now }.toList()
        tasks.removeAll(due.toSet())
        due.forEach { it.action() }
    }

    private data class Scheduled(
        val atMs: Long,
        val action: () -> Unit,
    )
}

private class HandlerPlaybackClockFactory : PlaybackClock {
    override fun schedule(
        delayMs: Long,
        action: () -> Unit,
    ): () -> Unit = {}
}

private fun standInPlayer(onRelease: () -> Unit = {}): ExoPlayer {
    val handler =
        InvocationHandler { proxy, method, args ->
            when (method.name) {
                "release" -> {
                    onRelease()
                    null
                }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                "toString" -> "stand-in"
                else -> defaultValue(method)
            }
        }
    return Proxy.newProxyInstance(
        ExoPlayer::class.java.classLoader,
        arrayOf(ExoPlayer::class.java),
        handler,
    ) as ExoPlayer
}

private fun defaultValue(method: Method): Any? =
    when (method.returnType) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        Void.TYPE -> null
        else -> null
    }
