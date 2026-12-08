package com.orbin.media.video

import android.os.Looper
import android.os.Trace
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * One play-request to first-frame interval per clip.
 *
 * The section name is `VideoFirstFrame` when the player was already prepared, and
 * `VideoFirstFrameUnprepared` otherwise. Macrobenchmark reads those sections. Nothing here is drawn.
 */
object VideoFirstFrameTrace {
    private val log = VideoFirstFrameLog()
    private val players = AtomicInteger(0)

    fun onPlayRequested(
        clipId: String?,
        prepared: Boolean,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        val request = log.onPlayRequested(clipId, prepared, System.nanoTime())
        if (request.endPrevious) {
            Trace.endSection()
        }
        val section = request.section ?: return
        if (Trace.isEnabled()) {
            Trace.beginSection(section)
            log.markArmed()
        }
    }

    fun onFirstFrame() {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        if (log.onFirstFrame(System.nanoTime()) && Trace.isEnabled()) {
            Trace.endSection()
        }
    }

    fun markPrepared(clipId: String) {
        log.markPrepared(clipId)
    }

    fun isPrepared(clipId: String): Boolean = log.isPrepared(clipId)

    fun playerCreated() {
        players.incrementAndGet()
    }

    fun playerReleased() {
        players.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    fun playerCount(): Int = players.get()
}

/**
 * Pure record of first-frame intervals. Unit tests drive this directly so they never touch [Trace].
 */
internal class VideoFirstFrameLog {
    data class Sample(
        val clipId: String,
        val prepared: Boolean,
        val durationMs: Double,
    )

    private val preparedIds = mutableSetOf<String>()
    private val completed = mutableSetOf<String>()
    private val recorded = CopyOnWriteArrayList<Sample>()
    private var openClip: String? = null
    private var openPrepared = false
    private var openSection: String? = null
    private var armed = false
    private var startedAtNs = 0L

    fun markPrepared(clipId: String) {
        preparedIds += clipId
    }

    fun isPrepared(clipId: String): Boolean = clipId in preparedIds

    /** Section to begin, and whether a previously armed section has to be closed first. */
    fun onPlayRequested(
        clipId: String?,
        prepared: Boolean,
        nowNs: Long,
    ): PlayRequest {
        if (clipId == null || clipId in completed || openClip == clipId) {
            return PlayRequest(endPrevious = false, section = null)
        }
        val endPrevious = armed
        openClip = clipId
        openPrepared = prepared
        startedAtNs = nowNs
        armed = false
        val section = if (prepared) PREPARED_SECTION else UNPREPARED_SECTION
        openSection = section
        return PlayRequest(endPrevious = endPrevious, section = section)
    }

    fun markArmed() {
        armed = true
    }

    /** True when a begun section must be closed. */
    fun onFirstFrame(nowNs: Long): Boolean {
        val clip = openClip ?: return false
        val section = openSection
        recorded += Sample(clip, openPrepared, (nowNs - startedAtNs) / NANOS_PER_MILLI)
        completed += clip
        openClip = null
        openSection = null
        val shouldEnd = armed && section != null
        armed = false
        return shouldEnd
    }

    fun samples(): List<Sample> = recorded.toList()

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000.0
    }
}

internal data class PlayRequest(
    val endPrevious: Boolean,
    val section: String?,
)

internal const val PREPARED_SECTION = "VideoFirstFrame"
internal const val UNPREPARED_SECTION = "VideoFirstFrameUnprepared"
