package com.orbin.uipulse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Test tag of the viewer's pager. */
const val PULSE_VIEWER_TAG = "pulse-viewer"

/** Test tag of one inline attachment. */
fun pulseMediaTag(id: String): String = "pulse-media:$id"

/** How many attachments a post shows inline; the rest are one tap away in the viewer. */
internal const val INLINE_MAX = 4

/** Used when an attachment's shape is unknown, so the space it takes is stable while it loads. */
internal const val UNKNOWN_ASPECT = 4f / 3f

/** Taller than this and an inline attachment is cropped, so one image never fills the stream. */
internal const val MIN_ASPECT = 0.5f
internal const val MAX_ASPECT = 3f

private val InlineMaxHeight = 420.dp
private val PlayMarkSize = 48.dp
private val TouchMinHeight = 48.dp
private val DismissDragThreshold = 96.dp
private const val PLAY_MARK_ALPHA = 0.55f

/**
 * How the host draws media. The module never fetches anything: [preview] is called for an inline
 * attachment and [full] for the viewer's page, and only for attachments that are not covered.
 * [full] is told whether its page is the settled one, so it can release what it holds when not.
 */
class PulseMediaSlots(
    val preview: @Composable (media: PulseMediaUi, modifier: Modifier) -> Unit,
    val full: @Composable (media: PulseMediaUi, active: Boolean, modifier: Modifier) -> Unit,
)

/** Every word media shows, supplied by the host so the screens stay free of resources. */
data class PulseMediaLabels(
    val image: String,
    val video: String,
    val covered: String,
    val noPreview: String,
    val close: String,
    val more: (Int) -> String,
)

/** What a stream needs to show media: the loaders, the words, what is revealed and what a tap does. */
class PulseStreamMedia(
    val slots: PulseMediaSlots,
    val labels: PulseMediaLabels,
    val revealed: Set<String>,
    val onReveal: (String) -> Unit,
    val onOpen: (String) -> Unit,
)

/** Every attachment of the stream in reading order: what the viewer pages through. */
fun streamMedia(lines: List<PulseLineUi>): List<PulseMediaUi> = lines.flatMap { it.media }.distinctBy { it.id }

/** The position of [id] in [items], or -1 when it is not there; a missing one never opens the first. */
fun mediaIndexOf(
    items: List<PulseMediaUi>,
    id: String?,
): Int = if (id == null) -1 else items.indexOfFirst { it.id == id }

/** Whether [media] is still behind its cover. */
internal fun isHidden(
    media: PulseMediaUi,
    revealed: Set<String>,
): Boolean = media.covered && media.id !in revealed

/** The shape an inline attachment takes: its own, within bounds, or a stable default. */
internal fun inlineAspect(ratio: Float): Float =
    if (ratio.isNaN() || ratio <= 0f) UNKNOWN_ASPECT else ratio.coerceIn(MIN_ASPECT, MAX_ASPECT)

/** "2 / 5" for the viewer's second of five pages. */
internal fun viewerPosition(
    page: Int,
    count: Int,
): String = "${page + 1} / $count"

private fun describe(
    media: PulseMediaUi,
    labels: PulseMediaLabels,
): String =
    listOf(if (media.video) labels.video else labels.image, media.details)
        .filter { it.isNotBlank() }
        .joinToString(", ")

/** A post's attachments, each the width of the line, under its text. */
@Composable
internal fun PulseInlineMedia(
    items: List<PulseMediaUi>,
    media: PulseStreamMedia,
) {
    val shown = items.take(INLINE_MAX)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        shown.forEach { item -> MediaTile(item, media) }
        val extra = items.size - shown.size
        if (extra > 0) {
            TextButton(
                onClick = { media.onOpen(items[shown.size].id) },
                modifier = Modifier.heightIn(min = TouchMinHeight),
            ) { Text(media.labels.more(extra)) }
        }
    }
}

@Composable
private fun MediaTile(
    item: PulseMediaUi,
    media: PulseStreamMedia,
) {
    val hidden = isHidden(item, media.revealed)
    val description = describe(item, media.labels)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(max = InlineMaxHeight)
                .aspectRatio(inlineAspect(item.aspectRatio))
                .clipToBounds()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(role = Role.Button) { if (hidden) media.onReveal(item.id) else media.onOpen(item.id) }
                .semantics { contentDescription = description }
                .testTag(pulseMediaTag(item.id)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            hidden -> CoverText(media.labels.covered)
            item.previewUrl.isBlank() -> CoverText(media.labels.noPreview)
            else -> media.slots.preview(item, Modifier.fillMaxSize())
        }
        if (item.video && !hidden) PlayMark()
    }
}

@Composable
private fun CoverText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(16.dp),
    )
}

/** A still with this mark is a video; nothing plays until the reader opens it. */
@Composable
private fun PlayMark() {
    Box(
        modifier = Modifier.size(PlayMarkSize).background(Color.Black.copy(alpha = PLAY_MARK_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
    }
}

/**
 * The fullscreen viewer: one page per attachment of the stream, starting at [openId], swiped
 * sideways. Back or Close leaves it. Nothing shows when [openId] is not among [items], so a stale
 * or missing choice never opens some other file.
 */
@Composable
fun PulseViewer(
    items: List<PulseMediaUi>,
    openId: String?,
    slots: PulseMediaSlots,
    labels: PulseMediaLabels,
    revealed: Set<String>,
    onReveal: (String) -> Unit,
    onClose: () -> Unit,
) {
    val start = mediaIndexOf(items, openId)
    if (start < 0) return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            val pager = rememberPagerState(initialPage = start) { items.size }
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .pointerInput(onClose) {
                            var dragY = 0f
                            val thresholdPx = DismissDragThreshold.toPx()
                            detectVerticalDragGestures(
                                onDragStart = { dragY = 0f },
                                onVerticalDrag = { _, amount -> dragY += amount },
                                onDragEnd = { if (dragY > thresholdPx) onClose() },
                                onDragCancel = { dragY = 0f },
                            )
                        },
            ) {
                ViewerStrip(
                    position = viewerPosition(pager.currentPage, items.size),
                    details = items.getOrNull(pager.currentPage)?.details.orEmpty(),
                    close = labels.close,
                    onClose = onClose,
                )
                HorizontalPager(
                    state = pager,
                    key = { items[it].id },
                    modifier = Modifier.fillMaxSize().testTag(PULSE_VIEWER_TAG),
                ) { page ->
                    ViewerPage(items[page], page == pager.settledPage, slots, labels, revealed, onReveal)
                }
            }
        }
    }
}

@Composable
private fun ViewerStrip(
    position: String,
    details: String,
    close: String,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = position, style = MaterialTheme.typography.titleMedium)
        Text(
            text = details,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClose, modifier = Modifier.heightIn(min = TouchMinHeight)) {
            Text(close, color = Color.White)
        }
    }
}

@Composable
private fun ViewerPage(
    item: PulseMediaUi,
    active: Boolean,
    slots: PulseMediaSlots,
    labels: PulseMediaLabels,
    revealed: Set<String>,
    onReveal: (String) -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().semantics { contentDescription = describe(item, labels) },
        contentAlignment = Alignment.Center,
    ) {
        if (isHidden(item, revealed)) {
            TextButton(
                onClick = { onReveal(item.id) },
                modifier = Modifier.heightIn(min = TouchMinHeight),
            ) { Text(labels.covered, color = Color.White) }
        } else {
            slots.full(item, active, Modifier.fillMaxSize())
        }
    }
}
