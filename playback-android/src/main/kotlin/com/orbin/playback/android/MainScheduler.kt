package com.orbin.playback.android

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * The main thread's message queue, as the engine uses it: post later, cancel, read the time.
 * [post] and [cancel] are safe from any thread; tasks always run on the main thread.
 */
interface MainScheduler {
    /** Monotonic milliseconds, the clock [post] delays are measured on. */
    fun nowMs(): Long

    fun post(
        delayMs: Long,
        task: Runnable,
    )

    fun cancel(task: Runnable)
}

/** [MainScheduler] on the main [Looper]. */
class HandlerScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : MainScheduler {
    override fun nowMs(): Long = SystemClock.uptimeMillis()

    override fun post(
        delayMs: Long,
        task: Runnable,
    ) {
        handler.postDelayed(task, delayMs.coerceAtLeast(0))
    }

    override fun cancel(task: Runnable) = handler.removeCallbacks(task)
}
