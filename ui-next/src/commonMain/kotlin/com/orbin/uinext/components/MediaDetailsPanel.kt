package com.orbin.uinext.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbin.uinext.resources.Res
import com.orbin.uinext.resources.media_details_hide
import com.orbin.uinext.resources.media_details_show
import com.orbin.uinext.tokens.OrbinRadius
import com.orbin.uinext.tokens.OrbinType
import org.jetbrains.compose.resources.stringResource

/** How far a drag on the details handle must travel before it opens or closes the panel. */
private val DETAILS_DRAG_THRESHOLD = 32.dp

/**
 * Whether a vertical drag of [dragged] pixels (negative is up) settles the details panel open,
 * starting from [open]. Short drags leave it as it was.
 */
fun mediaDetailsOpenAfterDrag(
    open: Boolean,
    dragged: Float,
    threshold: Float,
): Boolean =
    when {
        dragged <= -threshold -> true
        dragged >= threshold -> false
        else -> open
    }

/**
 * The media viewer's swipe-up details: a handle at the bottom that opens a panel with the file's
 * name, format, size and position when it is dragged up or tapped, and closes it when dragged down
 * or tapped again. The handle claims its own vertical drag, so the pager behind it does not move.
 */
@Composable
fun MediaDetailsPanel(
    info: MediaFileInfo,
    position: String,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val currentOpen by rememberUpdatedState(open)
    val change by rememberUpdatedState(onOpenChange)
    val threshold = with(LocalDensity.current) { DETAILS_DRAG_THRESHOLD.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { dragged += it }
    val drag =
        Modifier.draggable(
            dragState,
            Orientation.Vertical,
            onDragStarted = { dragged = 0f },
            onDragStopped = { change(mediaDetailsOpenAfterDrag(currentOpen, dragged, threshold)) },
        )
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = bottomInset)
            .then(drag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (open) Res.string.media_details_hide else Res.string.media_details_show),
            style = OrbinType.label.withReaderFont(),
            color = reader.ink,
            modifier =
                Modifier
                    .testTag("media-details-handle")
                    .heightIn(min = 48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(OrbinRadius.pill))
                    .background(reader.surfaceVariant)
                    .clickable(role = Role.Button) { change(!currentOpen) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            Column(
                Modifier
                    .testTag("media-details-panel")
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = OrbinRadius.sheet, topEnd = OrbinRadius.sheet))
                    .background(reader.background)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MediaFileDetails(info)
                if (position.isNotBlank()) Text(position, color = reader.inkMuted)
            }
        }
    }
}
