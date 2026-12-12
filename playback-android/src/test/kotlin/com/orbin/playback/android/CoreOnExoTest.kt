package com.orbin.playback.android

import android.graphics.SurfaceTexture
import android.os.Looper
import android.view.Surface
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.orbin.playback.Importance
import com.orbin.playback.Phase
import com.orbin.playback.Playbacks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The :playback core driving real ExoPlayers through this host: the wiring the unit tests cannot
 * see. The core's clocks run on virtual time; the players run on Media3's fake clock.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoreOnExoTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val scheduler = FakeScheduler()
    private val built = mutableListOf<ExoPlayer>()
    private val host =
        ExoEngineHost(
            playerFactory = testPlayers(context) { _, player -> built += player },
            dataSourceFactory = { error("fake media reads no data source") },
            mediaSources = { fakeMedia() },
            scheduler = scheduler,
        )

    private fun TestScope.settle() {
        repeat(3) {
            shadowOf(Looper.getMainLooper()).idle()
            scheduler.runDue()
            runCurrent()
        }
    }

    private fun coreTest(body: TestScope.(Playbacks<String>) -> Unit) =
        runTest {
            val playbacks = Playbacks(backgroundScope, host)
            try {
                body(playbacks)
            } finally {
                built.filterNot { it.isReleased }.forEach { it.release() }
            }
        }

    @Test
    fun aGrantedPlaybackReachesPlayingOnTheRealPlayersFirstFrame() =
        coreTest { playbacks ->
            val playback = playbacks.acquire(CLIP, muted = true).playback
            playback.want("inline", INLINE)
            assertThat(playback.state.value.phase).isEqualTo(Phase.Opening)

            val player = playback.player.value!!.mediaPlayer() as ExoPlayer
            val surfaceTexture = SurfaceTexture(0)
            val surface = Surface(surfaceTexture)
            player.setVideoSurface(surface)
            TestPlayerRunHelper.runUntilRenderedFirstFrame(player)
            settle()

            assertThat(playback.state.value.phase).isEqualTo(Phase.Playing)
            assertThat(playback.state.value.firstFrameShown).isTrue()
            assertThat(playback.state.value.durationMs).isEqualTo(10_000)
            assertThat(player.volume).isEqualTo(0f)
            surface.release()
            surfaceTexture.release()
        }

    @Test
    fun theFirstFrameClockStillFailsAPlayerThatNeverShowsAFrame() =
        coreTest { playbacks ->
            val playback = playbacks.acquire(CLIP, muted = true).playback
            playback.want("inline", INLINE)
            // No surface, so the fake video renderer never shows a frame.
            settle()

            advanceTimeBy(3_001)
            settle()

            assertThat(playback.state.value.failure).isNotNull()
            assertThat(playback.player.value).isNull()
            scheduler.runDue()
            assertThat(built.single().isReleased).isTrue()
        }

    /** Part of T3 (the server half, no new origin fetch, comes with PR3), so it carries no t3_ marker. */
    @Test
    fun aHandoffWithinTheGraceKeepsTheSamePlayer() =
        coreTest { playbacks ->
            val playback = playbacks.acquire(CLIP, muted = true).playback
            playback.want("inline", INLINE)
            settle()
            val first = playback.player.value

            playback.unwant("inline")
            advanceTimeBy(200)
            runCurrent()
            playback.want("fullscreen", FULLSCREEN)
            settle()

            assertThat(playback.player.value).isSameInstanceAs(first)
            assertThat(built).hasSize(1)
            assertThat((first!!.mediaPlayer() as ExoPlayer).volume).isEqualTo(1f)
        }

    @Test
    fun t4_afterTheGraceThePlayerIsReleasedOffTheFrame() =
        coreTest { playbacks ->
            val playback = playbacks.acquire(CLIP, muted = true).playback
            playback.want("inline", INLINE)
            settle()

            playback.unwant("inline")
            advanceTimeBy(221)
            runCurrent()

            assertThat(playback.player.value).isNull()
            assertThat(built.single().isReleased).isFalse()
            assertThat(host.pendingReleases).isEqualTo(1)
            scheduler.runDue()
            assertThat(built.single().isReleased).isTrue()
        }

    private companion object {
        const val CLIP = "https://example.invalid/clip.mp4"
        val INLINE = Importance(audible = false, shownFraction = 1f)
        val FULLSCREEN = Importance(audible = true, shownFraction = 1f)
    }
}
