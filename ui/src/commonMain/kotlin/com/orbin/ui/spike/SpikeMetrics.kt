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
}

/**
 * Everything the spike measures, kept in plain Kotlin so the arithmetic is tested and identical on
 * both platforms. [clock] is injectable for tests; the host creates this as early as it can, so
 * the open-to-frame times include the platform's own start-up of the screen.
 *
 * Swipe latency runs from the page settling to the first frame of that page's video. A video
 * that was already showing a frame when its page settled (preloaded, or the callbacks arrived in
 * the other order) counts as zero, never as a missed swipe.
 */
class SpikeMetrics(
    private val clock: TimeSource = TimeSource.Monotonic,
) {
    private val opened = clock.markNow()
    private val records = SpikeScenario.entries.associateWith { FrameRecord() }
    private val swipeLatenciesMs = ArrayList<Long>()
    private val swipeMemoryBytes = ArrayList<Long>()
    private var pendingSwipe: Pair<String, TimeMark>? = null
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
            videoId == early -> swipeLatenciesMs += 0
            else -> pendingSwipe = videoId to clock.markNow()
        }
    }

    /** [videoId]'s first frame is on screen while its page is the settled one. */
    fun videoFirstFrame(videoId: String) {
        val pending = pendingSwipe
        if (pending == null || pending.first != videoId) {
            earlyFrame = videoId
            return
        }
        swipeLatenciesMs += pending.second.elapsedNow().inWholeMilliseconds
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
            swipeLatenciesMs = swipeLatenciesMs.toList(),
            swipeMemoryBytes = swipeMemoryBytes.toList(),
            peakThreadMemoryBytes = peakThreadMemory,
        )
}

/** One run's results and whether each budget passed. */
data class SpikeReport(
    val platform: String,
    val refreshHz: Float,
    val firstFrameMs: Long?,
    val contentReadyMs: Long?,
    val onTime: Map<SpikeScenario, Pair<Double, Int>>,
    val swipeLatenciesMs: List<Long>,
    val swipeMemoryBytes: List<Long>,
    val peakThreadMemoryBytes: Long,
) {
    /** Median swipe-to-first-frame; null with no timed swipes. */
    val swipeMedianMs: Long? get() = swipeLatenciesMs.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }

    /** 90th percentile swipe-to-first-frame. */
    val swipeP90Ms: Long? get() =
        swipeLatenciesMs.sorted().let { if (it.isEmpty()) null else it[((it.size - 1) * P90).toInt()] }

    /** Memory growth from the first swipe to the last, as a share of the first; null under two. */
    val memoryGrowth: Double? get() {
        if (swipeMemoryBytes.size < 2) return null
        val first = swipeMemoryBytes.first()
        return (swipeMemoryBytes.last() - first).toDouble() / first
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

    private fun memoryLine(): String {
        val growth = memoryGrowth
        val result =
            if (growth == null) {
                NOT_RUN
            } else {
                "${percent(growth)} growth (${verdict(growth <= SpikeBudgets.FLAT_MEMORY_GROWTH)})"
            }
        return "Memory over ${swipeMemoryBytes.size} swipes: $result"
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
