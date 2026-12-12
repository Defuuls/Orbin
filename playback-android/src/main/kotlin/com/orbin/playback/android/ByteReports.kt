package com.orbin.playback.android

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tells the core that bytes arrived, which restarts the stall clock (spec: "the clock starts at the
 * last byte"). Every chunk a player's data sources read counts, so a slow trickle still counts.
 *
 * Loader threads read in small chunks, many times a second, so reports are coalesced: the first
 * chunk after a quiet spell is reported at once, and then at most one report per [INTERVAL_MS] on
 * the main thread. The stall clock is 5 s, so 100 ms of coalescing cannot cause a false stall.
 */
@OptIn(UnstableApi::class)
internal class ByteReports(
    private val scheduler: MainScheduler,
    private val onBytes: () -> Unit,
) : TransferListener {
    private val scheduled = AtomicBoolean(false)

    @Volatile private var closed = false

    @Volatile private var lastDeliveredAt = Long.MIN_VALUE

    private val deliver =
        Runnable {
            scheduled.set(false)
            lastDeliveredAt = scheduler.nowMs()
            if (!closed) onBytes()
        }

    /** Called on a loader thread. */
    override fun onBytesTransferred(
        source: DataSource,
        dataSpec: DataSpec,
        isNetwork: Boolean,
        bytesTransferred: Int,
    ) {
        if (closed || bytesTransferred <= 0 || !scheduled.compareAndSet(false, true)) return
        val sinceLast = lastDeliveredAt.let { if (it == Long.MIN_VALUE) INTERVAL_MS else scheduler.nowMs() - it }
        scheduler.post((INTERVAL_MS - sinceLast).coerceAtLeast(0), deliver)
    }

    /** Stop reporting. A report already posted is dropped. */
    fun close() {
        closed = true
        scheduler.cancel(deliver)
    }

    override fun onTransferInitializing(
        source: DataSource,
        dataSpec: DataSpec,
        isNetwork: Boolean,
    ) = Unit

    override fun onTransferStart(
        source: DataSource,
        dataSpec: DataSpec,
        isNetwork: Boolean,
    ) = Unit

    override fun onTransferEnd(
        source: DataSource,
        dataSpec: DataSpec,
        isNetwork: Boolean,
    ) = Unit

    companion object {
        const val INTERVAL_MS = 100L
    }
}
