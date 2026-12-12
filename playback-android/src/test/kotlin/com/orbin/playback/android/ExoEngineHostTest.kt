package com.orbin.playback.android

import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Looper
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.test.utils.ExoPlayerTestRunner
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.orbin.playback.EngineReport
import com.orbin.playback.PlayerEngine
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExoEngineHostTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val scheduler = FakeScheduler()
    private val reports = mutableListOf<EngineReport>()
    private val built = mutableListOf<ExoPlayer>()
    private val focusRequests = mutableListOf<Boolean>()
    private val cancelled = mutableListOf<String>()
    private val surfaceTexture = SurfaceTexture(0)
    private val surface = Surface(surfaceTexture)

    private val testPlayers =
        testPlayers(context) { requestsAudioFocus, player ->
            focusRequests += requestsAudioFocus
            built += player
        }

    private fun host(
        players: ExoPlayerFactory = testPlayers,
        mediaSources: (DataSource.Factory) -> MediaSource.Factory = { fakeMedia() },
        dataSources: DataSource.Factory = DataSource.Factory { ByteArrayDataSource(ByteArray(0)) },
    ) = ExoEngineHost(
        playerFactory = players,
        dataSourceFactory = dataSources,
        cancelRetries = { cancelled += it },
        mediaSources = mediaSources,
        scheduler = scheduler,
        wallClockMs = { NOW },
    )

    private fun ExoEngineHost.engine(
        source: String = CLIP,
        requestsAudioFocus: Boolean = false,
    ): ExoEngine = create(source, requestsAudioFocus) { reports += it } as ExoEngine

    /** Let the player's main-looper callbacks run, then deliver what the engine posted. */
    private fun settle() {
        shadowOf(Looper.getMainLooper()).idle()
        scheduler.runDue()
    }

    @After
    fun tearDown() {
        built.forEach { it.release() }
        surface.release()
        surfaceTexture.release()
    }

    @Test
    fun noReportIsDeliveredInsideOpenOnlyAfterItReturns() {
        val engine = host().engine()
        engine.player.setVideoSurface(surface)

        engine.open(fromMs = 0, paused = false)
        assertThat(reports).isEmpty()

        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        TestPlayerRunHelper.advance(engine.player).ignoringNonFatalErrors().untilPendingCommandsAreFullyHandled()
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(reports).isEmpty()

        scheduler.runDue()
        assertThat(reports).contains(EngineReport.WaitingOnData)
        assertThat(reports).contains(EngineReport.Duration(FAKE_DURATION_MS))
    }

    @Test
    fun theFirstRenderedFrameIsReportedOnce() {
        val engine = host().engine()
        engine.player.setVideoSurface(surface)
        engine.open(fromMs = 0, paused = false)

        TestPlayerRunHelper.runUntilRenderedFirstFrame(engine.player)
        engine.seekTo(1_000)
        TestPlayerRunHelper.advance(engine.player).untilPendingCommandsAreFullyHandled()
        settle()

        assertThat(reports.count { it == EngineReport.FirstFrame }).isEqualTo(1)
        assertThat(reports.indexOf(EngineReport.WaitingOnData)).isLessThan(reports.indexOf(EngineReport.FirstFrame))
    }

    @Test
    fun aClipWithNoVideoTrackCountsAsShownOnceReady() {
        val engine = host(mediaSources = { fakeMedia(ExoPlayerTestRunner.AUDIO_FORMAT) }).engine()
        engine.open(fromMs = 0, paused = false)

        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        settle()

        assertThat(reports.count { it == EngineReport.FirstFrame }).isEqualTo(1)
    }

    @Test
    fun aVideoClipIsNotShownUntilItsFirstFrameRenders() {
        val engine = host().engine()
        engine.open(fromMs = 0, paused = true)

        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        settle()

        assertThat(reports).doesNotContain(EngineReport.FirstFrame)
    }

    @Test
    fun openUsesTheResolvedUriTheStartPositionAndThePausedFlag() {
        val engine =
            ExoEngineHost(
                playerFactory = testPlayers,
                dataSourceFactory = DataSource.Factory { ByteArrayDataSource(ByteArray(0)) },
                sourceUri = { Uri.parse("file:///resolved/$it") },
                mediaSources = { fakeMedia() },
                scheduler = scheduler,
            ).create("a.mp4", false) {} as ExoEngine

        engine.open(fromMs = 2_500, paused = true)

        assertThat(
            engine.player.currentMediaItem
                ?.localConfiguration
                ?.uri,
        ).isEqualTo(Uri.parse("file:///resolved/a.mp4"))
        assertThat(engine.player.playWhenReady).isFalse()
        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        assertThat(engine.player.currentPosition).isEqualTo(2_500)
    }

    @Test
    fun aNegativeStartOrSeekIsClampedToZero() {
        val engine = host().engine()
        engine.open(fromMs = -5, paused = true)
        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        assertThat(engine.player.currentPosition).isEqualTo(0)

        engine.seekTo(-100)
        TestPlayerRunHelper.advance(engine.player).untilPendingCommandsAreFullyHandled()
        assertThat(engine.player.currentPosition).isEqualTo(0)
    }

    @Test
    fun t5_volumeSpeedAndLoopApplyToTheLivePlayer() {
        val engine = host().engine()

        engine.setVolume(0f)
        assertThat(engine.player.volume).isEqualTo(0f)
        engine.setVolume(1f)
        assertThat(engine.player.volume).isEqualTo(1f)
        engine.setVolume(3f)
        assertThat(engine.player.volume).isEqualTo(1f)

        engine.setSpeed(2f)
        assertThat(engine.player.playbackParameters.speed).isEqualTo(2f)

        engine.setLooping(true)
        assertThat(engine.player.repeatMode).isEqualTo(Player.REPEAT_MODE_ONE)
        engine.setLooping(false)
        assertThat(engine.player.repeatMode).isEqualTo(Player.REPEAT_MODE_OFF)
    }

    @Test
    fun playAndPauseDriveThePlayer() {
        val engine = host().engine()
        engine.open(fromMs = 0, paused = true)

        engine.play()
        assertThat(engine.player.playWhenReady).isTrue()
        engine.pause()
        assertThat(engine.player.playWhenReady).isFalse()
    }

    @Test
    fun theEndOfAClipWithLoopOffIsMediaEnded() {
        val engine = host().engine()
        engine.setLooping(false)
        engine.open(fromMs = 0, paused = false)

        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_ENDED)
        settle()

        assertThat(reports).contains(EngineReport.MediaEnded)
    }

    @Test
    fun thePlayheadIsPublishedAtLeastFourTimesASecondWhilePlayingAndStopsOnPause() {
        val engine = host().engine()
        engine.open(fromMs = 0, paused = false)
        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(engine.player.isPlaying).isTrue()

        reports.clear()
        scheduler.advance(1_000)
        assertThat(reports.filterIsInstance<EngineReport.Playhead>().size).isAtLeast(4)

        engine.pause()
        shadowOf(Looper.getMainLooper()).idle()
        scheduler.runDue()
        reports.clear()
        scheduler.advance(2_000)
        assertThat(reports.filterIsInstance<EngineReport.Playhead>()).isEmpty()
    }

    @Test
    fun pausingPublishesWhereItStopped() {
        val engine = host().engine()
        engine.open(fromMs = 0, paused = false)
        TestPlayerRunHelper.playUntilPosition(engine.player, 0, 500)
        shadowOf(Looper.getMainLooper()).idle()
        scheduler.runDue()

        reports.clear()
        engine.pause()
        settle()

        // Where it stopped, give or take the fake clock's last step; and nothing after it.
        val last = reports.last()
        assertThat(last).isInstanceOf(EngineReport.Playhead::class.java)
        assertThat((last as EngineReport.Playhead).ms).isIn(
            engine.player.currentPosition - 50..engine.player.currentPosition,
        )
        assertThat(last.ms).isGreaterThan(0)
    }

    @Test
    fun releaseStopsAtOnceAndTearsDownInALaterMessage() {
        val host = host()
        val engine = host.engine()
        engine.open(fromMs = 0, paused = false)
        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)

        host.release(engine)

        assertThat(engine.player.playbackState).isEqualTo(Player.STATE_IDLE)
        assertThat(engine.player.isReleased).isFalse()
        assertThat(host.pendingReleases).isEqualTo(1)

        scheduler.runDue()
        assertThat(engine.player.isReleased).isTrue()
        assertThat(host.pendingReleases).isEqualTo(0)
    }

    @Test
    fun reportsAlreadyPostedByAReleasedEngineAreDropped() {
        val host = host()
        val engine = host.engine()
        engine.open(fromMs = 0, paused = false)
        TestPlayerRunHelper.advance(engine.player).untilState(Player.STATE_READY)
        shadowOf(Looper.getMainLooper()).idle()

        host.release(engine)
        scheduler.advance(10_000)

        assertThat(reports).isEmpty()
    }

    @Test
    fun aReleasedEngineIgnoresCommands() {
        val host = host()
        val engine = host.engine()
        host.release(engine)

        engine.open(fromMs = 0, paused = false)
        engine.play()
        engine.seekTo(500)
        engine.setVolume(0.5f)
        engine.setSpeed(2f)
        engine.setLooping(true)
        engine.pause()

        assertThat(engine.player.currentMediaItem).isNull()
        assertThat(engine.player.volume).isEqualTo(1f)
        assertThat(engine.player.playbackParameters.speed).isEqualTo(1f)
        scheduler.advance(1_000)
        assertThat(reports).isEmpty()
    }

    @Test
    fun releasingTwiceReleasesThePlayerOnce() {
        val host = host()
        val engine = host.engine()

        host.release(engine)
        host.release(engine)

        assertThat(host.pendingReleases).isEqualTo(1)
        scheduler.runDue()
        assertThat(engine.player.isReleased).isTrue()
    }

    /** The JVM half of T11. T11 itself is device only (frame timing), so this carries no t11_ marker. */
    @Test
    fun eightReleasesInOneFrameTearNothingDownInThatFrame() {
        val host = host()
        val engines = List(8) { host.engine("clip-$it") }

        engines.forEach(host::release)

        assertThat(engines.none { it.player.isReleased }).isTrue()
        assertThat(host.pendingReleases).isEqualTo(8)
        scheduler.runDue()
        assertThat(engines.all { it.player.isReleased }).isTrue()
    }

    @Test
    fun theMuteAtCreationDecidesAudioFocus() {
        val host = host()
        host.engine(requestsAudioFocus = true)
        host.engine(requestsAudioFocus = false)

        assertThat(focusRequests).containsExactly(true, false).inOrder()
    }

    @Test
    fun cancelServerRetriesIsPassedThrough() {
        host().cancelServerRetries(CLIP)
        assertThat(cancelled).containsExactly(CLIP)
    }

    @Test
    fun aPlayerThatCannotBeBuiltShowsVideoUnavailableInsteadOfCrashing() {
        val host = host(players = { _, _ -> throw IllegalStateException("no decoder") })
        val engine: PlayerEngine = host.create(CLIP, false) { reports += it }

        assertThat(engine.mediaPlayer()).isNull()
        engine.setVolume(1f)
        engine.setSpeed(2f)
        engine.setLooping(true)
        engine.play()
        engine.pause()
        engine.seekTo(1)
        engine.open(fromMs = 0, paused = false)
        assertThat(reports).isEmpty()

        scheduler.runDue()
        assertThat(reports).containsExactly(EngineReport.PlayerError)
    }

    @Test
    fun aBuildFailureIsHandedToTheAppToLog() {
        val failures = mutableListOf<RuntimeException>()
        val boom = IllegalStateException("no decoder")
        ExoEngineHost(
            playerFactory = { _, _ -> throw boom },
            dataSourceFactory = { ByteArrayDataSource(ByteArray(0)) },
            mediaSources = { fakeMedia() },
            scheduler = scheduler,
            onPlayerBuildFailure = { failures += it },
        ).create(CLIP, false) {}

        assertThat(failures).containsExactly(boom)
    }

    @Test
    fun aMistakeInTheMediaSetupIsNotHiddenAsVideoUnavailable() {
        val host = host(mediaSources = { error("misconfigured") })
        assertThrows(IllegalStateException::class.java) { host.create(CLIP, false) {} }
    }

    @Test
    fun anUnbuildablePlayersErrorIsDroppedOnceReleased() {
        val host = host(players = { _, _ -> throw IllegalStateException("no decoder") })
        val engine = host.create(CLIP, false) { reports += it }

        engine.open(fromMs = 0, paused = false)
        host.release(engine)
        scheduler.runDue()

        assertThat(reports).isEmpty()
        assertThat(host.pendingReleases).isEqualTo(0)
    }

    @Test
    fun anEngineThisHostDidNotMakeIsRefused() {
        val stranger =
            object : PlayerEngine {
                override fun open(
                    fromMs: Long,
                    paused: Boolean,
                ) = Unit

                override fun play() = Unit

                override fun pause() = Unit

                override fun seekTo(ms: Long) = Unit

                override fun setVolume(volume: Float) = Unit

                override fun setSpeed(speed: Float) = Unit

                override fun setLooping(loop: Boolean) = Unit
            }
        assertThrows(IllegalStateException::class.java) { host().release(stranger) }
    }

    @Test
    fun mediaPlayerIsTheEnginesExoPlayer() {
        val engine = host().engine()
        assertThat(engine.mediaPlayer()).isSameInstanceAs(engine.player)
    }

    @Test
    fun everyDataSourceThePlayerMakesCountsItsBytes() {
        var arrived = 0
        val bytes = ByteReports(scheduler) { arrived++ }
        val counting = ExoEngineHost.countingBytes({ ByteArrayDataSource(ByteArray(4_096)) }, bytes)

        val source = counting.createDataSource()
        source.open(DataSpec(Uri.parse("data://x")))
        source.read(ByteArray(4_096), 0, 4_096)
        source.close()
        scheduler.runDue()

        assertThat(arrived).isEqualTo(1)
    }

    @Test
    fun a429ReachesTheCoreAsRateLimitedWithItsRetryAfterAndThePlayerDoesNotRetry() {
        var opens = 0
        val refusing =
            DataSource.Factory {
                object : BaseDataSource(true) {
                    override fun open(dataSpec: DataSpec): Long {
                        opens++
                        throw InvalidResponseCodeException(
                            429,
                            "Too Many Requests",
                            null,
                            mapOf(
                                "Retry-After" to listOf("7"),
                            ),
                            dataSpec,
                            ByteArray(0),
                        )
                    }

                    override fun read(
                        buffer: ByteArray,
                        offset: Int,
                        length: Int,
                    ): Int = C.RESULT_END_OF_INPUT

                    override fun getUri(): Uri? = null

                    override fun close() = Unit
                }
            }
        val engine = host(mediaSources = { ProgressiveMediaSource.Factory(it) }, dataSources = refusing).engine()

        engine.open(fromMs = 0, paused = false)
        TestPlayerRunHelper.advance(engine.player).untilPlayerError()
        settle()

        assertThat(reports).contains(EngineReport.RateLimited(7_000))
        assertThat(opens).isEqualTo(1)
    }

    @Test
    fun aLoopback404IsVideoUnavailable() {
        val missing =
            DataSource.Factory {
                object : BaseDataSource(true) {
                    override fun open(dataSpec: DataSpec): Long =
                        throw InvalidResponseCodeException(404, "Not Found", null, emptyMap(), dataSpec, ByteArray(0))

                    override fun read(
                        buffer: ByteArray,
                        offset: Int,
                        length: Int,
                    ): Int = C.RESULT_END_OF_INPUT

                    override fun getUri(): Uri? = null

                    override fun close() = Unit
                }
            }
        val engine = host(mediaSources = { ProgressiveMediaSource.Factory(it) }, dataSources = missing).engine()

        engine.open(fromMs = 0, paused = false)
        TestPlayerRunHelper.advance(engine.player).untilPlayerError()
        settle()

        assertThat(reports).contains(EngineReport.PlayerError)
    }

    private companion object {
        const val CLIP = "https://example.invalid/clip.mp4"
        const val NOW = 1_797_030_000_000L

        /** FakeTimeline's default window length. */
        const val FAKE_DURATION_MS = 10_000L
    }
}
