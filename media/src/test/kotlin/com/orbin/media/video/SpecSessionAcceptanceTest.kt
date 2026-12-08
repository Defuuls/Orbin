package com.orbin.media.video

import android.content.Context
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpecSessionAcceptanceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `acceptance 1 and 2 requests share a playback and a later request keeps mute speed and loop`() {
        val source = "https://example.com/shared.mp4"
        val first = MediaVideo.obtain(source, muted = true)
        val second = MediaVideo.obtain(source, muted = false)
        assertThat(second).isSameInstanceAs(first)
        assertThat(second.muted).isTrue()
        second.rate = 1.5f
        second.loop = false
        val third = MediaVideo.obtain(source, muted = true)
        assertThat(third.rate).isEqualTo(1.5f)
        assertThat(third.loop).isFalse()
        val owner = Any()
        first.release(owner)
        second.release(Any())
        third.release(Any())
        val fresh = MediaVideo.obtain(source)
        assertThat(fresh).isNotSameInstanceAs(first)
        assertThat(fresh.positionMs.value).isEqualTo(0L)
        assertThat(fresh.rate).isEqualTo(1f)
        fresh.release(owner)
    }

    @Test
    fun `acceptance 3 and 48 a handoff keeps the player and rotation does not fetch again`() {
        val gate = RecordingEngine()
        val video =
            MediaVideo.open(
                source = "file:///tmp/handoff.mp4",
                clock = MainTaskClock(),
                server = null,
                engineFactory = { signals -> gate.bind(signals) },
            )
        val owner = Any()
        video.want(context, owner, audible = false, shownFraction = 1f)
        waitUntil { gate.loads == 1 }
        gate.signals.firstFrame()
        video.unwant(owner)
        video.want(context, owner, audible = true, shownFraction = 1f)
        idle()
        video.configurationChanged()
        assertThat(gate.loads).isEqualTo(1)
        assertThat(gate.volume).isEqualTo(1f)
        video.release(owner)
    }

    @Test
    fun `acceptance 5 speed and loop are applied on the live player`() {
        val gate = RecordingEngine()
        val video =
            MediaVideo.open(
                source = "file:///tmp/rate.mp4",
                clock = MainTaskClock(),
                server = null,
                engineFactory = { signals -> gate.bind(signals) },
            )
        video.want(context, "owner", audible = true, shownFraction = 1f)
        waitUntil { gate.loads == 1 }
        video.rate = 1.75f
        video.loop = false
        assertThat(gate.speed).isEqualTo(1.75f)
        assertThat(gate.loop).isFalse()
        video.release("owner")
    }

    @Test
    fun `acceptance 10 and 38 the pool takes a clearly larger silent request and feeds a waiter`() {
        val factory = VideoPlayers.defaultMediaSourceFactory(context)
        val held = mutableListOf<VideoLease>()
        var evictedOnMain = false
        try {
            repeat(PlaybackBudgets.POOL_CEILING) {
                held +=
                    checkNotNull(
                        VideoPlayers.acquire(
                            context,
                            factory,
                            priority = 0.20f,
                            muted = true,
                            onEvicted = { evictedOnMain = Looper.myLooper() == Looper.getMainLooper() },
                        ),
                    )
            }
            val taken =
                VideoPlayers.acquire(context, factory, priority = 0.40f, muted = true, onEvicted = {})
            assertThat(taken).isNotNull()
            assertThat(evictedOnMain).isTrue()
            assertThat(VideoPlayers.liveCount()).isAtMost(PlaybackBudgets.POOL_CEILING)
            val refused = AtomicGranted()
            val blocked =
                VideoPlayers.acquire(
                    context,
                    factory,
                    priority = 0.39f,
                    muted = true,
                    onEvicted = {},
                    onGranted = { lease ->
                        refused.granted = true
                        lease.release()
                    },
                )
            assertThat(blocked).isNull()
            taken!!.release()
            idle()
            assertThat(refused.granted).isTrue()
            assertThat(VideoPlayers.liveCount()).isAtMost(PlaybackBudgets.POOL_CEILING)
        } finally {
            held.forEach { runCatching { it.release() } }
            idle()
        }
    }

    @Test
    fun `a real player prepares a loopback media item at the request speed and loop`() {
        val clip = javaClass.getResourceAsStream("/com/orbin/media/video/playable-portion.mp4")!!.readBytes()
        val origin = MockWebServer()
        origin.enqueue(MockResponse().setHeader("Content-Type", "video/mp4").setBody(Buffer().write(clip)))
        origin.start()
        val root = Files.createTempDirectory("real-player").toFile()
        val server = VideoServer(root, OkHttpClient())
        val player = ExoPlayer.Builder(context).build()
        try {
            val remote = origin.url("/clip.mp4").toString()
            val loopback = runBlocking { server.source(remote) }
            player.setMediaItem(
                androidx.media3.common.MediaItem
                    .fromUri(loopback),
            )
            player.setPlaybackSpeed(1.25f)
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.prepare()
            player.playWhenReady = true
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertThat(
                player.currentMediaItem
                    ?.localConfiguration
                    ?.uri
                    ?.toString(),
            ).isEqualTo(loopback)
            assertThat(player.playbackParameters.speed).isWithin(0.01f).of(1.25f)
            assertThat(player.repeatMode).isEqualTo(Player.REPEAT_MODE_ONE)
            if (player.duration > 0L) {
                assertThat(player.currentPosition).isAtLeast(0L)
            }
        } finally {
            player.release()
            server.close()
            origin.shutdown()
            root.deleteRecursively()
        }
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline =
            System.nanoTime() +
                java.util.concurrent.TimeUnit.SECONDS
                    .toNanos(3)
        while (System.nanoTime() < deadline && !condition()) {
            Thread.sleep(20)
            idle()
        }
    }

    private class RecordingEngine : PlaybackEngine {
        lateinit var signals: EngineSignals
        var loads: Int = 0
        var speed: Float = 1f
        var loop: Boolean = true
        var volume: Float = 0f
        override val player: Player? = null

        fun bind(signals: EngineSignals): PlaybackEngine {
            this.signals = signals
            return this
        }

        override fun load(
            uri: String,
            startMs: Long,
            speed: Float,
            loop: Boolean,
            volume: Float,
            play: Boolean,
        ) {
            loads += 1
            this.speed = speed
            this.loop = loop
            this.volume = volume
        }

        override fun apply(
            speed: Float,
            loop: Boolean,
            volume: Float,
            play: Boolean,
        ) {
            this.speed = speed
            this.loop = loop
            this.volume = volume
        }

        override fun seek(ms: Long) = Unit

        override fun positionMs(): Long = 0L

        override fun durationMs(): Long = 0L

        override fun release() = Unit
    }

    private class AtomicGranted {
        var granted: Boolean = false
    }
}
