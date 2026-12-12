package com.orbin.playback.android

import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The two pieces that only wrap the platform: the main-looper scheduler and the production player factory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlatformPiecesTest {
    private val looper = shadowOf(Looper.getMainLooper())

    @Test
    fun theHandlerSchedulerRunsOnTheMainLooperAfterTheDelay() {
        val scheduler = HandlerScheduler()
        val ran = mutableListOf<String>()

        scheduler.post(100) { ran += "later" }
        scheduler.post(0) { ran += "now" }
        assertThat(ran).isEmpty()

        looper.idle()
        assertThat(ran).containsExactly("now")
        looper.idleFor(Duration.ofMillis(100))
        assertThat(ran).containsExactly("now", "later").inOrder()
    }

    @Test
    fun theHandlerSchedulerTreatsANegativeDelayAsNow() {
        val scheduler = HandlerScheduler()
        var ran = false

        scheduler.post(-50) { ran = true }
        looper.idle()

        assertThat(ran).isTrue()
    }

    @Test
    fun aCancelledTaskDoesNotRun() {
        val scheduler = HandlerScheduler()
        var ran = false
        val task = Runnable { ran = true }

        scheduler.post(10, task)
        scheduler.cancel(task)
        looper.idleFor(Duration.ofMillis(100))

        assertThat(ran).isFalse()
    }

    @Test
    fun theHandlerSchedulerClockIsUptime() {
        assertThat(HandlerScheduler().nowMs()).isEqualTo(SystemClock.uptimeMillis())
    }

    @Test
    fun theProductionFactoryBuildsAMainThreadPlayerWithMediaAudio() {
        val factory = DefaultExoPlayerFactory(ApplicationProvider.getApplicationContext())

        for (requestsAudioFocus in listOf(true, false)) {
            val player = factory.create(requestsAudioFocus, fakeMedia())
            try {
                assertThat(player.applicationLooper).isEqualTo(Looper.getMainLooper())
                assertThat(player.audioAttributes.usage).isEqualTo(C.USAGE_MEDIA)
                assertThat(player.audioAttributes.contentType).isEqualTo(C.AUDIO_CONTENT_TYPE_MOVIE)
            } finally {
                player.release()
            }
        }
    }
}
