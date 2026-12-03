package com.orbin.feature.thread

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.orbin.core.model.SEQUENTIAL_REPLY_SWIPE_ACTIONS
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.SwipeThresholds
import com.orbin.core.model.sequentialStage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The reply swipe Android offers, from the saved settings: one rightward drag steps through up to
 * three actions in order. Actions Android replies can't run are dropped, so an empty list means
 * replies don't swipe at all.
 */
internal data class ReplySwipe(
    val actions: List<SwipeAction>,
    val vibrate: Boolean,
    val thresholds: SwipeThresholds,
) {
    /** The action a drag of [offsetDp] currently points at; past the last step it keeps the last. */
    fun actionAt(offsetDp: Float): SwipeAction? {
        if (offsetDp <= 0f || actions.isEmpty()) return null
        val stage = sequentialStage(offsetDp, thresholds)
        return if (stage <= 0) null else actions[minOf(stage, actions.size) - 1]
    }

    companion object {
        fun from(settings: SwipeSettings): ReplySwipe {
            val set = settings.replies.sequential
            return ReplySwipe(
                actions = set.activeActions(SwipeTarget.REPLY).filter { it in SEQUENTIAL_REPLY_SWIPE_ACTIONS },
                vibrate = set.vibrate,
                thresholds = settings.thresholds,
            )
        }
    }
}

/**
 * The link to one post on the board's own site: 4chan-style threads anchor posts as `#p123`,
 * other engines as `#123`.
 */
internal fun postWebUrl(
    threadUrl: String?,
    postId: String,
): String? =
    threadUrl?.let { url ->
        if ("/thread/" in url) "$url#p$postId" else "$url#$postId"
    }

/** Wraps a reply in the swipe; the row springs back once the action has run. */
@Composable
internal fun ReplySwipeRow(
    swipe: ReplySwipe,
    onAction: (SwipeAction) -> Unit,
    content: @Composable () -> Unit,
) {
    if (swipe.actions.isEmpty()) {
        content()
        return
    }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val currentSwipe by rememberUpdatedState(swipe)
    val currentAction by rememberUpdatedState(onAction)
    var lastStage by remember { mutableIntStateOf(0) }
    val offsetDp = with(density) { offset.value.toDp().value }
    Box(Modifier.fillMaxWidth()) {
        ReplySwipeBackground(swipe.actionAt(offsetDp), Modifier.matchParentSize())
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var overSlop = 0f
                        val drag =
                            awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                if (over > 0f) {
                                    change.consume()
                                    overSlop = over
                                }
                            }
                        if (drag != null && overSlop > 0f) {
                            val onDelta: (Float) -> Unit = { delta ->
                                val next = (offset.value + delta).coerceAtLeast(0f)
                                scope.launch { offset.snapTo(next) }
                                val stage =
                                    sequentialStage(
                                        with(density) { next.toDp().value },
                                        currentSwipe.thresholds,
                                    )
                                if (stage != lastStage) {
                                    if (currentSwipe.vibrate && stage > 0) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastStage = stage
                                }
                            }
                            onDelta(overSlop)
                            horizontalDrag(drag.id) { change ->
                                val delta = change.positionChange().x
                                if (delta != 0f) {
                                    onDelta(delta)
                                    change.consume()
                                }
                            }
                            val action =
                                currentSwipe.actionAt(
                                    with(density) { offset.value.toDp().value },
                                )
                            lastStage = 0
                            scope.launch { offset.animateTo(0f) }
                            action?.let(currentAction)
                        }
                    }
                },
        ) {
            content()
        }
    }
}

@Composable
private fun ReplySwipeBackground(
    action: SwipeAction?,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val background =
        when (action) {
            null -> colors.surfaceContainerLow
            SwipeAction.HIDE -> colors.errorContainer
            SwipeAction.FILTER_POSTER_ID -> colors.tertiaryContainer
            SwipeAction.SHARE, SwipeAction.OPEN_MEDIA -> colors.primaryContainer
            else -> colors.secondaryContainer
        }
    Box(modifier.background(background).padding(horizontal = 24.dp), contentAlignment = Alignment.CenterStart) {
        if (action != null) {
            val tint: Color = colors.contentColorFor(background)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(action.replyIcon, contentDescription = null, tint = tint)
                Spacer(Modifier.width(8.dp))
                Text(action.label, style = MaterialTheme.typography.labelLarge, color = tint)
            }
        }
    }
}

private val SwipeAction.replyIcon: ImageVector
    get() =
        when (this) {
            SwipeAction.COLLAPSE -> Icons.Outlined.UnfoldLess
            SwipeAction.HIDE -> Icons.Outlined.VisibilityOff
            SwipeAction.COPY_LINK -> Icons.Outlined.Link
            SwipeAction.SHARE -> Icons.Outlined.Share
            SwipeAction.OPEN_MEDIA -> Icons.Outlined.Image
            SwipeAction.FILTER_POSTER_ID -> Icons.Outlined.FilterAlt
            else -> Icons.Outlined.ContentCopy
        }
