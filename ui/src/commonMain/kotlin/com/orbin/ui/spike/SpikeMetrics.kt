package com.orbin.ui.spike

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The scenarios Phase 0 measures; each keeps its own frame record. */
enum class SpikeScenario(
    val label: String,
) {
    FEED("Feed scroll"),
    THREAD("Thread scroll"),
    VIEWER("Media viewer"),
    IMMERSIVE("Immersive scroll"),
}

/**
 * Frame intervals for one scenario. A frame is on time when it arrives within one and a half
 * refresh periods of the one before; anything later means at least one refresh was missed.
 */
class FrameRecord {
    private val intervalsNanos = ArrayList<Long>()

    val frames: Int get() = intervalsNanos.size

    fun add(intervalNanos: Long) {
        if (intervalNanos > 0) intervalsNanos += intervalNanos
    }

    /** Share of frames on time at [refreshHz], 0..1; 1 when nothing was recorded. */
    fun onTimeShare(refreshHz: Float): Double {
        if (intervalsNanos.isEmpty() || refreshHz <= 0f) return 1.0
        val budget = NANOS_PER_SECOND / refreshHz * LATE_FACTOR
        return intervalsNanos.count { it <= budget }.toDouble() / intervalsNanos.size
    }

    /**
     * Refresh periods missed in total, on the same threshold as [onTimeShare]: up to 1.5 periods
     * misses none, up to 2.5 misses one, and so on.
     */
    fun missedRefreshes(refreshHz: Float): Long {
        if (refreshHz <= 0f) return 0
        val period = NANOS_PER_SECOND / refreshHz
        return intervalsNanos.sumOf { interval -> ceil(interval / period - LATE_FACTOR).toLong().coerceAtLeast(0) }
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000.0
        const val LATE_FACTOR = 1.5
    }
}

/** What Phase 0's exit criteria ask for (P1 in the plan). */
object SpikeBudgets {
    const val ON_TIME_SHARE = 0.99
    const val SWIPE_TO_VIDEO_MS = 300L
    const val THREAD_MEMORY_BYTES = 300L * 1024 * 1024
    const val FLAT_MEMORY_GROWTH = 0.10

    /**
     * Swipes before memory growth is measured. Caches fill to their caps over the first swipes by
     * design; growth after that is what would show a leak.
     */
    const val MEMORY_WARMUP_SWIPES = 20
}

/**
 * One timed swipe. [totalMs] runs from the page settling to its video's first frame. [waitMs] is
 * the part of it spent waiting for the platform to prepare the video (download or conversion):
 * 0 when it was prepared before the page settled, null when the platform does not report it.
 * What is left, [totalMs] minus [waitMs], is the player and the UI putting the frame on screen.
 */
data class SwipeTiming(
    val totalMs: Long,
    val waitMs: Long?,
)

/**
 * Everything the spike measures, kept in plain Kotlin so the arithmetic is tested and identical on
 * both platforms. [clock] is injectable for tests; the host creates this as early as it can, so
 * the open-to-frame times include the platform's own start-up of the screen.
 *
 * Swipe latency runs from the page settling to the first frame of that page's video. A video
 * that was already showing a frame when its page settled (preloaded, or the callbacks arrived in
 * the other order) counts as zero, never as a missed swipe. A host that reports [videoReady]
 * also splits each swipe into waiting for preparation and the rest; see [SwipeTiming].
 */
class SpikeMetrics(
    private val clock: TimeSource = TimeSource.Monotonic,
) {
    private val opened = clock.markNow()
    private val records = SpikeScenario.entries.associateWith { FrameRecord() }
    private val swipes = ArrayList<SwipeTiming>()
    private val swipeMemoryBytes = ArrayList<Long>()
    private val everReady = HashSet<String>()
    private var pendingSwipe: PendingSwipe? = null
    private var earlyFrame: String? = null
    private var peakThreadMemory = 0L

    /** Milliseconds from opening the spike to its first frame; null until that frame. */
    var firstFrameMs: Long? = null
        private set

    /** Milliseconds from opening the spike to the first frame showing the feed's threads. */
    var contentReadyMs: Long? = null
        private set

    fun firstFrame() {
        if (firstFrameMs == null) firstFrameMs = opened.elapsedNow().inWholeMilliseconds
    }

    fun contentReady() {
        if (contentReadyMs == null) contentReadyMs = opened.elapsedNow().inWholeMilliseconds
    }

    fun frames(scenario: SpikeScenario): FrameRecord = records.getValue(scenario)

    /** A swipe settled on a page; [videoId] is its video, or null for an image. */
    fun swipeSettled(videoId: String?) {
        val early = earlyFrame
        earlyFrame = null
        pendingSwipe = null
        when {
            videoId == null -> Unit
            videoId == early -> swipes += SwipeTiming(totalMs = 0, waitMs = 0)
            else -> pendingSwipe = PendingSwipe(videoId, clock.markNow(), readyBeforeSettling = videoId in everReady)
        }
    }

    /**
     * [videoId] is prepared and can play. Hosts call this each time they finish preparing it,
     * including again after a page was disposed and composed anew, so a repeat preparation after
     * the page settled is timed as a wait rather than taken for one done ahead.
     */
    fun videoReady(videoId: String) {
        everReady += videoId
        val pending = pendingSwipe ?: return
        if (pending.videoId == videoId && pending.readyAfterMs == null) {
            pending.readyAfterMs = pending.settled.elapsedNow().inWholeMilliseconds
        }
    }

    /** [videoId]'s first frame is on screen while its page is the settled one. */
    fun videoFirstFrame(videoId: String) {
        val pending = pendingSwipe
        if (pending == null || pending.videoId != videoId) {
            earlyFrame = videoId
            return
        }
        val total = pending.settled.elapsedNow().inWholeMilliseconds
        val wait =
            when {
                pending.readyAfterMs != null -> pending.readyAfterMs
                pending.readyBeforeSettling -> 0L
                else -> null
            }
        swipes += SwipeTiming(totalMs = total, waitMs = wait?.coerceAtMost(total))
        pendingSwipe = null
    }

    /** The app's memory just after a swipe, read off the main thread after the clock started. */
    fun swipeMemory(bytes: Long) {
        if (bytes > 0) swipeMemoryBytes += bytes
    }

    /** Called while a long thread is open, so the report keeps its peak. */
    fun threadMemory(bytes: Long) {
        if (bytes > peakThreadMemory) peakThreadMemory = bytes
    }

    fun report(
        platform: String,
        refreshHz: Float,
    ): SpikeReport =
        SpikeReport(
            platform = platform,
            refreshHz = refreshHz,
            firstFrameMs = firstFrameMs,
            contentReadyMs = contentReadyMs,
            onTime = records.mapValues { (_, record) -> record.onTimeShare(refreshHz) to record.frames },
            swipes = swipes.toList(),
            swipeMemoryBytes = swipeMemoryBytes.toList(),
            peakThreadMemoryBytes = peakThreadMemory,
        )

    private class PendingSwipe(
        val videoId: String,
        val settled: TimeMark,
        val readyBeforeSettling: Boolean,
    ) {
        var readyAfterMs: Long? = null
    }
}

/** One run's results and whether each budget passed. */
data class SpikeReport(
    val platform: String,
    val refreshHz: Float,
    val firstFrameMs: Long?,
    val contentReadyMs: Long?,
    val onTime: Map<SpikeScenario, Pair<Double, Int>>,
    val swipes: List<SwipeTiming>,
    val swipeMemoryBytes: List<Long>,
    val peakThreadMemoryBytes: Long,
) {
    val swipeLatenciesMs: List<Long> get() = swipes.map { it.totalMs }

    /** Median swipe-to-first-frame; null with no timed swipes. */
    val swipeMedianMs: Long? get() = median(swipeLatenciesMs)

    /** 90th percentile swipe-to-first-frame. */
    val swipeP90Ms: Long? get() = p90(swipeLatenciesMs)

    /**
     * Memory growth after the warm-up swipes, from the first measured swipe to the last, as a
     * share of the first; null until there are two swipes past the warm-up.
     */
    val memoryGrowth: Double? get() {
        val measured = swipeMemoryBytes.drop(SpikeBudgets.MEMORY_WARMUP_SWIPES)
        if (measured.size < 2) return null
        val first = measured.first()
        return (measured.last() - first).toDouble() / first
    }

    fun asText(): String =
        buildString {
            appendLine("Orbin redesign spike: $platform at ${refreshHz.roundToInt()} Hz")
            appendLine("First frame after opening: ${firstFrameMs.asMs()}")
            appendLine("Feed showing threads after opening: ${contentReadyMs.asMs()}")
            onTime.forEach { (scenario, result) ->
                val (share, frames) = result
                val verdict = if (frames == 0) NOT_RUN else verdict(share >= SpikeBudgets.ON_TIME_SHARE)
                appendLine("${scenario.label}: ${percent(share)} on time over $frames frames ($verdict)")
            }
            appendLine(swipeLine())
            swipeSplitLines().forEach(::appendLine)
            appendLine(memoryLine())
            appendLine(peakLine())
        }

    private fun swipeLine(): String {
        val p90 = swipeP90Ms
        val verdict = p90?.let { verdict(it <= SpikeBudgets.SWIPE_TO_VIDEO_MS) } ?: NOT_RUN
        val median = swipeMedianMs ?: "-"
        return "Page settled to video frame: median $median ms, p90 ${p90 ?: "-"} ms " +
            "over ${swipeLatenciesMs.size} swipes ($verdict)"
    }

    /**
     * Where the swipe time went: swipes whose video was prepared before settling show the
     * player and UI alone; the rest show the wait for preparation and the time after it.
     */
    private fun swipeSplitLines(): List<String> {
        if (swipes.isEmpty()) return emptyList()
        if (swipes.all { it.waitMs == null }) return listOf("  Preparation split: not reported on this platform")
        val ahead = swipes.filter { it.waitMs == 0L }.map { it.totalMs }
        val waited = swipes.filter { (it.waitMs ?: 0L) > 0L }
        val unknown = swipes.count { it.waitMs == null }
        return buildList {
            add("  Prepared before settling: ${ahead.size} swipes, median ${ms(median(ahead))}, p90 ${ms(p90(ahead))}")
            add(
                "  Waited for download or conversion: ${waited.size} swipes, " +
                    "median wait ${ms(median(waited.mapNotNull { it.waitMs }))}, " +
                    "then median ${ms(median(waited.map { it.totalMs - (it.waitMs ?: 0L) }))} to the frame",
            )
            if (unknown > 0) add("  Not reported: $unknown swipes")
        }
    }

    private fun memoryLine(): String {
        val growth = memoryGrowth
        val result =
            if (growth == null) {
                NOT_RUN
            } else {
                "${percent(growth)} growth (${verdict(growth <= SpikeBudgets.FLAT_MEMORY_GROWTH)})"
            }
        val warmup = SpikeBudgets.MEMORY_WARMUP_SWIPES
        return "Memory over ${swipeMemoryBytes.size} swipes, after $warmup to warm up: $result"
    }

    private fun peakLine(): String {
        val result =
            if (peakThreadMemoryBytes <= 0) {
                NOT_RUN
            } else {
                val pass = peakThreadMemoryBytes <= SpikeBudgets.THREAD_MEMORY_BYTES
                "${peakThreadMemoryBytes / MIB} MB (${verdict(pass)})"
            }
        return "Peak memory in a long thread: $result"
    }

    private fun Long?.asMs() = this?.let { "$it ms" } ?: "not measured"

    private fun ms(value: Long?) = value?.let { "$it ms" } ?: "-"

    private fun median(values: List<Long>): Long? = values.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }

    private fun p90(values: List<Long>): Long? =
        values.sorted().let { if (it.isEmpty()) null else it[((it.size - 1) * P90).toInt()] }

    private fun verdict(pass: Boolean) = if (pass) "pass" else "FAIL"

    private fun percent(share: Double) = "${(share * PERCENT * TENTHS).roundToInt() / TENTHS}%"

    private companion object {
        const val P90 = 0.9
        const val MIB = 1024 * 1024
        const val PERCENT = 100
        const val TENTHS = 10.0
        const val NOT_RUN = "not run"
    }
}
