@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.orbin.uisync.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import kotlinx.collections.immutable.ImmutableList

/** Presentation-only mirror of SyncViewMode (keeps :ui-sync decoupled from :core:model). */
enum class SyncFeedStyle {
    CARDS,
    FULL_HEIGHT_CARDS,
    SLIDES,
    COMPACT,
    SMALLER_CARDS,
    LIST,
}

private const val DEFAULT_MEDIA_ASPECT_RATIO = 4f / 3f

@Immutable
data class SyncFeedItem(
    val id: String,
    val boardCode: String,
    val siteLabel: String,
    val title: String,
    val excerpt: String,
    val authorLabel: String,
    val timeLabel: String,
    val replyCount: Int,
    val fileCount: Int,
    val unreadCount: Int = 0,
    val isWatched: Boolean = false,
    val isSaved: Boolean = false,
    val isRead: Boolean = false,
    val hasMedia: Boolean = false,
    val mediaAspectRatio: Float = DEFAULT_MEDIA_ASPECT_RATIO,
    val mediaLabel: String = "",
    val isSticky: Boolean = false,
    val isClosed: Boolean = false,
    val isArchived: Boolean = false,
)

@Immutable
data class SyncFeedCallbacks(
    val onOpenThread: (String) -> Unit,
    val onOpenMedia: (String) -> Unit,
    val onToggleWatch: (String) -> Unit,
    val onToggleSave: (String) -> Unit,
    val onShare: (String) -> Unit,
    val onHide: (String) -> Unit,
    /** Opens the post's long-press menu; [SyncFeedCollection] supplies it, hosts leave it. */
    val onLongPress: (String) -> Unit = {},
)

/**
 * Renders a feed/catalog in any of the 6 view modes, with the configured post swipes
 * and a slot for the host's Coil/Media3 thumbnail composable.
 */
@Composable
fun SyncFeedCollection(
    items: ImmutableList<SyncFeedItem>,
    style: SyncFeedStyle,
    callbacks: SyncFeedCallbacks,
    swipe: SyncPostSwipe = SyncPostSwipe.HideOnly,
    contentPadding: PaddingValues = PaddingValues(bottom = 96.dp),
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState(),
    pagerState: PagerState = rememberPagerState(pageCount = { items.size }),
    thumbnailSlot: @Composable (item: SyncFeedItem, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    chrome: SyncFeedChrome = SyncFeedChrome.Default,
    options: FeedCardOptions = FeedCardOptions(),
    /** The large picture shown while a card's media is held; peeking needs it and [FeedCardOptions.peek]. */
    peekSlot: (@Composable (item: SyncFeedItem, modifier: Modifier) -> Unit)? = null,
    /** The board's icon, drawn beside the header on Slides. */
    boardIconSlot: (@Composable (item: SyncFeedItem, modifier: Modifier) -> Unit)? = null,
) {
    CompositionLocalProvider(LocalSyncFeedChrome provides chrome) {
        SyncFeedCollectionBody(
            items = items,
            style = style,
            callbacks = callbacks,
            swipe = swipe,
            contentPadding = contentPadding,
            listState = listState,
            gridState = gridState,
            pagerState = pagerState,
            thumbnailSlot = thumbnailSlot,
            modifier = modifier,
            chrome = chrome,
            options = options,
            peekSlot = peekSlot,
            boardIconSlot = boardIconSlot,
        )
    }
}

@Composable
private fun SyncFeedCollectionBody(
    items: ImmutableList<SyncFeedItem>,
    style: SyncFeedStyle,
    callbacks: SyncFeedCallbacks,
    swipe: SyncPostSwipe,
    contentPadding: PaddingValues,
    listState: LazyListState,
    gridState: LazyGridState,
    pagerState: PagerState,
    thumbnailSlot: @Composable (item: SyncFeedItem, modifier: Modifier) -> Unit,
    modifier: Modifier,
    chrome: SyncFeedChrome,
    options: FeedCardOptions,
    peekSlot: (@Composable (item: SyncFeedItem, modifier: Modifier) -> Unit)?,
    boardIconSlot: (@Composable (item: SyncFeedItem, modifier: Modifier) -> Unit)?,
) {
    var menuFor by remember { mutableStateOf<String?>(null) }
    var captureFor by remember { mutableStateOf<String?>(null) }
    var peeking by remember { mutableStateOf<SyncFeedItem?>(null) }
    val cardCallbacks = callbacks.copy(onLongPress = { menuFor = it })
    val onPeek: ((SyncFeedItem, Boolean) -> Unit)? =
        if (options.peek && peekSlot != null) {
            { item, held -> peeking = if (held) item else null }
        } else {
            null
        }
    val shareImage = options.onShareImage
    val withMenu: @Composable (SyncFeedItem, @Composable () -> Unit) -> Unit = { item, card ->
        Box {
            CardCapture(
                capturing = captureFor == item.id,
                onCaptured = { image ->
                    captureFor = null
                    if (image != null) shareImage?.invoke(item.id, image)
                },
                content = card,
            )
            SyncPostMenu(
                expanded = menuFor == item.id,
                kinds = swipe.menu,
                onDismiss = { menuFor = null },
                onSelect = { kind ->
                    menuFor = null
                    callbacks.run(SyncSwipeOutcome.Run(kind), item.id)
                },
                onShareImage =
                    shareImage?.let {
                        {
                            menuFor = null
                            captureFor = item.id
                        }
                    },
            )
        }
    }
    FeedScrollEffects(items, style, options, listState, gridState, pagerState)
    val playing = rememberInlinePlayingPost(items, style, options.autoplay, listState, pagerState)
    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalInlinePlayingPost provides playing) {
            FeedLayout(
                items = items,
                style = style,
                callbacks = callbacks,
                cardCallbacks = cardCallbacks,
                swipe = swipe,
                contentPadding = contentPadding,
                listState = listState,
                gridState = gridState,
                pagerState = pagerState,
                thumbnailSlot = thumbnailSlot,
                onPeek = onPeek,
                boardIconSlot = boardIconSlot,
                withMenu = withMenu,
                modifier = modifier,
                chrome = chrome,
            )
        }
        val held = peeking
        if (held != null && peekSlot != null) MediaPeekOverlay(held, peekSlot)
    }
}

@Composable
@Suppress("LongParameterList")
private fun FeedLayout(
    items: ImmutableList<SyncFeedItem>,
    style: SyncFeedStyle,
    callbacks: SyncFeedCallbacks,
    cardCallbacks: SyncFeedCallbacks,
    swipe: SyncPostSwipe,
    contentPadding: PaddingValues,
    listState: LazyListState,
    gridState: LazyGridState,
    pagerState: PagerState,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    onPeek: ((SyncFeedItem, Boolean) -> Unit)?,
    boardIconSlot: (@Composable (SyncFeedItem, Modifier) -> Unit)?,
    withMenu: @Composable (SyncFeedItem, @Composable () -> Unit) -> Unit,
    modifier: Modifier,
    chrome: SyncFeedChrome,
) {
    when (style) {
        SyncFeedStyle.SLIDES -> {
            HorizontalPager(
                state = pagerState,
                contentPadding =
                    if (chrome.fullWidth) {
                        PaddingValues(vertical = 12.dp)
                    } else {
                        PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    },
                pageSpacing = if (chrome.fullWidth) 0.dp else 12.dp,
                modifier = modifier.fillMaxSize(),
            ) { page ->
                if (page in items.indices) {
                    val item = items[page]
                    withMenu(item) {
                        SyncSlideCard(
                            item = item,
                            callbacks = cardCallbacks,
                            thumbnailSlot = thumbnailSlot,
                            onPeek = onPeek,
                            boardIconSlot = boardIconSlot,
                        )
                    }
                }
            }
        }

        SyncFeedStyle.SMALLER_CARDS -> {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(chrome.columns.coerceAtLeast(1)),
                contentPadding =
                    PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 8.dp,
                        bottom = contentPadding.calculateBottomPadding(),
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.id }) { item ->
                    withMenu(item) {
                        SyncSmallCard(
                            item = item,
                            callbacks = cardCallbacks,
                            thumbnailSlot = thumbnailSlot,
                            onPeek = onPeek,
                        )
                    }
                }
            }
        }

        else -> {
            val isCardMode =
                style == SyncFeedStyle.CARDS || style == SyncFeedStyle.FULL_HEIGHT_CARDS
            val columns = chrome.columns.coerceAtLeast(1)
            if (columns > 1) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = contentPadding,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCardMode) 10.dp else 0.dp),
                    modifier = modifier.fillMaxSize(),
                ) {
                    items(items, key = { it.id }) { item ->
                        val rowContent: @Composable () -> Unit = {
                            SyncFeedRow(style, item, cardCallbacks, thumbnailSlot, onPeek)
                        }
                        withMenu(item) {
                            SyncPostSwipeRow(
                                swipe = swipe,
                                onOutcome = { outcome -> callbacks.run(outcome, item.id) },
                                content = rowContent,
                            )
                        }
                    }
                }
            } else {
                val baseSnapProvider =
                    remember(listState) {
                        SnapLayoutInfoProvider(
                            lazyListState = listState,
                            snapPosition = SnapPosition.Start,
                        )
                    }
                val snapProvider =
                    remember(baseSnapProvider, listState, chrome.flingSkipsCards) {
                        object : SnapLayoutInfoProvider {
                            override fun calculateApproachOffset(
                                velocity: Float,
                                decayOffset: Float,
                            ): Float =
                                if (chrome.flingSkipsCards) {
                                    baseSnapProvider.calculateApproachOffset(velocity, decayOffset)
                                } else {
                                    0f
                                }

                            override fun calculateSnapOffset(velocity: Float): Float {
                                val layoutInfo = listState.layoutInfo
                                val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
                                val firstItem = layoutInfo.visibleItemsInfo.firstOrNull()
                                if (firstItem != null && firstItem.size > viewportHeight) {
                                    val remainingBelow = firstItem.offset + firstItem.size - viewportHeight
                                    if (firstItem.offset < 0 && remainingBelow > 0) {
                                        return 0f
                                    }
                                }
                                return baseSnapProvider.calculateSnapOffset(velocity)
                            }
                        }
                    }
                val decaySpec = rememberSplineBasedDecay<Float>()
                val snapFling =
                    remember(snapProvider, decaySpec, chrome.reduceMotion) {
                        snapFlingBehavior(
                            snapLayoutInfoProvider = snapProvider,
                            decayAnimationSpec = decaySpec,
                            snapAnimationSpec =
                                if (chrome.reduceMotion) {
                                    tween(
                                        durationMillis = OrbinDesignTokens.REDUCED_MOTION_MS,
                                        easing = LinearEasing,
                                    )
                                } else {
                                    spring(stiffness = Spring.StiffnessMediumLow)
                                },
                        )
                    }
                val flingBehavior =
                    if (chrome.snapToCards && isCardMode) {
                        snapFling
                    } else {
                        ScrollableDefaults.flingBehavior()
                    }
                Box(modifier = modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        contentPadding = contentPadding,
                        flingBehavior = flingBehavior,
                        verticalArrangement = if (isCardMode) Arrangement.spacedBy(10.dp) else Arrangement.Top,
                        modifier = Modifier.fillMaxSize().feedScrollbar(listState, chrome.showScrollbar),
                    ) {
                        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                            if (chrome.showPageDividers && index % PAGE_DIVIDER_SIZE == 0) {
                                SyncPageDivider(page = index / PAGE_DIVIDER_SIZE + 1)
                            }
                            val rowContent: @Composable () -> Unit = {
                                when (style) {
                                    SyncFeedStyle.CARDS ->
                                        SyncFullCard(
                                            item = item,
                                            fullHeight = false,
                                            callbacks = cardCallbacks,
                                            thumbnailSlot = thumbnailSlot,
                                        )

                                    SyncFeedStyle.FULL_HEIGHT_CARDS ->
                                        SyncFullCard(
                                            item = item,
                                            fullHeight = true,
                                            callbacks = cardCallbacks,
                                            thumbnailSlot = thumbnailSlot,
                                        )

                                    SyncFeedStyle.COMPACT ->
                                        SyncCompactRow(
                                            item = item,
                                            dense = true,
                                            callbacks = cardCallbacks,
                                            thumbnailSlot = thumbnailSlot,
                                        )

                                    SyncFeedStyle.LIST ->
                                        SyncCompactRow(
                                            item = item,
                                            dense = false,
                                            callbacks = cardCallbacks,
                                            thumbnailSlot = thumbnailSlot,
                                        )

                                    SyncFeedStyle.SLIDES, SyncFeedStyle.SMALLER_CARDS -> Unit
                                }
                            }

                            withMenu(item) {
                                SyncPostSwipeRow(
                                    swipe = swipe,
                                    onOutcome = { outcome -> callbacks.run(outcome, item.id) },
                                    content = rowContent,
                                )
                            }
                        }
                    }
                    if (isCardMode && items.isNotEmpty()) {
                        val currentIndex by remember(items.size) {
                            derivedStateOf {
                                listState.firstVisibleItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                            }
                        }
                        PositionIndicatorRail(
                            current = currentIndex + 1,
                            total = items.size,
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 12.dp, end = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PositionIndicatorRail(
    current: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(OrbinDesignTokens.PILL_CORNER.dp)
    Row(
        modifier =
            modifier
                .clip(pillShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, pillShape)
                .border(OrbinDesignTokens.HAIRLINE.dp, MaterialTheme.colorScheme.primary, pillShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 3.dp, height = 12.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
        )
        Text(
            text = "$current / $total",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

private const val PAGE_DIVIDER_SIZE = 15

@Composable
private fun SyncPageDivider(page: Int) {
    Text(
        text = "Page $page",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun SyncFeedRow(
    style: SyncFeedStyle,
    item: SyncFeedItem,
    callbacks: SyncFeedCallbacks,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    onPeek: ((SyncFeedItem, Boolean) -> Unit)? = null,
) {
    when (style) {
        SyncFeedStyle.CARDS ->
            SyncFullCard(item, fullHeight = false, callbacks, thumbnailSlot, onPeek = onPeek)
        SyncFeedStyle.FULL_HEIGHT_CARDS ->
            SyncFullCard(item, fullHeight = true, callbacks, thumbnailSlot, onPeek = onPeek)
        SyncFeedStyle.COMPACT ->
            SyncCompactRow(item, dense = true, callbacks, thumbnailSlot, onPeek = onPeek)
        SyncFeedStyle.LIST ->
            SyncCompactRow(item, dense = false, callbacks, thumbnailSlot, onPeek = onPeek)
        SyncFeedStyle.SLIDES, SyncFeedStyle.SMALLER_CARDS ->
            SyncSmallCard(item, callbacks, thumbnailSlot)
    }
}

/** Runs what a finished post swipe chose, through the same callbacks as the row's buttons. */
internal fun SyncFeedCallbacks.run(
    outcome: SyncSwipeOutcome,
    id: String,
) {
    when (outcome) {
        is SyncSwipeOutcome.Run ->
            when (outcome.kind) {
                SyncSwipeKind.WATCH -> onToggleWatch(id)
                SyncSwipeKind.SAVE -> onToggleSave(id)
                SyncSwipeKind.HIDE -> onHide(id)
                SyncSwipeKind.SHARE -> onShare(id)
                SyncSwipeKind.OPEN_MEDIA -> onOpenMedia(id)
            }
        SyncSwipeOutcome.Hide -> onHide(id)
        SyncSwipeOutcome.None -> Unit
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SyncFullCard(
    item: SyncFeedItem,
    fullHeight: Boolean,
    callbacks: SyncFeedCallbacks,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    onPeek: ((SyncFeedItem, Boolean) -> Unit)? = null,
) {
    val chrome = LocalSyncFeedChrome.current
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (chrome.fullWidth) 0.dp else 12.dp)
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
        shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = OrbinDesignTokens.ELEVATION.dp),
        border = BorderStroke(OrbinDesignTokens.HAIRLINE.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SyncCardHeader(item)
            val mediaBlock: @Composable () -> Unit = {
                if (item.hasMedia) {
                    val ratio = if (fullHeight) item.mediaAspectRatio.coerceIn(0.6f, 2.2f) else 16f / 10f
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .aspectRatio(ratio)
                                .then(if (chrome.dimViewedImages && item.isRead) Modifier.alpha(0.45f) else Modifier)
                                .mediaGestures(
                                    onTap = { callbacks.onOpenMedia(item.id) },
                                    onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                                ),
                    ) {
                        ChromeThumbnail(item, Modifier.fillMaxSize(), thumbnailSlot)
                        SyncTypeBadge(item)
                    }
                }
            }
            if (chrome.imageAboveTitle) mediaBlock()
            SyncSelectableTitle(item, maxLines = if (chrome.singleLineTitles) 1 else 3)
            if (!chrome.imageAboveTitle) mediaBlock()
            if (!item.hasMedia && item.excerpt.isNotBlank()) {
                SyncExcerpt(item)
            }
            if (chrome.showActionRow) {
                SyncCardActionBar(item, callbacks)
            }
        }
    }
}

@Composable
private fun SyncSlideCard(
    item: SyncFeedItem,
    callbacks: SyncFeedCallbacks,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    onPeek: ((SyncFeedItem, Boolean) -> Unit)? = null,
    boardIconSlot: (@Composable (SyncFeedItem, Modifier) -> Unit)? = null,
) {
    val chrome = LocalSyncFeedChrome.current
    Card(
        modifier =
            Modifier
                .fillMaxSize()
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
        shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = OrbinDesignTokens.ELEVATION.dp),
        border = BorderStroke(OrbinDesignTokens.HAIRLINE.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SyncCardHeader(item, leading = boardIconSlot)
            if (!chrome.imageAboveTitle) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = if (chrome.singleLineTitles) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (item.hasMedia) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = if (chrome.fullWidth) 0.dp else 12.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .then(if (chrome.dimViewedImages && item.isRead) Modifier.alpha(0.45f) else Modifier)
                            .mediaGestures(
                                onTap = { callbacks.onOpenMedia(item.id) },
                                onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                            ),
                ) {
                    ChromeThumbnail(item, Modifier.fillMaxSize(), thumbnailSlot)
                    SyncTypeBadge(item)
                }
            } else {
                Text(
                    text = item.excerpt,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(16.dp)
                            .then(
                                if (chrome.textPreviewBorder) {
                                    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                } else {
                                    Modifier
                                },
                            ),
                )
            }
            if (chrome.imageAboveTitle) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = if (chrome.singleLineTitles) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (chrome.showActionRow) {
                SyncCardActionBar(item, callbacks)
            }
        }
    }
}

@Composable
private fun SyncSmallCard(
    item: SyncFeedItem,
    callbacks: SyncFeedCallbacks,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    onPeek: ((SyncFeedItem, Boolean) -> Unit)? = null,
) {
    val chrome = LocalSyncFeedChrome.current
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
        shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = OrbinDesignTokens.ELEVATION.dp),
        border = BorderStroke(OrbinDesignTokens.HAIRLINE.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            if (item.hasMedia) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .then(if (chrome.dimViewedImages && item.isRead) Modifier.alpha(0.45f) else Modifier)
                            .mediaGestures(
                                onTap = { callbacks.onOpenMedia(item.id) },
                                onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                            ),
                ) {
                    ChromeThumbnail(item, Modifier.fillMaxSize(), thumbnailSlot)
                    SyncTypeBadge(item)
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "/${item.boardCode}/",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    ThreadStatusIcons(item)
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = if (chrome.singleLineTitles) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${item.replyCount}R · ${item.fileCount}F",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SyncCompactRow(
    item: SyncFeedItem,
    dense: Boolean,
    callbacks: SyncFeedCallbacks,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    onPeek: ((SyncFeedItem, Boolean) -> Unit)? = null,
) {
    val chrome = LocalSyncFeedChrome.current
    val thumbSize = if (dense) 56.dp else 72.dp
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (dense) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val thumb: @Composable () -> Unit = {
                if (item.hasMedia) {
                    Box(
                        modifier =
                            Modifier
                                .size(thumbSize)
                                .clip(RoundedCornerShape(10.dp))
                                .then(if (chrome.dimViewedImages && item.isRead) Modifier.alpha(0.45f) else Modifier)
                                .mediaGestures(
                                    onTap = { callbacks.onOpenMedia(item.id) },
                                    onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                                ),
                    ) {
                        ChromeThumbnail(item, Modifier.fillMaxSize(), thumbnailSlot)
                        SyncTypeBadge(item)
                    }
                    if (!chrome.thumbnailAlignRight) Spacer(Modifier.width(12.dp))
                }
            }
            if (!chrome.thumbnailAlignRight) thumb()
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "/${item.boardCode}/ · ${item.timeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ThreadStatusIcons(item, Modifier.padding(start = 6.dp))
                }
                val rowTitleColor =
                    if (item.isRead) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = rowTitleColor,
                    maxLines = if (chrome.singleLineTitles) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.replyCount} replies · ${item.fileCount} files",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (chrome.showNewReplyCount && item.unreadCount > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "+${item.unreadCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (chrome.thumbnailAlignRight) {
                if (item.hasMedia) Spacer(Modifier.width(12.dp))
                thumb()
            }
        }
        HorizontalDivider(
            thickness = if (chrome.thickDivider) 3.dp else 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun SyncCardHeader(
    item: SyncFeedItem,
    leading: (@Composable (SyncFeedItem, Modifier) -> Unit)? = null,
) {
    val chrome = LocalSyncFeedChrome.current
    val meta =
        buildString {
            append("/${item.boardCode}/")
            if (chrome.showAuthor && item.authorLabel.isNotBlank()) {
                append(" · ")
                append(item.authorLabel)
            }
            append(" · ")
            append(item.siteLabel)
            append(" · ")
            append(item.timeLabel)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading(item, Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = meta,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ThreadStatusIcons(item, Modifier.padding(horizontal = 6.dp))
        if (chrome.showNewReplyCount && item.unreadCount > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    text = "${item.unreadCount} new",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun SyncCardActionBar(
    item: SyncFeedItem,
    callbacks: SyncFeedCallbacks,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${item.replyCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = Icons.Outlined.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${item.fileCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val watchTint =
                if (item.isWatched) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            val saveTint =
                if (item.isSaved) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            IconButton(onClick = { callbacks.onToggleWatch(item.id) }) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = "Watch",
                    tint = watchTint,
                )
            }
            val chrome = LocalSyncFeedChrome.current
            if (chrome.showSaveButton) {
                IconButton(onClick = { callbacks.onToggleSave(item.id) }) {
                    Icon(
                        imageVector = if (item.isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save",
                        tint = saveTint,
                    )
                }
            }
            if (chrome.showShareButton) {
                IconButton(onClick = { callbacks.onShare(item.id) }) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (chrome.showHideButton) {
                IconButton(onClick = { callbacks.onHide(item.id) }) {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = "Hide",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncSelectableTitle(
    item: SyncFeedItem,
    maxLines: Int,
) {
    val chrome = LocalSyncFeedChrome.current
    val titleColor =
        if (item.isRead) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val text: @Composable () -> Unit = {
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = titleColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        )
    }
    if (chrome.longPressSelectsText) SelectionContainer(content = text) else text()
}

@Composable
private fun SyncExcerpt(item: SyncFeedItem) {
    val chrome = LocalSyncFeedChrome.current
    val border =
        if (chrome.textPreviewBorder) {
            Modifier.border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
            )
        } else {
            Modifier
        }
    val text: @Composable () -> Unit = {
        Text(
            text = item.excerpt,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp).then(border),
        )
    }
    if (chrome.longPressSelectsText) SelectionContainer(content = text) else text()
}

@Composable
private fun BoxScope.SyncTypeBadge(item: SyncFeedItem) {
    val chrome = LocalSyncFeedChrome.current
    if (!chrome.typeIndicators || item.mediaLabel.isBlank()) return
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
        modifier =
            Modifier
                .padding(6.dp)
                .align(Alignment.TopEnd),
    ) {
        Text(
            text = item.mediaLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun Modifier.feedScrollbar(
    state: LazyListState,
    enabled: Boolean,
): Modifier {
    if (!enabled) return this
    return this.drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val total = info.totalItemsCount
        if (total == 0) return@drawWithContent
        val visibleRatio = info.visibleItemsInfo.size.toFloat() / total.toFloat()
        val first = state.firstVisibleItemIndex
        val fraction = first.toFloat() / total.toFloat()
        val handle = size.height * visibleRatio.coerceIn(SCROLLBAR_MIN_FRACTION, 1f)
        val top = (size.height - handle) * fraction
        drawRect(
            color =
                androidx.compose.ui.graphics.Color.Black
                    .copy(alpha = SCROLLBAR_ALPHA),
            topLeft =
                androidx.compose.ui.geometry
                    .Offset(size.width - 6.dp.toPx(), top),
            size =
                androidx.compose.ui.geometry
                    .Size(3.dp.toPx(), handle),
        )
    }
}

@Composable
private fun ChromeThumbnail(
    item: SyncFeedItem,
    modifier: Modifier,
    thumbnailSlot: @Composable (item: SyncFeedItem, modifier: Modifier) -> Unit,
) {
    val animate = LocalSyncFeedChrome.current.animateImageTransitions
    if (!animate) {
        thumbnailSlot(item, modifier)
        return
    }
    var shown by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { shown = true }
    val alpha by animateFloatAsState(targetValue = if (shown) 1f else 0f, label = "thumbFade")
    Box(modifier.graphicsLayer { this.alpha = alpha }) {
        thumbnailSlot(item, Modifier.fillMaxSize())
    }
}

private const val SCROLLBAR_MIN_FRACTION = 0.08f
private const val SCROLLBAR_ALPHA = 0.35f
