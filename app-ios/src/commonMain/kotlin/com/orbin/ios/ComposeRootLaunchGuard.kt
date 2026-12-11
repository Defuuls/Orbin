package com.orbin.ios

/**
 * Where a Compose launch's progress is kept. iOS keeps it in the user defaults and writes it
 * before the root is built, so a crash still leaves a record.
 */
internal interface ComposeRootLaunchStore {
    /**
     * Epoch millis when this launch started building the Compose root, or null when no launch
     * is waiting on a first frame.
     */
    var startedAtMillis: Long?
}

/**
 * Whether this launch may build the Compose root.
 *
 * The Compose root is the only interface. This is the way back to the existing root when that
 * root does not appear. [rootWillBuild] records that a launch is starting, and [rootDrew]
 * records that the first frame arrived. [allowsComposeRoot] is false when the previous launch
 * was still recorded as starting: the process died or hung before the first frame. A first
 * frame that arrives at or after [DRAW_LIMIT_MILLIS] does not count as a draw, so the same
 * thing happens. The existing root is used for that one launch. The launch after it tries the
 * Compose root again, and a draw inside the limit clears the record.
 *
 * [DRAW_LIMIT_MILLIS] is fifteen seconds. It is only the first Compose frame, the tab bar,
 * which is drawn before the hosted reader is ready to tap. A cold start on a phone draws that
 * frame in a small fraction of this, and fifteen seconds is the same window Android uses before
 * a launch counts as having worked. It still leaves room for a slow simulator: the cold-start
 * test waits sixty seconds for the Home tab to be tappable, which is after this frame, so a
 * healthy launch is not mistaken for a hang. A blank window longer than this is a launch that
 * never drew.
 */
internal class ComposeRootLaunchGuard(
    private val store: ComposeRootLaunchStore,
    private val nowMillis: () -> Long,
    private val drawLimitMillis: Long = DRAW_LIMIT_MILLIS,
) {
    /**
     * Whether this launch should build the Compose root. Call once, before building.
     * A launch that was recorded and never drew opens the existing root this once.
     */
    fun allowsComposeRoot(): Boolean = !consumeMissedDraw()

    /** The Compose root is about to be built. Call only when [allowsComposeRoot] was true. */
    fun rootWillBuild() {
        store.startedAtMillis = nowMillis()
    }

    /**
     * The first frame has been drawn. True when it arrived within [drawLimitMillis], and then
     * the record is cleared. A late frame leaves the record, so this launch should open the
     * existing root.
     */
    fun rootDrew(): Boolean {
        if (store.startedAtMillis == null || drawTimedOut()) return false
        store.startedAtMillis = null
        return true
    }

    /** True when [rootWillBuild] was called and [drawLimitMillis] has passed with no in-time draw. */
    fun drawTimedOut(): Boolean {
        val started = store.startedAtMillis ?: return false
        return nowMillis() - started >= drawLimitMillis
    }

    /**
     * A recorded launch never drew. Clears that record and returns true, so the miss is used
     * once: the next [allowsComposeRoot] tries the Compose root again. Call when
     * [drawLimitMillis] has elapsed without a frame, or after [rootDrew] returns false.
     */
    fun consumeMissedDraw(): Boolean {
        val missed = store.startedAtMillis != null
        if (missed) store.startedAtMillis = null
        return missed
    }

    companion object {
        const val DRAW_LIMIT_MILLIS = 15_000L
    }
}
