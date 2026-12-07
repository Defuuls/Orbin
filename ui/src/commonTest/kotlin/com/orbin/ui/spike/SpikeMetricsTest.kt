package com.orbin.ui.spike

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class SpikeMetricsTest {
    private val clock = TestTimeSource()
    private val metrics = SpikeMetrics(clock)

    private fun ms(value: Double) = (value * 1_000_000).toLong()

    @Test
    fun aFrameIsOnTimeUpToOneAndAHalfRefreshPeriods() {
        val record = FrameRecord()
        listOf(16.7, 25.0, 25.1, 33.4).forEach { record.add(ms(it)) }

        // At 60 Hz the budget is 25 ms: the first two are on time, the last two missed a refresh.
        assertEquals(0.5, record.onTimeShare(60f))
        assertEquals(2L, record.missedRefreshes(60f))
    }

    @Test
    fun missedRefreshesCountWholePeriodsPastTheBudget() {
        val record = FrameRecord()
        listOf(25.0, 41.6, 41.7, 58.4).forEach { record.add(ms(it)) }

        // 1.5 periods: none; 2.496: one; 2.502: two; 3.504: three.
        assertEquals(6L, record.missedRefreshes(60f))
    }

    @Test
    fun aHigherRefreshRateTightensTheBudget() {
        val record = FrameRecord()
        listOf(8.3, 8.4, 16.7).forEach { record.add(ms(it)) }

        assertEquals(2.0 / 3, record.onTimeShare(120f), 1e-9)
        assertEquals(1.0, record.onTimeShare(60f))
        assertEquals(1L, record.missedRefreshes(120f))
    }

    @Test
    fun emptyOrNonsenseInputCountsAsNothingRecorded() {
        val record = FrameRecord()
        record.add(0)
        record.add(-5)

        assertEquals(0, record.frames)
        assertEquals(1.0, record.onTimeShare(60f))
        assertEquals(1.0, FrameRecord().apply { add(ms(40.0)) }.onTimeShare(0f))
        assertEquals(0L, record.missedRefreshes(0f))
    }

    @Test
    fun aSwipeIsTimedFromSettlingToItsVideosFirstFrame() {
        metrics.swipeSettled("v1")
        clock += 140.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(140L), metrics.report("test", 60f).swipeLatenciesMs)
    }

    @Test
    fun aVideoAlreadyShowingWhenItsPageSettlesCountsAsZero() {
        metrics.videoFirstFrame("v1")
        metrics.swipeSettled("v1")
        clock += 500.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(0L), metrics.report("test", 60f).swipeLatenciesMs)
    }

    @Test
    fun anotherVideosFrameOrAnImagePageNeverCompletesTheSwipe() {
        metrics.swipeSettled("v1")
        clock += 50.milliseconds
        metrics.videoFirstFrame("v2")
        metrics.swipeSettled(null)
        clock += 50.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(emptyList(), metrics.report("test", 60f).swipeLatenciesMs)
    }

    @Test
    fun aStaleEarlyFrameDoesNotCarryOverToALaterSwipe() {
        metrics.videoFirstFrame("v1")
        metrics.swipeSettled("v2")
        metrics.swipeSettled("v1")
        clock += 90.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(90L), metrics.report("test", 60f).swipeLatenciesMs)
    }

    @Test
    fun openTimesAreRecordedOnceFromConstruction() {
        clock += 300.milliseconds
        metrics.firstFrame()
        clock += 400.milliseconds
        metrics.firstFrame()
        metrics.contentReady()
        clock += 100.milliseconds
        metrics.contentReady()

        assertEquals(300L, metrics.firstFrameMs)
        assertEquals(700L, metrics.contentReadyMs)
    }

    @Test
    fun aVideoPreparedBeforeItsPageSettlesWaitedForNothing() {
        metrics.videoReady("v1")
        metrics.swipeSettled("v1")
        clock += 40.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(SwipeTiming(totalMs = 40, waitMs = 0)), metrics.report("test", 60f).swipes)
    }

    @Test
    fun preparationFinishingAfterSettlingIsTimedAsTheWait() {
        metrics.swipeSettled("v1")
        clock += 450.milliseconds
        metrics.videoReady("v1")
        clock += 30.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(SwipeTiming(totalMs = 480, waitMs = 450)), metrics.report("test", 60f).swipes)
    }

    @Test
    fun aVideoPreparedAgainAfterSettlingCountsAsAWaitDespiteAnEarlierPreparation() {
        // Prepared once, then its page was disposed; coming back it has to prepare again.
        metrics.videoReady("v1")
        metrics.swipeSettled("v1")
        clock += 200.milliseconds
        metrics.videoReady("v1")
        clock += 20.milliseconds
        metrics.videoReady("v1")
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(SwipeTiming(totalMs = 220, waitMs = 200)), metrics.report("test", 60f).swipes)
    }

    @Test
    fun anotherVideosPreparationDoesNotTimeThePendingSwipe() {
        metrics.swipeSettled("v1")
        clock += 100.milliseconds
        metrics.videoReady("v2")
        clock += 50.milliseconds
        metrics.videoFirstFrame("v1")

        assertEquals(listOf(SwipeTiming(totalMs = 150, waitMs = null)), metrics.report("test", 60f).swipes)
    }

    @Test
    fun aHostThatNeverReportsPreparationShowsNoSplit() {
        metrics.swipeSettled("v1")
        clock += 70.milliseconds
        metrics.videoFirstFrame("v1")

        val text = metrics.report("test", 60f).asText()
        assertTrue("  Preparation split: not reported on this platform" in text, text)
    }

    @Test
    fun theSplitSeparatesPreparedSwipesFromWaitedOnes() {
        val text =
            report(
                timings =
                    listOf(
                        SwipeTiming(totalMs = 10, waitMs = 0),
                        SwipeTiming(totalMs = 30, waitMs = 0),
                        SwipeTiming(totalMs = 20, waitMs = 0),
                        SwipeTiming(totalMs = 600, waitMs = 560),
                        SwipeTiming(totalMs = 90, waitMs = null),
                    ),
            ).asText()

        assertTrue("  Prepared before settling: 3 swipes, median 20 ms, p90 20 ms" in text, text)
        assertTrue(
            "  Waited for download or conversion: 1 swipes, median wait 560 ms, then median 40 ms to the frame" in text,
            text,
        )
        assertTrue("  Not reported: 1 swipes" in text, text)
    }

    @Test
    fun memoryKeepsThePeakAndIgnoresFailedReads() {
        metrics.threadMemory(100)
        metrics.threadMemory(300)
        metrics.threadMemory(200)
        metrics.swipeMemory(0)
        repeat(SpikeBudgets.MEMORY_WARMUP_SWIPES) { metrics.swipeMemory(500) }
        metrics.swipeMemory(1_000)
        metrics.swipeMemory(1_050)

        val report = metrics.report("test", 60f)
        assertEquals(300L, report.peakThreadMemoryBytes)
        assertEquals(SpikeBudgets.MEMORY_WARMUP_SWIPES + 2, report.swipeMemoryBytes.size)
        assertEquals(0.05, report.memoryGrowth!!, 1e-9)
    }

    @Test
    fun memoryGrowthDuringTheWarmUpIsNotCounted() {
        val warmup = List(SpikeBudgets.MEMORY_WARMUP_SWIPES) { 100L + it * 50 }
        val report = report(swipes = emptyList(), memory = warmup + listOf(2_000L, 2_100L, 2_150L))

        assertEquals(0.075, report.memoryGrowth!!, 1e-9)
        assertTrue("Memory over 23 swipes, after 20 to warm up: 7.5% growth (pass)" in report.asText())
    }

    @Test
    fun tooFewSwipesPastTheWarmUpIsNotRun() {
        val report = report(swipes = emptyList(), memory = List(SpikeBudgets.MEMORY_WARMUP_SWIPES + 1) { 100L })

        assertNull(report.memoryGrowth)
        assertTrue("after 20 to warm up: not run" in report.asText())
    }

    @Test
    fun percentilesUseTheSortedLatencies() {
        val report = report(swipes = listOf(400, 100, 300, 200, 500, 600, 700, 800, 900, 1_000))

        assertEquals(600L, report.swipeMedianMs)
        assertEquals(900L, report.swipeP90Ms)
    }

    @Test
    fun anEmptyRunReportsNotRunRatherThanPassing() {
        val text = report(swipes = emptyList()).asText()

        assertNull(report(swipes = emptyList()).swipeMedianMs)
        assertTrue("Feed scroll: 100.0% on time over 0 frames (not run)" in text, text)
        assertTrue("over 0 swipes (not run)" in text, text)
        assertTrue("Memory over 0 swipes, after 20 to warm up: not run" in text, text)
        assertTrue("Preparation split" !in text && "Prepared before" !in text, text)
        assertTrue("Peak memory in a long thread: not run" in text, text)
        assertTrue("First frame after opening: not measured" in text, text)
    }

    @Test
    fun eachBudgetPassesOrFailsOnItsOwnLine() {
        val report =
            report(
                swipes = listOf(100, 200, 350),
                memory = List(SpikeBudgets.MEMORY_WARMUP_SWIPES) { 50L } + listOf(100L, 120L),
                peak = SpikeBudgets.THREAD_MEMORY_BYTES + 1,
                feedShare = 0.995,
                threadShare = 0.98,
            )
        val text = report.asText()

        assertTrue("Feed scroll: 99.5% on time over 500 frames (pass)" in text, text)
        assertTrue("Thread scroll: 98.0% on time over 500 frames (FAIL)" in text, text)
        assertTrue("p90 200 ms over 3 swipes (pass)" in text, text)
        assertTrue("20.0% growth (FAIL)" in text, text)
        assertTrue("(FAIL)" in text.lines().first { it.startsWith("Peak memory") }, text)
    }

    private fun report(
        swipes: List<Long> = emptyList(),
        timings: List<SwipeTiming> = swipes.map { SwipeTiming(totalMs = it, waitMs = null) },
        memory: List<Long> = emptyList(),
        peak: Long = 0,
        feedShare: Double = 1.0,
        threadShare: Double = 1.0,
    ) = SpikeReport(
        platform = "test",
        refreshHz = 60f,
        firstFrameMs = null,
        contentReadyMs = null,
        onTime =
            SpikeScenario.entries.associateWith { scenario ->
                when (scenario) {
                    SpikeScenario.FEED -> feedShare to if (timings.isEmpty()) 0 else 500
                    SpikeScenario.THREAD -> threadShare to 500
                    else -> 1.0 to 0
                }
            },
        swipes = timings,
        swipeMemoryBytes = memory,
        peakThreadMemoryBytes = peak,
    )
}
