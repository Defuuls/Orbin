package com.orbin.ui.spike

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Lets one off-screen video prepare at a time, while the video on screen never waits.
 *
 * On iOS a WebM is downloaded whole and converted on the device before it can play. Preparing
 * several at once can exhaust memory, and the video being watched would queue behind pages that
 * may never be reached. A host whose player prepares cheaply has no need for this.
 */
class SpikePreparationGate(
    private val pollInterval: Duration = 50.milliseconds,
) {
    private val permits = Semaphore(1)

    /**
     * Suspends until [isOnScreen] is true or no other off-screen video is preparing. The returned
     * turn must be released once preparation ends, whether it succeeded, failed or was cancelled.
     * Waiting stops as soon as the video comes on screen, so it never sits behind a neighbour.
     */
    suspend fun awaitTurn(isOnScreen: () -> Boolean): Turn {
        while (true) {
            if (isOnScreen()) return Turn(semaphore = null)
            if (permits.tryAcquire()) return Turn(semaphore = permits)
            delay(pollInterval)
        }
    }

    /** One video's turn. [release] is safe to call more than once; only the first call counts. */
    class Turn internal constructor(
        private var semaphore: Semaphore?,
    ) {
        /** True while this turn holds the off-screen slot. */
        val holdsSlot: Boolean get() = semaphore != null

        fun release() {
            semaphore?.release()
            semaphore = null
        }
    }
}
