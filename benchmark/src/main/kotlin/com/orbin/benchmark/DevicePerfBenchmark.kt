package com.orbin.benchmark

import android.content.ComponentName
import android.content.Intent
import android.util.Base64
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.Metric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.TraceMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.benchmark.traceprocessor.TraceProcessor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Physical-device journeys for the P1 budgets. Cold start is the real launcher. Feed, immersive
 * and the long thread use [com.orbin.app.benchmark.DevicePerfActivity] and the local clip fixture.
 * Pass/fail is applied by scripts/bench_android.sh, not by these tests.
 */
@OptIn(ExperimentalMetricApi::class)
class DevicePerfBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    private var feedWarmed = false
    private var immersiveFramesWarmed = false
    private var immersiveMemoryWarmed = false
    private var threadWarmed = false

    @Test
    fun coldStart() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.COLD,
            iterations = STARTUP_ITERATIONS,
            setupBlock = {
                pressHome()
                killProcess()
            },
        ) {
            startActivityAndWait()
        }
    }

    @Test
    fun feedFrames() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            iterations = FRAME_ITERATIONS,
            setupBlock = { feedWarmed = prepare(JOURNEY_FEED, feedWarmed) },
        ) {
            repeat(SWIPES) { flingScreen() }
        }
    }

    @Test
    fun immersiveFrames() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(FrameTimingMetric(), VideoFirstFrameSamples()),
            compilationMode = CompilationMode.Partial(),
            iterations = FRAME_ITERATIONS,
            setupBlock = { immersiveFramesWarmed = prepare(JOURNEY_IMMERSIVE, immersiveFramesWarmed) },
        ) {
            repeat(SWIPES) { index -> swipeToPage(index + 1) }
        }
    }

    @Test
    fun immersiveMemory() {
        val runs = JSONArray()
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
            compilationMode = CompilationMode.Partial(),
            iterations = MEMORY_ITERATIONS,
            setupBlock = { immersiveMemoryWarmed = prepare(JOURNEY_IMMERSIVE, immersiveMemoryWarmed) },
        ) {
            var atFive = 0
            var atEnd = 0
            var players = 0
            repeat(SWIPES) { index ->
                val swipe = index + 1
                swipeToPage(swipe)
                if (swipe == EARLY_SWIPE || swipe == SWIPES) {
                    val pss = totalPssKb()
                    if (swipe == EARLY_SWIPE) atFive = pss else atEnd = pss
                    players = playersIn(statusText())
                }
            }
            runs.put(
                JSONObject()
                    .put("swipe5PssKb", atFive)
                    .put("swipe100PssKb", atEnd)
                    .put("players", players),
            )
        }
        writeSidecar("m4", runs)
    }

    @Test
    fun longThread() {
        val runs = JSONArray()
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
            compilationMode = CompilationMode.Partial(),
            iterations = MEMORY_ITERATIONS,
            setupBlock = { threadWarmed = prepare(JOURNEY_THREAD, threadWarmed) },
        ) {
            var peak = totalPssKb()
            var previous = -1
            var stalled = 0
            repeat(MAX_THREAD_FLINGS) {
                flingScreen()
                peak = maxOf(peak, totalPssKb())
                val index = threadIndex(statusText())
                if (index <= previous) stalled += 1 else stalled = 0
                previous = index
                if (index >= THREAD_SETTLED_INDEX || stalled >= STALL_LIMIT) return@repeat
            }
            runs.put(JSONObject().put("peakPssKb", peak).put("players", playersIn(statusText())))
        }
        writeSidecar("m5", runs)
    }

    private fun MacrobenchmarkScope.prepare(
        journey: String,
        alreadyWarmed: Boolean,
    ): Boolean {
        stageClips()
        if (!alreadyWarmed) {
            pressHome()
            killProcess()
            launch(journey)
            warmUp(journey)
        }
        pressHome()
        killProcess()
        launch(journey)
        return true
    }

    private fun MacrobenchmarkScope.warmUp(journey: String) {
        when (journey) {
            JOURNEY_FEED -> repeat(SWIPES) { flingScreen() }
            JOURNEY_IMMERSIVE -> repeat(SWIPES) { index -> swipeToPage(index + 1) }
            else -> flingToThreadEnd()
        }
    }

    private fun MacrobenchmarkScope.launch(journey: String) {
        startActivityAndWait(
            Intent()
                .setComponent(ComponentName(PACKAGE, ACTIVITY))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(JOURNEY_EXTRA, journey),
        )
        check(waitFor("ready=true")) { "Device perf fixture was not ready for $journey. ${statusText()}" }
    }

    @Suppress("DEPRECATION")
    private fun MacrobenchmarkScope.stageClips() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val media =
            context.externalMediaDirs.firstOrNull()
                ?: error("The benchmark build has no external media directory for the fixture")
        val root = File(media, "device-perf")
        val clips = File(root, "clips")
        val present = File(root, "feed.json").isFile && (clips.list()?.count { it.endsWith(".mp4") } ?: 0) >= SWIPES
        if (present) return
        root.mkdirs()
        clips.mkdirs()
        val staged = device.executeShellCommand("ls $STAGED_FIXTURE/feed.json")
        check(staged.contains("feed.json")) {
            "Device perf clips are not staged at $STAGED_FIXTURE. Run scripts/bench_android.sh first."
        }
        device.executeShellCommand(
            "cp $STAGED_FIXTURE/feed.json ${root.absolutePath}/feed.json && " +
                "cp -a $STAGED_FIXTURE/clips/. ${clips.absolutePath}/",
        )
        val copied = clips.list()?.count { it.endsWith(".mp4") } ?: 0
        check(copied >= SWIPES) { "Expected $SWIPES clips in ${clips.absolutePath}, found $copied" }
    }

    private fun MacrobenchmarkScope.swipeToPage(page: Int) {
        check(waitFor("nextPrepared=true")) { "Next clip was not prepared before page $page. ${statusText()}" }
        val height = device.displayHeight
        val width = device.displayWidth
        device.swipe(width / 2, (height * PAGE_START).toInt(), width / 2, (height * PAGE_END).toInt(), PAGE_SWIPE_STEPS)
        device.waitForIdle(IDLE_MS)
        check(waitFor("page=$page;")) { "Swipe did not settle on page $page. ${statusText()}" }
    }

    private fun MacrobenchmarkScope.flingScreen() {
        val height = device.displayHeight
        val width = device.displayWidth
        device.swipe(width / 2, (height * FLING_START).toInt(), width / 2, (height * FLING_END).toInt(), FLING_STEPS)
        device.waitForIdle(IDLE_MS)
    }

    private fun MacrobenchmarkScope.flingToThreadEnd() {
        var previous = -1
        var stalled = 0
        repeat(MAX_THREAD_FLINGS) {
            flingScreen()
            val index = threadIndex(statusText())
            if (index <= previous) stalled += 1 else stalled = 0
            previous = index
            if (index >= THREAD_SETTLED_INDEX || stalled >= STALL_LIMIT) return
        }
    }

    private fun MacrobenchmarkScope.waitFor(snippet: String): Boolean =
        device.wait(Until.hasObject(By.res(STATUS).descContains(snippet)), WAIT_MS) == true

    private fun MacrobenchmarkScope.statusText(): String =
        device.findObject(By.res(STATUS))?.contentDescription.orEmpty()

    private fun MacrobenchmarkScope.totalPssKb(): Int {
        val dump = device.executeShellCommand("dumpsys meminfo $PACKAGE")
        val match = PSS_PATTERN.find(dump) ?: error("dumpsys meminfo had no TOTAL PSS")
        return match.groupValues[1].toInt()
    }

    private companion object {
        const val PACKAGE = "com.orbin.app"
        const val ACTIVITY = "com.orbin.app.benchmark.DevicePerfActivity"
        const val JOURNEY_EXTRA = "devicePerfJourney"
        const val JOURNEY_FEED = "feed"
        const val JOURNEY_IMMERSIVE = "immersive"
        const val JOURNEY_THREAD = "thread"
        const val STATUS = "device-perf-status"
        const val STAGED_FIXTURE = "/data/local/tmp/orbin-device-perf"
        const val SWIPES = 100
        const val STARTUP_ITERATIONS = 10
        const val FRAME_ITERATIONS = 5
        const val MEMORY_ITERATIONS = 3
        const val EARLY_SWIPE = 5
        const val FLING_STEPS = 12
        const val PAGE_SWIPE_STEPS = 20
        const val FLING_START = 0.9
        const val FLING_END = 0.1
        const val PAGE_START = 0.8
        const val PAGE_END = 0.3
        const val IDLE_MS = 1_000L
        const val WAIT_MS = 15_000L
        const val MAX_THREAD_FLINGS = 40
        const val THREAD_SETTLED_INDEX = 900
        const val STALL_LIMIT = 2
        val PSS_PATTERN = Regex("""TOTAL(?: PSS)?:\s+(\d+)""")
    }
}

@OptIn(ExperimentalMetricApi::class)
private class VideoFirstFrameSamples : TraceMetric() {
    override fun getMeasurements(
        captureInfo: Metric.CaptureInfo,
        traceSession: TraceProcessor.Session,
    ): List<Metric.Measurement> {
        val packageName = captureInfo.targetPackageName.replace("'", "")
        val prepared = mutableListOf<Double>()
        val unprepared = mutableListOf<Double>()
        traceSession
            .query(
                """
                SELECT slice.name AS slice_name, slice.dur AS dur
                FROM slice
                JOIN thread_track ON slice.track_id = thread_track.id
                JOIN thread USING(utid)
                JOIN process USING(upid)
                WHERE process.name LIKE '$packageName%'
                  AND slice.name IN ('VideoFirstFrame', 'VideoFirstFrameUnprepared')
                  AND slice.dur > 0
                """.trimIndent(),
            ).forEach { row ->
                val millis = row.long("dur") / NANOS_PER_MILLI
                if (row.string("slice_name") == "VideoFirstFrame") {
                    prepared += millis
                } else {
                    unprepared += millis
                }
            }
        return buildList {
            if (prepared.isNotEmpty()) add(Metric.Measurement("videoFirstFrameMs", prepared))
            if (unprepared.isNotEmpty()) add(Metric.Measurement("videoFirstFrameUnpreparedMs", unprepared))
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000.0
    }
}

private fun playersIn(description: String): Int =
    Regex("""players=(\d+)""")
        .find(description)
        ?.groupValues
        ?.get(1)
        ?.toInt() ?: 0

private fun threadIndex(description: String): Int =
    Regex("""threadIndex=(\d+)""")
        .find(description)
        ?.groupValues
        ?.get(1)
        ?.toInt() ?: 0

private fun writeSidecar(
    name: String,
    runs: JSONArray,
) {
    val body = JSONObject().put("runs", runs).toString()
    val encoded = Base64.encodeToString(body.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    device.executeShellCommand(
        "mkdir -p $SIDECAR_DIR && printf %s '$encoded' | base64 -d > $SIDECAR_DIR/$name.json",
    )
}

private const val SIDECAR_DIR = "/sdcard/Download/orbin-device-perf"
