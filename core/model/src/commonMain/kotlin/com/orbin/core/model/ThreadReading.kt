package com.orbin.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * How often an open, live thread checks for new replies. [AUTO] keeps the adaptive behaviour:
 * it starts fast and slows down while nothing new arrives. The fixed choices never go below ten
 * seconds, so a reader can't poll a board faster than imageboard APIs ask clients to.
 */
@Serializable
enum class LiveRefreshInterval(
    val label: String,
    val seconds: Int,
) {
    AUTO("Automatic", 0),
    SECONDS_10("Every 10 seconds", TEN_SECONDS),
    SECONDS_15("Every 15 seconds", FIFTEEN_SECONDS),
    SECONDS_30("Every 30 seconds", THIRTY_SECONDS),
    MINUTE_1("Every minute", ONE_MINUTE),
    MINUTES_5("Every 5 minutes", FIVE_MINUTES),
    OFF("Off", -1),
}

/**
 * The delay before the next live refresh, or null when live refresh is off.
 *
 * [previousMs] is the delay that was just waited (null before the first check) and [foundNew] is
 * whether the last refresh brought new posts. Only [LiveRefreshInterval.AUTO] adapts: it returns to
 * [autoInitialMs] after new posts and otherwise multiplies the delay by [autoBackoff] up to [autoMaxMs].
 */
fun nextLiveRefreshDelayMs(
    interval: LiveRefreshInterval,
    previousMs: Long?,
    foundNew: Boolean,
    autoInitialMs: Long = AUTO_REFRESH_INITIAL_MS,
    autoMaxMs: Long = AUTO_REFRESH_MAX_MS,
    autoBackoff: Int = AUTO_REFRESH_BACKOFF,
): Long? =
    when (interval) {
        LiveRefreshInterval.OFF -> null
        LiveRefreshInterval.AUTO ->
            when {
                previousMs == null || foundNew -> autoInitialMs
                else -> (previousMs * autoBackoff).coerceAtMost(autoMaxMs)
            }
        else -> interval.seconds * MILLIS_PER_SECOND
    }

/**
 * Android thread and reply reading options: the new-reply highlight, the OP badge on the original
 * poster's replies, coloured indent lines, quote previews, volume-key navigation and the live
 * refresh interval. Saved as one snapshot and included in backups. The archive choice is stored
 * beside that snapshot: a backup does not carry it, and restoring one does not change it.
 */
@Serializable
data class ThreadReadingSettings(
    /** Mark replies that arrived since the last visit with a dot. */
    val highlightNewReplies: Boolean = true,
    /** Also tint the background of new replies. */
    val newReplyBackground: Boolean = true,
    /** Badge replies written by the thread's original poster, not only the opening post. */
    val markOpReplies: Boolean = true,
    /** Give each reply depth its own indent line colour. */
    val colorfulIndents: Boolean = true,
    /** Tapping a quote or backlink previews that post before jumping to it. */
    val quotePreviews: Boolean = true,
    /** The volume keys step to the previous and next post while a thread is open. */
    val volumeKeyNavigation: Boolean = false,
    /** Where the jump button sits. [JumpButtonEdge.END] is the bottom end. */
    val jumpButtonEdge: JumpButtonEdge = JumpButtonEdge.END,
    /**
     * When on, a thread the live site no longer has can offer the shipped archive.
     * Off asks for nothing and contacts nothing. Kept on the device, outside the backup snapshot.
     */
    @Transient
    val deletedThreadArchive: Boolean = false,
    val liveRefresh: LiveRefreshInterval = LiveRefreshInterval.AUTO,
) {
    companion object {
        val Default = ThreadReadingSettings()
    }
}

/**
 * The actions Android's sequential reply swipe carries out, in the order its settings list them.
 * The thread screen maps each one; a test in `feature:thread` keeps the two in step.
 */
val SEQUENTIAL_REPLY_SWIPE_ACTIONS: List<SwipeAction> =
    listOf(
        SwipeAction.COLLAPSE,
        SwipeAction.HIDE,
        SwipeAction.COPY_TEXT,
        SwipeAction.COPY_LINK,
        SwipeAction.SHARE,
        SwipeAction.OPEN_MEDIA,
        SwipeAction.FILTER_POSTER_ID,
    )

private const val AUTO_REFRESH_INITIAL_MS = 8_000L
private const val AUTO_REFRESH_MAX_MS = 60_000L
private const val AUTO_REFRESH_BACKOFF = 2
private const val MILLIS_PER_SECOND = 1_000L
private const val TEN_SECONDS = 10
private const val FIFTEEN_SECONDS = 15
private const val THIRTY_SECONDS = 30
private const val ONE_MINUTE = 60

/** Which end of the thread the jump button uses. Start is the leading edge. */
enum class JumpButtonEdge(
    val label: String,
) {
    END("Bottom end"),
    START("Bottom start"),
}

private const val FIVE_MINUTES = 300
