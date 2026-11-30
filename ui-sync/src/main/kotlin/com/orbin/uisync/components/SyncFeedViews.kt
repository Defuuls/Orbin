@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.orbin.uisync.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    options: FeedCardOptions = FeedCardOptions(),
    /** The large picture shown while a card's media is held; peeking needs it and [FeedCardOptions.peek]. */
    peekSlot: (@Composable (item: SyncFeedItem, modifier: Modifier) -> Unit)? = null,
    /** The board's icon, drawn beside the header on Slides. */
    boardIconSlot: (@Composable (item: SyncFeedItem, modifier: Modifier) -> Unit)? = null,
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
) {
    when (style) {
        SyncFeedStyle.SLIDES -> {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                pageSpacing = 12.dp,
                modifier = Modifier.fillMaxSize(),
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
                columns = GridCells.Adaptive(minSize = 164.dp),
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
            LazyColumn(
                state = listState,
                contentPadding = contentPadding,
                verticalArrangement = if (isCardMode) Arrangement.spacedBy(10.dp) else Arrangement.Top,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.id }) { item ->
                    val rowContent: @Composable () -> Unit = {
                        when (style) {
                            SyncFeedStyle.CARDS ->
                                SyncFullCard(
                                    item = item,
                                    fullHeight = false,
                                    callbacks = cardCallbacks,
                                    thumbnailSlot = thumbnailSlot,
                                    onPeek = onPeek,
                                )

                            SyncFeedStyle.FULL_HEIGHT_CARDS ->
                                SyncFullCard(
                                    item = item,
                                    fullHeight = true,
                                    callbacks = cardCallbacks,
                                    thumbnailSlot = thumbnailSlot,
                                    onPeek = onPeek,
                                )

                            SyncFeedStyle.COMPACT ->
                                SyncCompactRow(
                                    item = item,
                                    dense = true,
                                    callbacks = cardCallbacks,
                                    thumbnailSlot = thumbnailSlot,
                                    onPeek = onPeek,
                                )

                            SyncFeedStyle.LIST ->
                                SyncCompactRow(
                                    item = item,
                                    dense = false,
                                    callbacks = cardCallbacks,
                                    thumbnailSlot = thumbnailSlot,
                                    onPeek = onPeek,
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
        }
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
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SyncCardHeader(item)
            val titleColor =
                if (item.isRead) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = titleColor,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
            if (item.hasMedia) {
                val ratio = if (fullHeight) item.mediaAspectRatio.coerceIn(0.6f, 2.2f) else 16f / 10f
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .aspectRatio(ratio)
                            .mediaGestures(
                                onTap = { callbacks.onOpenMedia(item.id) },
                                onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                            ),
                ) {
                    thumbnailSlot(item, Modifier.fillMaxSize())
                }
            } else if (item.excerpt.isNotBlank()) {
                Text(
                    text = item.excerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
            SyncCardActionBar(item, callbacks)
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
    Card(
        modifier =
            Modifier
                .fillMaxSize()
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SyncCardHeader(item, leading = boardIconSlot)
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            if (item.hasMedia) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .mediaGestures(
                                onTap = { callbacks.onOpenMedia(item.id) },
                                onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                            ),
                ) {
                    thumbnailSlot(item, Modifier.fillMaxSize())
                }
            } else {
                Text(
                    text = item.excerpt,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(16.dp),
                )
            }
            SyncCardActionBar(item, callbacks)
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
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { callbacks.onOpenThread(item.id) },
                    onLongClick = { callbacks.onLongPress(item.id) },
                ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column {
            if (item.hasMedia) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .mediaGestures(
                                onTap = { callbacks.onOpenMedia(item.id) },
                                onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                            ),
                ) {
                    thumbnailSlot(item, Modifier.fillMaxSize())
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
                    maxLines = 2,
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
            if (item.hasMedia) {
                Box(
                    modifier =
                        Modifier
                            .size(thumbSize)
                            .clip(RoundedCornerShape(10.dp))
                            .mediaGestures(
                                onTap = { callbacks.onOpenMedia(item.id) },
                                onPeek = onPeek?.let { peek -> { held -> peek(item, held) } },
                            ),
                ) {
                    thumbnailSlot(item, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(12.dp))
            }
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.replyCount} replies · ${item.fileCount} files",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.unreadCount > 0) {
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
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    }
}

@Composable
private fun SyncCardHeader(
    item: SyncFeedItem,
    leading: (@Composable (SyncFeedItem, Modifier) -> Unit)? = null,
) {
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
            text = "/${item.boardCode}/ · ${item.siteLabel} · ${item.timeLabel}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ThreadStatusIcons(item, Modifier.padding(horizontal = 6.dp))
        if (item.unreadCount > 0) {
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
            IconButton(onClick = { callbacks.onToggleSave(item.id) }) {
                Icon(
                    imageVector = if (item.isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "Save",
                    tint = saveTint,
                )
            }
            IconButton(onClick = { callbacks.onShare(item.id) }) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "Share",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
