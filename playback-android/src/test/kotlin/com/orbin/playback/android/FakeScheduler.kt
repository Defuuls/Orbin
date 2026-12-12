package com.orbin.playback.android

/** A [MainScheduler] on virtual time. Tasks run only when the test advances the clock. */
class FakeScheduler : MainScheduler {
    private data class Entry(
        val dueMs: Long,
        val order: Long,
        val task: Runnable,
    )

    private val queue = mutableListOf<Entry>()
    private var nextOrder = 0L
    var now = 0L
        private set

    val pending: Int get() = queue.size

    override fun nowMs(): Long = now

    override fun post(
        delayMs: Long,
        task: Runnable,
    ) {
        queue += Entry(now + delayMs.coerceAtLeast(0), nextOrder++, task)
    }

    override fun cancel(task: Runnable) {
        queue.removeAll { it.task === task }
    }

    /** Run the single next due task, if any is due now. Returns whether one ran. */
    fun runOne(): Boolean {
        val next = queue.filter { it.dueMs <= now }.minWithOrNull(compareBy({ it.dueMs }, { it.order })) ?: return false
        queue.remove(next)
        next.task.run()
        return true
    }

    /** Run everything due now, including what those tasks post for now. */
    fun runDue() {
        var ran = runOne()
        while (ran) ran = runOne()
    }

    /** Move the clock forward by [ms], running each task at its own time. */
    fun advance(ms: Long) {
        val end = now + ms
        while (true) {
            runDue()
            val next = queue.minOfOrNull { it.dueMs } ?: break
            if (next > end) break
            now = next
        }
        now = end
        runDue()
    }
}
