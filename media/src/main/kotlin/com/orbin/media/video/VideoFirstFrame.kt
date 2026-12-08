package com.orbin.media.video

import android.os.Trace
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * One play-request to first presented frame per clip.
 *
 * The section name is `VideoFirstFrame` when the player was already prepared, and
 * `VideoFirstFrameUnprepared` otherwise. Sections are async: the play request and the
 * presented frame are different messages, and a synchronous section must not span them.
 * Macrobenchmark reads those sections. Nothing here is drawn.
 *
 * [onPresented] is the shared end event: the first frame released while that player is
 * actually playing. A paused preload can render a frame earlier; that frame is ignored.
 */
object VideoFirstFrameTrace {
    private val log = VideoFirstFrameLog()
    private val players = AtomicInteger(0)

    fun onPlayRequested(
        clipId: String?,
        prepared: Boolean,
    ) {
        val request = log.onPlayRequested(clipId, prepared, System.nanoTime())
        if (request.endPrevious && request.previousSection != null) {
            Trace.endAsyncSection(request.previousSection, request.previousCookie)
        }
        val section = request.section ?: return
        Trace.beginAsyncSection(section, request.cookie)
        log.markArmed()
    }

    /** Closes the open section only when [clipId] is the clip that opened it. */
    fun onPresented(clipId: String) {
        val close = log.onPresented(clipId, System.nanoTime()) ?: return
        Trace.endAsyncSection(close.section, close.cookie)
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
    private var openCookie = 0
    private var nextCookie = 1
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
            return PlayRequest(
                endPrevious = false,
                previousSection = null,
                previousCookie = 0,
                section = null,
                cookie = 0,
            )
        }
        val endPrevious = armed
        val previousSection = openSection
        val previousCookie = openCookie
        openClip = clipId
        openPrepared = prepared
        startedAtNs = nowNs
        armed = false
        val section = if (prepared) PREPARED_SECTION else UNPREPARED_SECTION
        openSection = section
        openCookie = nextCookie
        nextCookie += 1
        return PlayRequest(
            endPrevious = endPrevious,
            previousSection = previousSection,
            previousCookie = previousCookie,
            section = section,
            cookie = openCookie,
        )
    }

    /**
     * Closes the open clip when [clipId] is that clip. A frame from a paused preload,
     * which has a different id, does not close it.
     */
    fun onPresented(
        clipId: String,
        nowNs: Long,
    ): FrameClose? {
        if (openClip != clipId) return null
        val section = openSection ?: return null
        val cookie = openCookie
        if (!onFirstFrame(nowNs)) return null
        return FrameClose(section, cookie)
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
    val previousSection: String?,
    val previousCookie: Int,
    val section: String?,
    val cookie: Int,
)

internal data class FrameClose(
    val section: String,
    val cookie: Int,
)

internal const val PREPARED_SECTION = "VideoFirstFrame"
internal const val UNPREPARED_SECTION = "VideoFirstFrameUnprepared"
