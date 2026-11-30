package com.orbin.ios

import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeDistance
import com.orbin.core.model.SwipeEdge
import com.orbin.core.model.SwipeLayout
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.swipeStop
import kotlin.math.abs

/**
 * One action the native reader can run from a swipe or a context menu, as Swift reads it: [name]
 * is the shared [SwipeAction] name, [colorToken] a `SwipeColorToken` name each view maps to a colour.
 */
data class NativeGestureAction(
    val name: String,
    val label: String,
    val iconKey: String,
    val colorToken: String,
)

/** Where a drag currently is: no stop yet, or the action a release would run and how far it went. */
data class NativeSwipeState(
    val action: NativeGestureAction?,
    val isLeading: Boolean,
    val isLong: Boolean,
)

/**
 * The actions the native reader carries out. Everything here is read-only; actions it can't run yet
 * (mark read, poster-ID filters) resolve to nothing instead of doing something else.
 */
internal val NATIVE_GESTURE_ACTIONS: Set<SwipeAction> =
    setOf(
        SwipeAction.WATCH,
        SwipeAction.SAVE,
        SwipeAction.HIDE,
        SwipeAction.COLLAPSE,
        SwipeAction.SHARE,
        SwipeAction.OPEN_MEDIA,
        SwipeAction.COPY_LINK,
        SwipeAction.COPY_TEXT,
        SwipeAction.OPEN_IN_BROWSER,
        SwipeAction.OPEN_BOARD,
    )

internal fun SwipeAction.toNative(): NativeGestureAction = NativeGestureAction(name, label, iconKey, colorToken.name)

private fun SwipeAction.supported(): SwipeAction = if (this in NATIVE_GESTURE_ACTIONS) this else SwipeAction.NONE

/** Posts are feed cards; replies are every post inside a thread. */
fun nativeSwipeTarget(isReply: Boolean): SwipeTarget = if (isReply) SwipeTarget.REPLY else SwipeTarget.POST

/**
 * What a drag of [offset] points would do on a row, from the shared edge set for [target]. With
 * [backOwnsLeading] (swipe anywhere to go back, in a thread), rightward drags belong to Back, so the
 * leading edge never acts.
 */
fun nativeSwipeState(
    settings: SwipeSettings,
    target: SwipeTarget,
    offset: Float,
    backOwnsLeading: Boolean = false,
): NativeSwipeState {
    val stop = swipeStop(offset, settings.thresholds) ?: return NativeSwipeState(null, offset > 0f, false)
    val (edge, distance) = stop
    val action =
        if (backOwnsLeading && edge == SwipeEdge.LEADING) {
            SwipeAction.NONE
        } else {
            settings.resolveEdge(target, edge, distance).supported()
        }
    return NativeSwipeState(
        action = action.takeIf { it != SwipeAction.NONE }?.toNative(),
        isLeading = edge == SwipeEdge.LEADING,
        isLong = distance == SwipeDistance.LONG,
    )
}

/** Whether a drag towards [leading] can act at all, so a row with nothing on that edge stays put. */
fun nativeEdgeHasActions(
    settings: SwipeSettings,
    target: SwipeTarget,
    leading: Boolean,
    backOwnsLeading: Boolean = false,
): Boolean {
    if (leading && backOwnsLeading) return false
    val edge = if (leading) SwipeEdge.LEADING else SwipeEdge.TRAILING
    return SwipeDistance.entries.any { settings.resolveEdge(target, edge, it).supported() != SwipeAction.NONE }
}

/**
 * The context menu for a post or reply: the configured swipe actions first, then the rest, limited
 * to what the native reader runs. [hasMedia] drops Open media from rows without a file.
 */
fun nativeContextMenu(
    settings: SwipeSettings,
    target: SwipeTarget,
    hasMedia: Boolean,
): List<NativeGestureAction> =
    settings
        .longPressMenu(target, SwipeLayout.EDGE)
        .filter { it in NATIVE_GESTURE_ACTIONS && (hasMedia || it != SwipeAction.OPEN_MEDIA) }
        .map { it.toNative() }

/** The choices for one swipe slot in Settings, None first. */
fun nativeSwipeChoices(target: SwipeTarget): List<NativeGestureAction> =
    SwipeAction
        .choicesFor(target)
        .filter { it == SwipeAction.NONE || it in NATIVE_GESTURE_ACTIONS }
        .map { it.toNative() }

/** The action stored in one slot, as Settings shows it. */
fun nativeSwipeSlot(
    settings: SwipeSettings,
    target: SwipeTarget,
    leading: Boolean,
    long: Boolean,
): NativeGestureAction {
    val edge = if (leading) SwipeEdge.LEADING else SwipeEdge.TRAILING
    val distance = if (long) SwipeDistance.LONG else SwipeDistance.SHORT
    val slot = settings.edgeSet(target).slot(edge, distance)
    return slot.supported().toNative()
}

/** A copy of [settings] with one edge slot set to the action named [actionName]; other slots are kept. */
fun nativeWithSwipeSlot(
    settings: SwipeSettings,
    target: SwipeTarget,
    leading: Boolean,
    long: Boolean,
    actionName: String,
): SwipeSettings {
    val surface = settings.surface(target)
    val edge = if (leading) SwipeEdge.LEADING else SwipeEdge.TRAILING
    val distance = if (long) SwipeDistance.LONG else SwipeDistance.SHORT
    val action = SwipeAction.fromName(actionName).takeIf { it.appliesTo(target) } ?: SwipeAction.NONE
    return settings.withSurface(target, surface.copy(edge = surface.edge.with(edge, distance, action)))
}

/**
 * Whether a finished drag in a thread goes back: only with swipe anywhere to go back on, for a
 * mostly horizontal rightward drag past the long stop (so a short slip while scrolling never leaves).
 */
fun nativeBackSwipeCommits(
    enabled: Boolean,
    settings: SwipeSettings,
    translationX: Float,
    translationY: Float,
): Boolean = enabled && translationX >= settings.thresholds.long && abs(translationY) * 2 < translationX

/** A post's own address: the thread's address with the post anchor its site uses. */
fun nativePostWebUrl(
    threadUrl: String,
    postId: Long,
): String = if ("/thread/" in threadUrl) "$threadUrl#p$postId" else "$threadUrl#$postId"

/**
 * Tap the status bar to go to the top, and tap again to return. The first tap remembers where the
 * reader was; a tap while still at the top returns there; scrolling by hand forgets it.
 */
class NativeScrollReturn {
    private var saved: Double? = null

    /** The offset to scroll to for a status-bar tap at [offset]; [top] is the list's top offset. */
    fun onStatusBarTap(
        offset: Double,
        top: Double,
    ): Double {
        val back = saved
        return if (back != null && abs(offset - top) <= AT_TOP_SLOP) {
            saved = null
            back
        } else {
            saved = if (abs(offset - top) > AT_TOP_SLOP) offset else null
            top
        }
    }

    /** The reader started scrolling by hand, so the next tap goes to the top again. */
    fun onUserScroll() {
        saved = null
    }

    /** Whether a tap now would return instead of going to the top. */
    val canReturn: Boolean get() = saved != null

    private companion object {
        const val AT_TOP_SLOP = 8.0
    }
}
