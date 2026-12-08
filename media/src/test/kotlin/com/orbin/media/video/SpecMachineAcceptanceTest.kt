package com.orbin.media.video

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TweenSpec
import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.CardAutoplayMode
import com.orbin.ui.tokens.OrbinMotion
import com.orbin.ui.tokens.viewerMotionSpec
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SpecMachineAcceptanceTest {
    @Test
    fun `acceptance 4 after the grace the playhead is kept for the next interest`() {
        val clock = ManualClock()
        val machine = PlaybackMachine(initialMuted = true, clock = clock)
        val owner = Any()
        machine.want(owner, audible = false, fraction = 1f, playerHeld = false)
        machine.grantPlayer()
        machine.onFirstFrame()
        machine.tick(4_200L, 10_000L)
        machine.unwant(owner)
        clock.advance(OrbinMotion.viewerOpen - 1L)
        assertThat(machine.phase).isNotEqualTo(PlaybackPhase.Suspended)
        clock.advance(1L)
        assertThat(machine.phase).isEqualTo(PlaybackPhase.Suspended)
        assertThat(machine.rememberedMs).isEqualTo(4_200L)
        assertThat(machine.playing).isFalse()
    }

    @Test
    fun `acceptance 6 a user pause survives leaving and returning`() {
        val machine = PlaybackMachine(true, ManualClock())
        val owner = Any()
        machine.want(owner, audible = true, fraction = 1f, playerHeld = false)
        machine.grantPlayer()
        machine.onFirstFrame()
        machine.toggle()
        machine.unwant(owner)
        machine.setForeground(false)
        machine.setForeground(true)
        assertThat(machine.want(owner, audible = true, fraction = 1f, playerHeld = true)).isFalse()
        assertThat(machine.playing).isFalse()
    }

    @Test
    fun `acceptance 7 scrub past the duration clamps and the playhead stays put until release`() {
        val machine = PlaybackMachine(true, ManualClock())
        machine.want(Any(), audible = true, fraction = 1f, playerHeld = false)
        machine.grantPlayer()
        machine.onFirstFrame()
        machine.tick(1_000L, 5_000L)
        machine.startScrub()
        machine.scrubTo(9_000L)
        machine.tick(1_000L, 5_000L)
        assertThat(machine.scrubMs).isEqualTo(5_000L)
        assertThat(machine.positionMs).isEqualTo(1_000L)
        val target = machine.endScrub()
        assertThat(target).isEqualTo(5_000L)
        assertThat(machine.playing).isTrue()
    }

    @Test
    fun `acceptance 8 audible interest is full volume and inline interest is silent`() {
        val machine = PlaybackMachine(initialMuted = true, clock = ManualClock())
        val inline = Any()
        val viewer = Any()
        machine.want(inline, audible = false, fraction = 1f, playerHeld = false)
        assertThat(machine.volume).isEqualTo(0f)
        machine.want(viewer, audible = true, fraction = 1f, playerHeld = true)
        assertThat(machine.volume).isEqualTo(1f)
        machine.unwant(viewer)
        assertThat(machine.muted).isTrue()
        assertThat(machine.volume).isEqualTo(0f)
    }

    @Test
    fun `acceptance 10 silent takeover uses twice the on screen fraction`() {
        val holder = SurfaceRank(audible = false, fraction = 0.20f)
        assertThat(canDisplace(SurfaceRank(false, 0.40f), holder, holderWanted = true)).isTrue()
        assertThat(canDisplace(SurfaceRank(false, 0.39f), holder, holderWanted = true)).isFalse()
        assertThat(canDisplace(SurfaceRank(false, 0.51f), SurfaceRank(false, 0.50f), true)).isFalse()
        assertThat(canDisplace(SurfaceRank(false, 1f), SurfaceRank(false, 0.50f), true)).isTrue()
        assertThat(canDisplace(SurfaceRank(false, 0.01f), SurfaceRank(false, 0f), true)).isTrue()
        assertThat(canDisplace(SurfaceRank(true, 1f), SurfaceRank(false, 1f), true)).isTrue()
        assertThat(canDisplace(SurfaceRank(false, 1f), SurfaceRank(true, 1f), true)).isFalse()
        assertThat(canDisplace(SurfaceRank(false, 0.1f), SurfaceRank(false, 0.9f), holderWanted = false)).isTrue()
    }

    @Test
    fun `acceptance 11 retiring players does not release them on the calling turn`() {
        val released = mutableListOf<Int>()
        val posted = mutableListOf<() -> Unit>()
        val queue = DecoderRetirement(maxQueued = 2) { posted += it }
        repeat(RELEASE_BATCH) { index ->
            queue.retire(stop = {}, release = { released += index })
        }
        assertThat(released).isEmpty()
        posted.forEach { it() }
        assertThat(released).containsExactly(0, 1, 2, 3, 4, 5, 6, 7)
        assertThat(PlaybackBudgets.POOL_CEILING).isAtMost(POOL_LIMIT)
    }

    @Test
    fun `acceptance 27 settling prepares only the current clip and the next clip`() {
        val prepared = mutableListOf<String>()
        val clips =
            NearbyClips(
                prepare = { prepared += it },
                warmPrefix = {},
                clearWarm = {},
            )
        val page =
            listOf(
                ClipCandidate("a", playable = true, spoiler = false),
                ClipCandidate("b", playable = true, spoiler = false),
                ClipCandidate("c", playable = true, spoiler = false),
            )
        val first =
            clips.settle(
                page,
                index = 0,
                preloadNext = true,
                metered = false,
                dataSaver = false,
                unmeteredOnly = false,
                pageSettled = true,
            )
        assertThat(first).containsExactly("a", "b")
        prepared.clear()
        val second =
            clips.settle(
                page,
                index = 1,
                preloadNext = true,
                metered = false,
                dataSaver = false,
                unmeteredOnly = false,
                pageSettled = true,
            )
        assertThat(second).containsExactly("b", "c")
        assertThat(prepared).containsExactly("b", "c")
    }

    @Test
    fun `acceptance 28 spoilers and metered links are not prepared and autoplay follows the setting`() {
        val warmed = mutableListOf<String>()
        var cleared = 0
        val clips = NearbyClips(prepare = {}, warmPrefix = { warmed += it }, clearWarm = { cleared += 1 })
        val page =
            listOf(
                ClipCandidate("current", true, false),
                ClipCandidate("secret", true, true),
                ClipCandidate("later", true, false),
            )
        val spoilerNext =
            clips.settle(
                page,
                0,
                preloadNext = true,
                metered = false,
                dataSaver = false,
                unmeteredOnly = false,
                pageSettled = true,
            )
        assertThat(spoilerNext).containsExactly("current", "later")
        val blocked =
            clips.settle(
                page,
                0,
                preloadNext = true,
                metered = true,
                dataSaver = false,
                unmeteredOnly = true,
                pageSettled = true,
            )
        assertThat(blocked).containsExactly("current")
        assertThat(cleared).isGreaterThan(0)
        assertThat(
            clips.autoplayAllowed(CardAutoplayMode.NEVER, metered = false, dataSaver = false, spoiler = false),
        ).isFalse()
        assertThat(
            clips.autoplayAllowed(CardAutoplayMode.ALWAYS, metered = true, dataSaver = false, spoiler = true),
        ).isFalse()
        assertThat(
            clips.autoplayAllowed(CardAutoplayMode.WIFI_ONLY, metered = false, dataSaver = false, spoiler = false),
        ).isTrue()
    }

    @Test
    fun `acceptance 30 and 31 conversion stays within the limit and cancel leaves no file`() {
        val root = Files.createTempDirectory("convert").toFile()
        val webm = File(root, "in.webm")
        webm.writeBytes(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + ByteArray(20_000))
        val original = webm.readBytes()
        val tight = SizedConversion(convertedOutputLimit = 1_700L)
        val portion = tight.convert(webm, File(root, "portion.mp4"))
        assertThat(portion.file).isNotNull()
        assertThat(portion.file!!.length()).isAtMost(1_700L)
        assertThat(portion.portion).isTrue()
        assertThat(webm.readBytes()).isEqualTo(original)
        assertThat(tight.clampSeek(5_000L, portion.durationMs)).isEqualTo(portion.durationMs)
        val wide = SizedConversion(convertedOutputLimit = 50_000L)
        val full = wide.convert(webm, File(root, "full.mp4"))
        assertThat(full.portion).isFalse()
        assertThat(full.file!!.length()).isAtMost(50_000L)
        val cancelled = File(root, "cancelled.mp4")
        wide.convert(webm, cancelled) { true }
        assertThat(cancelled.exists()).isFalse()
        val corrupt = File(root, "bad.webm")
        corrupt.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        val before = corrupt.readBytes()
        val failed = wide.convert(corrupt, File(root, "nope.mp4"))
        assertThat(failed.file).isNull()
        assertThat(corrupt.readBytes()).isEqualTo(before)
        root.deleteRecursively()
    }

    @Test
    fun `acceptance 33 47 and 49 focus and unplugging follow the hearing rules`() {
        assertThat(HearingPolicy.pausesWhenOutputRemoved(playingUnmuted = true)).isTrue()
        assertThat(HearingPolicy.pausesWhenOutputRemoved(playingUnmuted = false)).isFalse()
        assertThat(HearingPolicy.mutedLeavesOtherAudioAlone(muted = true)).isTrue()
        assertThat(
            HearingPolicy.keepsPlaying(
                HearingFocus.Held,
                userPaused = false,
                readerWantedPlayback = true,
                pageActive = true,
                failed = false,
            ),
        ).isTrue()
        assertThat(
            HearingPolicy.keepsPlaying(
                HearingFocus.Lost,
                userPaused = false,
                readerWantedPlayback = true,
                pageActive = true,
                failed = false,
            ),
        ).isFalse()
        assertThat(
            HearingPolicy.keepsPlaying(
                HearingFocus.Transient,
                userPaused = false,
                readerWantedPlayback = true,
                pageActive = true,
                failed = false,
            ),
        ).isFalse()
        assertThat(
            HearingPolicy.keepsPlaying(
                HearingFocus.Held,
                userPaused = true,
                readerWantedPlayback = true,
                pageActive = true,
                failed = false,
            ),
        ).isFalse()
    }

    @Test
    fun `acceptance 34 35 36 and 51 playback stays inside the player and prefix ceilings`() {
        assertThat(PlaybackBudgets.POOL_CEILING).isAtMost(POOL_LIMIT)
        assertThat(PlaybackBudgets.PREFIX_WARM_BYTES).isAtMost(ONE_MEBIBYTE)
        assertThat(VideoPrefixCache.MAX_PREFIX_BYTES).isEqualTo(ONE_MEBIBYTE)
    }

    @Test
    fun `acceptance 41 and 53 the first frame clock starts in Opening and not while Waiting`() {
        val clock = ManualClock()
        val machine = PlaybackMachine(true, clock)
        machine.want(Any(), audible = false, fraction = 1f, playerHeld = false)
        machine.grantPlayer()
        clock.advance(LOADING_DELAY_MS - 1)
        assertThat(machine.showLoading).isFalse()
        assertThat(machine.failed).isFalse()
        clock.advance(1)
        assertThat(machine.showLoading).isTrue()
        assertThat(machine.message).isNull()
        clock.advance(FIRST_FRAME_MS - LOADING_DELAY_MS)
        assertThat(machine.message).isEqualTo(COULDNT_PLAY)
        val waiting = PlaybackMachine(true, clock)
        waiting.want(Any(), false, 1f, false)
        waiting.poolRefused()
        clock.advance(FIRST_FRAME_MS)
        assertThat(waiting.message).isNull()
        assertThat(waiting.phase).isEqualTo(PlaybackPhase.Waiting)
    }

    @Test
    fun `acceptance 42 a stall after the first frame fails on the stall clock`() {
        val clock = ManualClock()
        val machine = PlaybackMachine(true, clock)
        machine.want(Any(), true, 1f, false)
        machine.grantPlayer()
        machine.onFirstFrame()
        machine.onBuffering(true)
        clock.advance(STALL_MS - 1)
        assertThat(machine.message).isNull()
        clock.advance(1)
        assertThat(machine.message).isEqualTo(COULDNT_PLAY)
    }

    @Test
    fun `acceptance 43 retry clears Couldn't play`() {
        val clock = ManualClock()
        val machine = PlaybackMachine(true, clock)
        machine.want(Any(), true, 1f, false)
        machine.grantPlayer()
        clock.advance(FIRST_FRAME_MS)
        assertThat(machine.message).isEqualTo(COULDNT_PLAY)
        machine.retry()
        assertThat(machine.message).isNull()
        assertThat(machine.phase).isEqualTo(PlaybackPhase.Opening)
    }

    @Test
    fun `acceptance 50 inline playback pauses in the background and cannot enter picture in picture`() {
        val machine = PlaybackMachine(true, ManualClock())
        val inline = Any()
        machine.want(inline, audible = false, fraction = 1f, playerHeld = false)
        machine.grantPlayer()
        machine.onFirstFrame()
        assertThat(machine.pipPermitted).isFalse()
        machine.setForeground(false)
        assertThat(machine.playing).isFalse()
        machine.setForeground(true)
        assertThat(machine.playing).isTrue()
        machine.toggle()
        machine.setForeground(false)
        machine.setForeground(true)
        assertThat(machine.playing).isFalse()
    }

    @Test
    fun `acceptance 52 reduced motion does not shorten the handoff grace`() {
        val open = viewerMotionSpec<Float>(opening = true, reduceMotion = true)
        val close = viewerMotionSpec<Float>(opening = false, reduceMotion = true)
        assertThat((open as TweenSpec).durationMillis).isEqualTo(OrbinMotion.viewerReducedCrossfade)
        assertThat((close as TweenSpec).durationMillis).isEqualTo(OrbinMotion.viewerReducedCrossfade)
        assertThat((open as TweenSpec).easing).isEqualTo(LinearEasing)
        assertThat(PlaybackBudgets.handoffGraceMs).isEqualTo(OrbinMotion.viewerOpen.toLong())
        val clock = ManualClock()
        val machine = PlaybackMachine(true, clock)
        val owner = Any()
        machine.want(owner, true, 1f, false)
        machine.grantPlayer()
        machine.onFirstFrame()
        machine.unwant(owner)
        clock.advance(OrbinMotion.viewerReducedCrossfade.toLong())
        assertThat(machine.phase).isNotEqualTo(PlaybackPhase.Suspended)
        clock.advance((OrbinMotion.viewerOpen - OrbinMotion.viewerReducedCrossfade).toLong())
        assertThat(machine.phase).isEqualTo(PlaybackPhase.Suspended)
    }

    @Test
    fun `acceptance 55 a late frame does not clear Couldn't play or Video unavailable`() {
        val clock = ManualClock()
        val couldnt = PlaybackMachine(true, clock)
        couldnt.want(Any(), true, 1f, false)
        couldnt.grantPlayer()
        clock.advance(FIRST_FRAME_MS)
        couldnt.onFirstFrame()
        assertThat(couldnt.message).isEqualTo(COULDNT_PLAY)
        assertThat(couldnt.phase).isEqualTo(PlaybackPhase.CouldntPlay)
        couldnt.retry()
        assertThat(couldnt.message).isNull()
        val unavailable = PlaybackMachine(true, ManualClock())
        unavailable.want(Any(), true, 1f, false)
        unavailable.grantPlayer()
        unavailable.onUnavailable()
        unavailable.onFirstFrame()
        assertThat(unavailable.message).isEqualTo(VIDEO_UNAVAILABLE)
        assertThat(unavailable.phase).isEqualTo(PlaybackPhase.Unavailable)
        unavailable.retry()
        assertThat(unavailable.message).isNull()
    }

    private class ManualClock : TaskClock {
        private var now = 0L
        private val tasks = mutableListOf<Item>()

        fun advance(ms: Long) {
            val target = now + ms
            while (true) {
                val next = tasks.filter { !it.done && it.at <= target }.minByOrNull { it.at } ?: break
                now = next.at
                next.done = true
                next.block()
            }
            now = target
        }

        override fun schedule(
            delayMs: Long,
            block: () -> Unit,
        ): ClockTask {
            val item = Item(now + delayMs, block)
            tasks += item
            return ClockTask { item.done = true }
        }

        private class Item(
            val at: Long,
            val block: () -> Unit,
            var done: Boolean = false,
        )
    }

    companion object {
        private const val RELEASE_BATCH = 8
        private const val POOL_LIMIT = 4
        private const val ONE_MEBIBYTE = 1024 * 1024
        private const val LOADING_DELAY_MS = 300L
        private const val FIRST_FRAME_MS = 3_000L
        private const val STALL_MS = 5_000L
    }
}
