package com.orbin.uisync.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.abs
import kotlin.math.roundToInt

/** The actions a post swipe can reach on Android; the settings' names map onto these by name. */
enum class SyncSwipeKind(
    val label: String,
) {
    WATCH("Watch"),
    SAVE("Save"),
    HIDE("Hide"),
    SHARE("Share"),
    OPEN_MEDIA("Open media"),
    ;

    companion object {
        /** The kind with this settings action [name], or null for one Android posts don't offer. */
        fun fromName(name: String): SyncSwipeKind? = entries.firstOrNull { it.name == name }
    }
}

/**
 * How swiping a post behaves, from the settings: dragging right steps through [actions] in order
 * (first, second, third), and dragging left hides the post when [hideEnabled].
 */
@Immutable
data class SyncPostSwipe(
    val actions: ImmutableList<SyncSwipeKind> = persistentListOf(),
    val hideEnabled: Boolean = true,
    val vibrate: Boolean = false,
    /** The long-press menu, in order: the swipe's own actions first, then the rest. */
    val menu: ImmutableList<SyncSwipeKind> = SyncSwipeKind.entries.toImmutableList(),
    /** Which step a drag of this many dp reached: 0 below the first stop, then 1, 2, 3… */
    val stageAt: (offsetDp: Float) -> Int,
) {
    companion object {
        /**
         * The swipe for the saved settings: [actionNames] are the settings' action names in order;
         * names Android posts don't offer are skipped. Nothing steps through when [enabled] is off.
         */
        fun fromSettings(
            enabled: Boolean,
            actionNames: List<String>,
            vibrate: Boolean,
            hideEnabled: Boolean,
            stageAt: (offsetDp: Float) -> Int,
            menuNames: List<String> = SyncSwipeKind.entries.map { it.name },
        ): SyncPostSwipe =
            SyncPostSwipe(
                actions =
                    if (enabled) {
                        actionNames
                            .mapNotNull(
                                SyncSwipeKind::fromName,
                            ).distinct()
                            .toImmutableList()
                    } else {
                        persistentListOf()
                    },
                hideEnabled = hideEnabled,
                vibrate = vibrate,
                menu = menuNames.mapNotNull(SyncSwipeKind::fromName).distinct().toImmutableList(),
                stageAt = stageAt,
            )

        /** Before the settings have loaded: only swipe-to-hide, as the feed always offered. */
        val HideOnly = SyncPostSwipe(stageAt = { if (abs(it) >= DEFAULT_FIRST_STOP_DP) 1 else 0 })

        private const val DEFAULT_FIRST_STOP_DP = 64f
    }
}

/** What releasing a drag at [offsetDp] does: run an action, hide the post, or nothing. */
sealed interface SyncSwipeOutcome {
    data class Run(
        val kind: SyncSwipeKind,
    ) : SyncSwipeOutcome

    data object Hide : SyncSwipeOutcome

    data object None : SyncSwipeOutcome
}

/** The action a drag currently points at: past the last step it keeps the last action. */
fun SyncPostSwipe.selectedAt(offsetDp: Float): SyncSwipeKind? {
    if (offsetDp <= 0f || actions.isEmpty()) return null
    val stage = stageAt(offsetDp)
    return if (stage <= 0) null else actions[minOf(stage, actions.size) - 1]
}

fun SyncPostSwipe.outcomeAt(offsetDp: Float): SyncSwipeOutcome =
    when {
        offsetDp > 0f -> selectedAt(offsetDp)?.let { SyncSwipeOutcome.Run(it) } ?: SyncSwipeOutcome.None
        offsetDp < 0f && hideEnabled && stageAt(offsetDp) > 0 -> SyncSwipeOutcome.Hide
        else -> SyncSwipeOutcome.None
    }

/** Wraps a feed row in the post swipe: the row springs back once the outcome has run. */
@Composable
internal fun SyncPostSwipeRow(
    swipe: SyncPostSwipe,
    onOutcome: (SyncSwipeOutcome) -> Unit,
    content: @Composable () -> Unit,
) {
    if (swipe.actions.isEmpty() && !swipe.hideEnabled) {
        content()
        return
    }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    // Moved in step with the finger, not through a launched snap: a snap still queued when the
    // finger lifts would cancel the spring back and the release would never be reported.
    var offsetPx by remember { mutableFloatStateOf(0f) }
    val currentSwipe by rememberUpdatedState(swipe)
    val currentOutcome by rememberUpdatedState(onOutcome)
    var lastStage by remember { mutableIntStateOf(0) }
    var rowWidth by remember { mutableFloatStateOf(0f) }
    val animateHidePosts = LocalSyncFeedChrome.current.animateHidePosts
    val offsetDp = with(density) { offsetPx.toDp().value }
    val draggable =
        rememberDraggableState { delta ->
            val next = offsetPx + delta
            // Only the directions this swipe uses can be dragged at all.
            val allowed = (next > 0f && currentSwipe.actions.isNotEmpty()) || (next < 0f && currentSwipe.hideEnabled)
            offsetPx = if (allowed) next else 0f
            val stage = currentSwipe.stageAt(with(density) { next.toDp().value })
            if (stage != lastStage) {
                if (currentSwipe.vibrate && stage > 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastStage = stage
            }
        }
    Box(Modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width.toFloat() }) {
        SwipeBackground(swipe, offsetDp, Modifier.matchParentSize())
        Box(
            Modifier
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .draggable(
                    state = draggable,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        val outcome = currentSwipe.outcomeAt(with(density) { offsetPx.toDp().value })
                        lastStage = 0
                        val animateHide = outcome == SyncSwipeOutcome.Hide && animateHidePosts
                        val target =
                            if (animateHide) {
                                -(rowWidth.takeIf { it > 0f } ?: offsetPx)
                            } else {
                                0f
                            }
                        animate(offsetPx, target) { value, _ -> offsetPx = value }
                        currentOutcome(outcome)
                        if (animateHide) offsetPx = 0f
                    },
                ),
        ) {
            content()
        }
    }
}

@Composable
private fun SwipeBackground(
    swipe: SyncPostSwipe,
    offsetDp: Float,
    modifier: Modifier,
) {
    val outcome = swipe.outcomeAt(offsetDp)
    val (kind, alignment) =
        when (outcome) {
            is SyncSwipeOutcome.Run -> outcome.kind to Alignment.CenterStart
            SyncSwipeOutcome.Hide -> SyncSwipeKind.HIDE to Alignment.CenterEnd
            SyncSwipeOutcome.None -> null to Alignment.Center
        }
    val colors = MaterialTheme.colorScheme
    val background =
        when (kind) {
            SyncSwipeKind.WATCH -> colors.secondaryContainer
            SyncSwipeKind.SAVE -> colors.tertiaryContainer
            SyncSwipeKind.HIDE -> colors.errorContainer
            SyncSwipeKind.SHARE, SyncSwipeKind.OPEN_MEDIA -> colors.primaryContainer
            null -> colors.surfaceContainerLow
        }
    Box(modifier.background(background).padding(horizontal = 24.dp), contentAlignment = alignment) {
        if (kind != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(kind.icon, contentDescription = null, tint = onSwipe(background))
                Spacer(Modifier.width(8.dp))
                Text(kind.label, style = MaterialTheme.typography.labelLarge, color = onSwipe(background))
            }
        }
    }
}

private val SyncSwipeKind.icon: ImageVector
    get() =
        when (this) {
            SyncSwipeKind.WATCH -> Icons.Outlined.Visibility
            SyncSwipeKind.SAVE -> Icons.Outlined.Bookmark
            SyncSwipeKind.HIDE -> Icons.Outlined.VisibilityOff
            SyncSwipeKind.SHARE -> Icons.Outlined.Share
            SyncSwipeKind.OPEN_MEDIA -> Icons.Outlined.Image
        }

@Composable
private fun onSwipe(background: Color): Color = MaterialTheme.colorScheme.contentColorFor(background)

/** The post's long-press menu: each action with its icon, run through the feed's callbacks. */
@Composable
internal fun SyncPostMenu(
    expanded: Boolean,
    kinds: ImmutableList<SyncSwipeKind>,
    onDismiss: () -> Unit,
    onSelect: (SyncSwipeKind) -> Unit,
    onShareImage: (() -> Unit)? = null,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        kinds.forEach { kind ->
            DropdownMenuItem(
                text = { Text(kind.label) },
                leadingIcon = { Icon(kind.icon, contentDescription = null) },
                onClick = { onSelect(kind) },
            )
        }
        if (onShareImage != null) {
            DropdownMenuItem(
                text = { Text("Share as image") },
                leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                onClick = onShareImage,
            )
        }
    }
}
