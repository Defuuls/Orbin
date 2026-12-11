package com.orbin.presentation.thread

import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.nextLiveRefreshDelayMs
import com.orbin.presentation.copy.MessageKey
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * What live refresh needs from the thread that is on screen.
 * [open] is false for a saved copy and for a closed or archived thread, which must not be polled.
 */
internal data class LiveLook(
    val interval: LiveRefreshInterval,
    val open: Boolean,
    val busy: Boolean,
    val posts: Int,
    val missing: Boolean,
)

/** The delay and the stop rules for one open thread. Reads the hold as it is now. */
internal fun liveLook(hold: ThreadHold): LiveLook {
    val thread = hold.thread
    val stats = thread?.stats
    val open = thread != null && !hold.fromSaved && stats?.isClosed != true && stats?.isArchived != true
    return LiveLook(
        interval = hold.settings.threadReading.liveRefresh,
        open = open,
        busy = hold.loading,
        posts = thread?.allPosts?.size ?: 0,
        missing = hold.refreshError?.title == MessageKey.ERROR_NOT_FOUND_TITLE,
    )
}

/**
 * Waits out the reader's live-refresh interval, then refreshes, until the thread should stop.
 *
 * Automatic starts at the short delay and backs off while nothing new arrives. A fixed interval
 * never changes. Off returns before the first wait. A saved, closed, or archived thread returns
 * immediately. A refresh that reports the thread gone returns and does not schedule another.
 */
internal suspend fun pollLive(
    snapshot: () -> LiveLook,
    refresh: suspend () -> Unit,
    awaitIdle: suspend () -> Unit,
) {
    var waited: Long? = null
    var foundNew = false
    while (currentCoroutineContext().isActive) {
        val look = snapshot()
        if (!look.open) return
        val interval = nextLiveRefreshDelayMs(look.interval, waited, foundNew) ?: return
        delay(interval)
        val before = snapshot()
        if (!before.open || before.missing) return
        if (before.busy) {
            foundNew = false
            waited = interval
            continue
        }
        val count = before.posts
        refresh()
        awaitIdle()
        val after = snapshot()
        if (after.missing || !after.open) return
        foundNew = after.posts > count
        waited = interval
    }
}
