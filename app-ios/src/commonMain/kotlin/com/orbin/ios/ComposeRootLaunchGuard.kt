package com.orbin.ios

/**
 * Where a Compose launch's progress is kept. iOS keeps it in the user defaults and writes it
 * before the root is built, so a crash still leaves a record. The count and the build it belongs
 * to are written in the same place, so a relaunch sees them.
 */
internal interface ComposeRootLaunchStore {
    /**
     * Epoch millis when this launch started building the Compose root, or null when no launch
     * is waiting on a first frame.
     */
    var startedAtMillis: Long?

    /**
     * How many Compose launches in a row, for [countedBuild], started and never drew inside the
     * time limit. A draw inside the limit sets this back to 0.
     */
    var consecutiveMisses: Int

    /** The app build [consecutiveMisses] belongs to. A different build clears the count. */
    var countedBuild: String?
}

/**
 * Whether this launch may build the Compose root.
 *
 * The Compose root is the only interface. This is the way back to the existing root when that
 * root does not appear. [rootWillBuild] records that a launch is starting, and [rootDrew]
 * records that the first frame arrived inside [DRAW_LIMIT_MILLIS]. A launch that was still
 * recorded as starting, or a first frame at or after the limit, is a miss.
 *
 * One miss opens the existing root for that launch, and the launch after it tries the Compose
 * root again. Two misses in a row ([CONSECUTIVE_MISS_LIMIT]) keep every later launch on the
 * existing root until [build] changes, which clears the count and tries the Compose root again.
 * A draw inside the limit sets the count back to 0.
 *
 * [DRAW_LIMIT_MILLIS] is fifteen seconds. It is only the first Compose frame, the tab bar,
 * which is drawn before the hosted reader is ready to tap. A cold start on a phone draws that
 * frame in a small fraction of this, and fifteen seconds is the same window Android uses before
 * a launch counts as having worked. It still leaves room for a slow simulator: the cold-start
 * test waits sixty seconds for the Home tab to be tappable, which is after this frame, so a
 * healthy launch is not mistaken for a hang. A blank window longer than this is a launch that
 * never drew. The host swaps to the existing root on that timeout only when no frame has drawn,
 * so the screen it replaces is blank. A frame that arrives after the swap does not count and
 * does not bring the Compose root back.
 */
internal class ComposeRootLaunchGuard(
    private val store: ComposeRootLaunchStore,
    private val nowMillis: () -> Long,
    private val build: String,
    private val drawLimitMillis: Long = DRAW_LIMIT_MILLIS,
) {
    /**
     * Whether this launch should build the Compose root. Call once, before building.
     * A launch left recorded as starting counts as a miss. At [CONSECUTIVE_MISS_LIMIT] misses
     * this keeps returning false until [build] changes.
     */
    fun allowsComposeRoot(): Boolean {
        if (store.countedBuild != null && store.countedBuild != build) {
            store.countedBuild = build
            store.consecutiveMisses = 0
            store.startedAtMillis = null
            return true
        }
        store.countedBuild = build
        if (store.startedAtMillis != null) {
            store.startedAtMillis = null
            store.consecutiveMisses += 1
            return false
        }
        return store.consecutiveMisses < CONSECUTIVE_MISS_LIMIT
    }

    /** The Compose root is about to be built. Call only when [allowsComposeRoot] was true. */
    fun rootWillBuild() {
        store.startedAtMillis = nowMillis()
    }

    /**
     * The first frame has been drawn. True only when it arrived within [drawLimitMillis], and
     * then the in-progress launch is cleared and [ComposeRootLaunchStore.consecutiveMisses] is
     * set back to 0. A late frame, including one that arrives after the host has already given
     * up, returns false and changes nothing: it does not undo the fallback.
     */
    fun rootDrew(): Boolean {
        if (store.startedAtMillis == null || drawTimedOut()) return false
        store.startedAtMillis = null
        store.consecutiveMisses = 0
        return true
    }

    /** True when [rootWillBuild] was called and [drawLimitMillis] has passed with no in-time draw. */
    fun drawTimedOut(): Boolean {
        val started = store.startedAtMillis ?: return false
        return nowMillis() - started >= drawLimitMillis
    }

    /**
     * The host waited [drawLimitMillis] and no frame had drawn. Records the miss, clears the
     * in-progress launch, and returns true so this launch can open the existing root. A later
     * [rootDrew] returns false and does not undo the miss.
     */
    fun consumeMissedDraw(): Boolean {
        if (store.startedAtMillis == null) return false
        store.startedAtMillis = null
        store.countedBuild = build
        store.consecutiveMisses += 1
        return true
    }

    companion object {
        const val DRAW_LIMIT_MILLIS = 15_000L

        /** After this many missed Compose launches in a row, stay on the existing root. */
        const val CONSECUTIVE_MISS_LIMIT = 2
    }
}
