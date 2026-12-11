package com.orbin.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

const val CLIP = "https://example.test/clip.mp4"
const val OTHER = "https://example.test/other.mp4"

/** The core on virtual time, with fake players. Timers run on the test scheduler. */
class PlaybackHarness(
    val test: TestScope,
    val host: FakeEngineHost,
    val hub: Playbacks<String>,
) {
    /** Let [ms] of virtual time pass, and run everything due by then. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun advance(ms: Long) {
        test.advanceTimeBy(ms)
        test.runCurrent()
    }

    /** Acquire, show inline, and report the first frame. */
    fun playing(
        source: String = CLIP,
        surface: Any = "inline",
        importance: Importance = INLINE,
        muted: Boolean = true,
    ): Playbacks<String>.SharedPlayback {
        val playback = hub.acquire(source, muted).playback
        playback.want(surface, importance)
        host.latest(source).report(EngineReport.FirstFrame)
        return playback
    }
}

fun playbackTest(
    ceiling: Int = PlaybackSpec.PLAYERS,
    jitter: Double = 0.0,
    body: PlaybackHarness.() -> Unit,
) = runTest {
    val host = FakeEngineHost()
    PlaybackHarness(this, host, Playbacks(backgroundScope, host, ceiling) { jitter }).body()
}
