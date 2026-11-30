package com.orbin.uisync.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.coroutines.cancellation.CancellationException

/**
 * The feed's optional card behaviours, all off by default so a host opts into each one.
 *
 * [onScrolledPast] gets the ids of unread posts the reader scrolled past (mark read on scroll).
 * [onShareImage] adds "Share as image" to the long-press menu and gets the card as a picture.
 */
@Immutable
data class FeedCardOptions(
    /** The card in view (Cards, Full-height cards and Slides) is offered [LocalInlinePlayingPost]. */
    val autoplay: Boolean = false,
    /** Holding a card's picture shows the host's peek slot until the finger lifts. */
    val peek: Boolean = false,
    val onScrolledPast: ((List<String>) -> Unit)? = null,
    val onShareImage: ((id: String, image: ImageBitmap) -> Unit)? = null,
)

/**
 * The id of the one post whose card may play its media, muted, in place; null for none.
 * A host's thumbnail slot compares it with the item it draws.
 */
val LocalInlinePlayingPost = compositionLocalOf<String?> { null }

/** A laid-out row, in viewport pixels, for choosing which card plays. */
data class VisibleFeedRow(
    val id: String,
    val hasMedia: Boolean,
    val top: Int,
    val bottom: Int,
)

/** How much of a card has to be on screen before its media plays. */
const val INLINE_PLAY_MIN_SHOWN = 0.6f

/** The first row with media that is at least [INLINE_PLAY_MIN_SHOWN] on screen, or null. */
fun pickInlinePlayingPost(
    rows: List<VisibleFeedRow>,
    viewportTop: Int,
    viewportBottom: Int,
): String? =
    rows
        .firstOrNull { row ->
            val height = row.bottom - row.top
            val shown = minOf(row.bottom, viewportBottom) - maxOf(row.top, viewportTop)
            row.hasMedia && height > 0 && shown.toFloat() / height >= INLINE_PLAY_MIN_SHOWN
        }?.id

/**
 * The unread posts before [firstVisibleIndex], which have scrolled off the top, leaving out
 * any already [reported] so each post is marked once.
 */
fun scrolledPastUnread(
    items: List<SyncFeedItem>,
    firstVisibleIndex: Int,
    reported: Set<String>,
): List<String> =
    items
        .take(firstVisibleIndex.coerceIn(0, items.size))
        .filter { !it.isRead && it.id !in reported }
        .map { it.id }

/**
 * Taps open the media; with [onPeek], holding it calls `onPeek(true)` and lifting the finger,
 * or the press being taken over by a scroll, calls `onPeek(false)`.
 */
@Composable
internal fun Modifier.mediaGestures(
    onTap: () -> Unit,
    onPeek: ((Boolean) -> Unit)?,
): Modifier {
    if (onPeek == null) return clickable(onClick = onTap)
    val tap by rememberUpdatedState(onTap)
    val peek by rememberUpdatedState(onPeek)
    return semantics {
        onClick(label = "Open media") {
            tap()
            true
        }
    }.pointerInput(Unit) {
        detectTapGestures(
            onTap = { tap() },
            onLongPress = { peek(true) },
            onPress = {
                tryAwaitRelease()
                peek(false)
            },
        )
    }
}

/** Reports unread posts the reader scrolls past, when [FeedCardOptions.onScrolledPast] is set. */
@Composable
internal fun FeedScrollEffects(
    items: List<SyncFeedItem>,
    style: SyncFeedStyle,
    options: FeedCardOptions,
    listState: LazyListState,
    gridState: LazyGridState,
    pagerState: PagerState,
) {
    val report = options.onScrolledPast ?: return
    val currentItems by rememberUpdatedState(items)
    val currentReport by rememberUpdatedState(report)
    LaunchedEffect(style, listState, gridState, pagerState) {
        val reported = mutableSetOf<String>()
        snapshotFlow {
            when (style) {
                SyncFeedStyle.SLIDES -> pagerState.currentPage
                SyncFeedStyle.SMALLER_CARDS -> gridState.firstVisibleItemIndex
                else -> listState.firstVisibleItemIndex
            }
        }.distinctUntilChanged().collect { first ->
            val past = scrolledPastUnread(currentItems, first, reported)
            if (past.isNotEmpty()) {
                reported += past
                currentReport(past)
            }
        }
    }
}

/** The post whose card plays in place: only with [autoplay], and only in the single-column card views. */
@Composable
internal fun rememberInlinePlayingPost(
    items: List<SyncFeedItem>,
    style: SyncFeedStyle,
    autoplay: Boolean,
    listState: LazyListState,
    pagerState: PagerState,
): String? {
    val currentItems by rememberUpdatedState(items)
    val playing by remember(style, autoplay, listState, pagerState) {
        derivedStateOf {
            if (!autoplay) return@derivedStateOf null
            when (style) {
                SyncFeedStyle.CARDS, SyncFeedStyle.FULL_HEIGHT_CARDS -> {
                    val info = listState.layoutInfo
                    val byId = currentItems.associateBy { it.id }
                    pickInlinePlayingPost(
                        info.visibleItemsInfo.mapNotNull { row ->
                            (row.key as? String)?.let { id ->
                                VisibleFeedRow(id, byId[id]?.hasMedia == true, row.offset, row.offset + row.size)
                            }
                        },
                        info.viewportStartOffset,
                        info.viewportEndOffset,
                    )
                }
                SyncFeedStyle.SLIDES -> currentItems.getOrNull(pagerState.currentPage)?.takeIf { it.hasMedia }?.id
                else -> null
            }
        }
    }
    return playing
}

/** The held picture, large, over the feed. It takes no input: lifting the finger closes it. */
@Composable
internal fun MediaPeekOverlay(
    item: SyncFeedItem,
    peekSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = PEEK_SCRIM_ALPHA))
                .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(item.mediaAspectRatio.coerceIn(PEEK_MIN_RATIO, PEEK_MAX_RATIO)),
            ) {
                peekSlot(item, Modifier.fillMaxSize())
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** Small marks for a sticky, closed or archived thread; nothing for an ordinary one. */
@Composable
internal fun ThreadStatusIcons(
    item: SyncFeedItem,
    modifier: Modifier = Modifier,
) {
    if (!item.isSticky && !item.isClosed && !item.isArchived) return
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val tint = MaterialTheme.colorScheme.primary
        if (item.isSticky) {
            Icon(Icons.Outlined.PushPin, contentDescription = "Sticky", tint = tint, modifier = Modifier.size(14.dp))
        }
        if (item.isClosed) {
            Icon(Icons.Outlined.Lock, contentDescription = "Closed", tint = tint, modifier = Modifier.size(14.dp))
        }
        if (item.isArchived) {
            Icon(Icons.Outlined.Archive, contentDescription = "Archived", tint = tint, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Draws [content] as usual; while [capturing], it also records what it drew and, a frame later,
 * hands that picture to [onCaptured] (share as image).
 */
@Composable
internal fun CardCapture(
    capturing: Boolean,
    onCaptured: (ImageBitmap?) -> Unit,
    content: @Composable () -> Unit,
) {
    // Same tree either way, so starting a capture does not rebuild the card.
    val layer = if (capturing) rememberGraphicsLayer() else null
    val captured by rememberUpdatedState(onCaptured)
    Box(
        modifier =
            if (layer == null) {
                Modifier
            } else {
                Modifier.drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
            },
    ) { content() }
    if (layer != null) {
        LaunchedEffect(layer) {
            // Two frames: one to lay the card out with the recorder in place, one to draw into it.
            withFrameNanos { }
            withFrameNanos { }
            captured(
                runCatching { layer.toImageBitmap() }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull(),
            )
        }
    }
}

private const val PEEK_SCRIM_ALPHA = 0.88f
private const val PEEK_MIN_RATIO = 0.5f
private const val PEEK_MAX_RATIO = 2.5f
