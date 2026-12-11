package com.orbin.app.ch

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.orbin.app.ch.ChOrigin.Behavior
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/**
 * CH scenarios that need a real player on the emulator: CH-02, 03 and 09 in
 * `docs/media/video-playback-spec.md`. They drive only the `MediaVideo` caller-compatibility surface,
 * on the main thread, with the 3 s test pattern from `assets/playback-smoke.mp4`.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ChPlayerScenariosTest : ChScenarioTest() {
    private val surfaces = mutableListOf<Pair<SurfaceTexture, Surface>>()

    @After
    fun releaseSurfaces() {
        surfaces.forEach { (texture, surface) ->
            surface.release()
            texture.release()
        }
    }

    @Test
    fun ch02_inlineToFullscreenHandoff() =
        forEachSubject { subject, _ ->
            HANDOFF_GAPS_MS.forEach { gap -> handoff(subject, gap) }
        }

    private suspend fun handoff(
        subject: ChSubject,
        gapMs: Long,
    ) {
        val path = "/ch02-gap-$gapMs.mp4"
        val url = origin.script(path, Behavior.Normal(clip()))
        val inline = Any()
        val fullscreen = Any()
        val inlineView = onMain { subject.playback(url) }
        val fullscreenView = onMain { subject.playback(url) }

        onMain { inlineView.want(context, inline, audible = false, shownFraction = 1f) }
        val granted = await(inlineView.player) { it != null }
        attachSurface(inlineView)
        val firstFrame = await(inlineView.hasFirstFrame) { it }
        delay(PLAY_BEFORE_GAP_MS)
        val before = snapshot(inlineView)
        val playerBefore = inlineView.player.value
        val requestsBefore = origin.requests(path).size

        onMain { inlineView.unwant(inline) }
        delay(gapMs)
        val atReturn = snapshot(fullscreenView)
        val playerAtReturn = fullscreenView.player.value
        onMain { fullscreenView.want(context, fullscreen, audible = true, shownFraction = 1f) }
        val playerRightAfterWant = fullscreenView.player.value
        val positionRightAfterWant = fullscreenView.positionMs.value
        await(fullscreenView.player) { it != null }
        if (fullscreenView.player.value !== playerBefore) attachSurface(fullscreenView)
        delay(SETTLE_MS)
        val after = snapshot(fullscreenView)

        recorder("CH-02", "handoff after a $gapMs ms gap", subject)
            .input("gapMs", gapMs)
            .input("clip", "playback-smoke.mp4, 3 s")
            .output("inlineGrantedPlayerMs", granted)
            .output("inlineFirstFrameMs", firstFrame)
            .output("beforeGap", before)
            .output("atEndOfGapBeforeFullscreenWant", atReturn)
            .output("playerStillPublishedAtEndOfGap", playerAtReturn != null)
            .output("samePlayerAtEndOfGap", playerAtReturn != null && playerAtReturn === playerBefore)
            .output(
                "samePlayerRightAfterFullscreenWant",
                playerRightAfterWant != null && playerRightAfterWant === playerBefore,
            ).output("samePlayerAfterSettle", fullscreenView.player.value === playerBefore)
            .output("positionRightAfterFullscreenWantMs", positionRightAfterWant)
            .output("afterSettle", after)
            .output("originRequestsBeforeGap", requestsBefore)
            .output("originRequestsAfter", origin.requests(path).size)
            .note("Same local stream is judged by origin requests: no new request means no new origin fetch.")
            .write()

        onMain {
            fullscreenView.unwant(fullscreen)
            inlineView.release(inline)
            fullscreenView.release(fullscreen)
        }
    }

    @Test
    fun ch03_poolSaturationEqualFractions() = saturation("equal fractions", List(SURFACES) { 0.5f })

    @Test
    fun ch03_poolSaturationDifferingFractions() = saturation("differing fractions", listOf(0.1f, 0.2f, 0.4f, 0.8f, 1f))

    private fun saturation(
        variant: String,
        fractions: List<Float>,
    ) = forEachSubject { subject, _ ->
        val slug = variant.replace(' ', '-')
        val owners = fractions.map { Any() }
        val views =
            fractions.indices.map { i ->
                val url = origin.script("/ch03-$slug-$i.mp4", Behavior.Normal(clip()))
                onMain { subject.playback(url) }
            }
        onMain {
            views.forEachIndexed {
                i,
                view,
                ->
                view.want(context, owners[i], audible = false, shownFraction = fractions[i])
            }
        }
        delay(POOL_SETTLE_MS)
        val first = holders(views)
        val livePlayers = views.mapNotNull { it.player.value }.distinctBy { System.identityHashCode(it) }.size

        // Drop the interest of the first surface that holds a player, then see who gets one.
        val dropped = first.indexOfFirst { it }
        if (dropped >= 0) onMain { views[dropped].unwant(owners[dropped]) }
        delay(POOL_SETTLE_MS)
        val second = holders(views)

        recorder("CH-03", "pool saturation, $variant", subject)
            .input("surfaces", SURFACES)
            .input("shownFractions", fractions)
            .input("audible", false)
            .output("holdsPlayer", first)
            .output("distinctLivePlayers", livePlayers)
            .output("droppedSurface", dropped.takeIf { it >= 0 })
            .output("holdsPlayerAfterDrop", second)
            .output("refusedSurfaceGotPlayerAfterDrop", first.indices.any { !first[it] && second[it] })
            .output("states", views.map { snapshot(it) })
            .timing("settleWindow", POOL_SETTLE_MS)
            .write()

        onMain {
            views.forEachIndexed { i, view ->
                view.unwant(owners[i])
                view.release(owners[i])
            }
        }
    }

    @Test
    fun ch09_scrubWhilePausingAndResuming() =
        forEachSubject { subject, _ ->
            val url = origin.script("/ch09-scrub.mp4", Behavior.Normal(clip()))
            val owner = Any()
            val view = onMain { subject.playback(url) }
            onMain { view.want(context, owner, audible = false, shownFraction = 1f) }
            await(view.player) { it != null }
            attachSurface(view)
            val firstFrame = await(view.hasFirstFrame) { it }
            delay(SETTLE_MS)

            val steps = mutableListOf<Map<String, Any?>>()

            suspend fun step(
                name: String,
                action: suspend () -> Unit,
            ) {
                action()
                delay(STEP_SETTLE_MS)
                steps += mapOf("step" to name) + snapshot(view)
            }

            step("start") {}
            step("scrub to 1500 while playing") { scrub(view, listOf(1_500L)) }
            step("pause") { onMain { view.togglePlay(context) } }
            step("scrub to 2500 while paused") { scrub(view, listOf(2_500L)) }
            step("resume") { onMain { view.togglePlay(context) } }
            step("scrub through 500 then 2500 while playing") { scrub(view, listOf(500L, 2_500L)) }
            step("scrub past the end (60000)") { scrub(view, listOf(60_000L)) }
            step("scrub to 1000") { scrub(view, listOf(1_000L)) }

            recorder("CH-09", "scrub while pausing and resuming", subject)
                .input("clip", "playback-smoke.mp4, 3 s")
                .input("settleAfterEachStepMs", STEP_SETTLE_MS)
                .output("firstFrameMs", firstFrame)
                .output("steps", steps)
                .output("duringScrub", duringScrub)
                .write()

            onMain {
                view.unwant(owner)
                view.release(owner)
            }
        }

    /** What was observed in the middle of each scrub, after the last target and before the scrub ended. */
    private val duringScrub = mutableListOf<Map<String, Any?>>()

    private suspend fun scrub(
        view: ChPlayback,
        targets: List<Long>,
    ) {
        onMain { view.startScrub() }
        val positionAtStart = view.positionMs.value
        targets.forEach { target ->
            onMain { view.scrubTo(target) }
            delay(SCRUB_STEP_MS)
        }
        duringScrub +=
            mapOf(
                "targets" to targets,
                "scrubPositionMs" to view.scrubPositionMs.value,
                "positionAtScrubStartMs" to positionAtStart,
                "positionBeforeScrubEndMs" to view.positionMs.value,
                "playingDuringScrub" to view.isPlaying.value,
            )
        onMain { view.endScrub() }
    }

    private fun holders(views: List<ChPlayback>) = views.map { it.player.value != null }

    private fun snapshot(view: ChPlayback): Map<String, Any?> =
        mapOf(
            "hasPlayer" to (view.player.value != null),
            "playing" to view.isPlaying.value,
            "buffering" to view.isBuffering.value,
            "firstFrame" to view.hasFirstFrame.value,
            "failed" to view.failed.value,
            "positionMs" to view.positionMs.value,
            "durationMs" to view.durationMs.value,
            "scrubPositionMs" to view.scrubPositionMs.value,
            "muted" to view.muted,
            "rate" to view.rate,
            "loop" to view.loop,
        )

    /** Gives the published player a surface to render into, so a first frame can be shown. */
    private suspend fun attachSurface(view: ChPlayback) {
        val player: Player = view.player.value ?: return
        onMain {
            val texture = SurfaceTexture(0).apply { setDefaultBufferSize(160, 90) }
            val surface = Surface(texture)
            surfaces += texture to surface
            player.setVideoSurface(surface)
        }
    }

    /** Milliseconds until [flow] satisfies [predicate], or null if it does not within [AWAIT_MS]. */
    private suspend fun <T> await(
        flow: StateFlow<T>,
        predicate: (T) -> Boolean,
    ): Long? {
        val started = System.nanoTime()
        return withTimeoutOrNull(AWAIT_MS) {
            flow.first(predicate)
            (System.nanoTime() - started) / 1_000_000
        }
    }

    private suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }

    private fun clip(): ByteArray =
        InstrumentationRegistry
            .getInstrumentation()
            .context.assets
            .open("playback-smoke.mp4")
            .use { it.readBytes() }

    private companion object {
        val HANDOFF_GAPS_MS = listOf(100L, 200L, 300L, 600L)
        const val SURFACES = 5
        const val AWAIT_MS = 10_000L
        const val PLAY_BEFORE_GAP_MS = 800L
        const val SETTLE_MS = 500L
        const val POOL_SETTLE_MS = 3_000L
        const val STEP_SETTLE_MS = 600L
        const val SCRUB_STEP_MS = 150L
    }
}
