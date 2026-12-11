package com.orbin.feature.board

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.allowsOnNetwork
import com.orbin.core.model.effectiveSharpPreviews
import com.orbin.core.model.isWideWindow
import com.orbin.core.model.shouldLoadSharpPreview
import com.orbin.core.model.shownOnCard
import com.orbin.core.model.showsVideoBadge
import com.orbin.core.reader.boardLabel
import com.orbin.media.image.MediaThumbnail
import com.orbin.media.share.sharePostImage
import com.orbin.uinext.components.BoardIcon
import com.orbin.uinext.components.FeedRow
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.components.NextPullToRefresh
import com.orbin.uinext.components.ReaderBoardPicker
import com.orbin.uinext.screens.ReaderRefreshFailure
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** A paged catalog keeps its frame and loaded rows through refresh failures. */
@Composable
@Suppress("UnusedParameter")
fun NextBoardScreen(
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenMedia: ((board: String) -> Unit)? = null,
    onOpenThreadMedia: ((provider: String, board: String, thread: Long, attachment: MediaAttachment) -> Unit)? =
        null,
    selectedThread: Long? = null,
    viewModel: BoardViewModel = hiltViewModel(),
    onDestination: ((NextDestination) -> Unit)? = null,
    onOpenBoard: ((provider: String, board: String, title: String) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    picker: BoardPickerViewModel = hiltViewModel(),
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(viewModel, lifecycle) {
        val observer =
            LifecycleEventObserver { _, _ ->
                viewModel.setCatalogVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
            }
        lifecycle.addObserver(observer)
        viewModel.setCatalogVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose {
            lifecycle.removeObserver(observer)
            viewModel.setCatalogVisible(false)
        }
    }
    val threads = viewModel.preparedCatalog.collectAsLazyPagingItems()
    val visitedThreadIds by viewModel.visitedThreadIds.collectAsStateWithLifecycle()
    val watchedUnread by viewModel.watchedUnread.collectAsStateWithLifecycle()
    val catalogSort by viewModel.catalogSort.collectAsStateWithLifecycle()
    val retainedRefreshFailure by viewModel.catalogRefreshFailure.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isMetered by viewModel.isMetered.collectAsStateWithLifecycle()
    val isDataSaver by viewModel.isDataSaver.collectAsStateWithLifecycle()
    val boardOptions by picker.options.collectAsStateWithLifecycle()
    val hiddenThreadIds by viewModel.hiddenThreadIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareScope = rememberCoroutineScope()
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    var query by rememberSaveable { mutableStateOf("") }
    var pickerVisible by rememberSaveable { mutableStateOf(false) }
    var showAboutPanel by rememberSaveable { mutableStateOf(false) }
    val board = boardLabel(viewModel.boardId)
    val snapshot = threads.itemSnapshotList
    val byThreadId = remember(snapshot) { snapshot.items.associate { it.thread.key.thread.value to it.thread } }
    val rows =
        remember(snapshot, visitedThreadIds, watchedUnread, board, threads.itemCount) {
            List(threads.itemCount) { index ->
                snapshot.getOrNull(index)?.let { prepared ->
                    val threadId = prepared.thread.key.thread.value
                    prepared.row.copy(read = threadId in visitedThreadIds, unread = watchedUnread[threadId] ?: 0)
                }
            }
        }
    val catalogThread: (String) -> com.orbin.core.model.CatalogThread? = { id ->
        id.substringAfterLast('/').toLongOrNull()?.let { byThreadId[it] }
    }
    val matching = remember(rows, query) { catalogMatchingIndices(rows, query) }
    val wide =
        with(density) {
            isWideWindow(
                windowSize.width
                    .toDp()
                    .value
                    .toInt(),
                windowSize.height
                    .toDp()
                    .value
                    .toInt(),
            )
        }
    val load = boardCatalogLoadState(threads.itemCount, threads.loadState.refresh)
    val failure = (load.failure ?: retainedRefreshFailure)?.catalogFailure()

    com.orbin.uisync.theme.ReaderTheme {
        com.orbin.uisync.components.SyncScaffold(
            title = "/$board/ — ${viewModel.title}",
            modifier = modifier,
            hideBarsOnScroll = settings.hideBarsOnScroll,
            toolbarQuickReturn = settings.androidReader.toolbarQuickReturn,
            expandedToolbar = settings.androidReader.expandedToolbar,
            showBottomNavLabels = settings.androidReader.showBottomNavLabels,
            selectedDestination =
                com.orbin.uisync.components.SyncDestination.BOARDS
                    .takeIf { onDestination != null },
            wideWindow = wide,
            onSelectDestination =
                onDestination?.let { navigate ->
                    { dest ->
                        val nextDest =
                            when (dest) {
                                com.orbin.uisync.components.SyncDestination.POSTS -> NextDestination.FEED
                                com.orbin.uisync.components.SyncDestination.BOARDS -> NextDestination.BOARDS
                                com.orbin.uisync.components.SyncDestination.SEARCH -> NextDestination.SEARCH
                                com.orbin.uisync.components.SyncDestination.SAVED -> NextDestination.SAVED
                                com.orbin.uisync.components.SyncDestination.SETTINGS -> NextDestination.SETTINGS
                            }
                        navigate(nextDest)
                    }
                },
            onBack = onBack,
            actions = {
                IconButton(onClick = { showAboutPanel = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "About board",
                    )
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding)) {
                NextPullToRefresh(isRefreshing = load.isRefreshing, onRefresh = threads::refresh) {
                    run {
                        val syncItems =
                            remember(matching, rows, byThreadId, hiddenThreadIds, settings) {
                                val list =
                                    matching.mapNotNull { sourceIdx ->
                                        val row = rows.getOrNull(sourceIdx) ?: return@mapNotNull null
                                        val rowThread = row.id.substringAfterLast('/').toLongOrNull()
                                        if (rowThread != null && rowThread in hiddenThreadIds) return@mapNotNull null
                                        val stats = rowThread?.let { byThreadId[it]?.stats }
                                        com.orbin.uisync.components.SyncFeedItem(
                                            id = row.id,
                                            boardCode = viewModel.boardId,
                                            siteLabel = viewModel.providerId,
                                            title = row.subject,
                                            excerpt = row.excerpt,
                                            authorLabel = row.poster,
                                            timeLabel = row.activity,
                                            replyCount = row.replies,
                                            fileCount = row.media,
                                            unreadCount = row.unread,
                                            isWatched = row.watched,
                                            isSaved = row.bookmarked,
                                            isRead = row.read,
                                            hasMedia = row.hasPreview,
                                            mediaAspectRatio =
                                                if (row.mediaAspectRatio > 0f) row.mediaAspectRatio else 4f / 3f,
                                            mediaLabel = row.mediaLabel,
                                            isSticky = stats?.isSticky == true,
                                            isClosed = stats?.isClosed == true,
                                            isArchived = stats?.isArchived == true,
                                        )
                                    }
                                kotlinx.collections.immutable
                                    .persistentListOf<com.orbin.uisync.components.SyncFeedItem>()
                                    .addingAll(list.filterAllowed(settings).distinctBy { it.id })
                            }
                        val attachmentFor: (com.orbin.uisync.components.SyncFeedItem) -> MediaAttachment? = { item ->
                            catalogThread(item.id)?.originalPost?.attachments?.shownOnCard()
                        }
                        com.orbin.uisync.components.SyncFeedCollection(
                            items = syncItems,
                            options =
                                com.orbin.uisync.components.FeedCardOptions(
                                    autoplay = settings.cardAutoplay.allowsOnNetwork(isMetered, isDataSaver),
                                    peek = settings.peekMediaOnLongPress,
                                    onScrolledPast =
                                        if (settings.markReadOnScroll) {
                                            { ids -> viewModel.markScrolledPastRead(ids.mapNotNull(catalogThread)) }
                                        } else {
                                            null
                                        },
                                    onShareImage = { id, image ->
                                        val thread = catalogThread(id)
                                        val subject = thread?.originalPost?.subject ?: "/${viewModel.boardId}/"
                                        val link =
                                            thread
                                                ?.originalPost
                                                ?.attachments
                                                ?.shownOnCard()
                                                .shareFallbackUrl()
                                        shareScope.launch {
                                            runCatching {
                                                sharePostImage(context, image.asAndroidBitmap(), subject, link)
                                            }.onFailure { if (it is CancellationException) throw it }
                                        }
                                    },
                                ),
                            peekSlot = { item, peekModifier ->
                                attachmentFor(item)?.let { attachment ->
                                    MediaThumbnail(
                                        attachment,
                                        fullResolution = true,
                                        contentScale = ContentScale.Fit,
                                        showPlayBadge = false,
                                        cornerRadius = 0.dp,
                                        modifier = peekModifier,
                                    )
                                }
                            },
                            boardIconSlot = { item, iconModifier ->
                                BoardIcon(
                                    siteId = viewModel.providerId,
                                    boardId = item.boardCode,
                                    title = viewModel.title,
                                    modifier = iconModifier,
                                    size = BOARD_ICON_SIZE,
                                )
                            },
                            // The same post swipe as Home (feature:home's toSyncPostSwipe); features can't share code.
                            swipe =
                                settings.swipeSettings.let { swipes ->
                                    val sequential = swipes.sequentialSet(com.orbin.core.model.SwipeTarget.POST)
                                    com.orbin.uisync.components.SyncPostSwipe.fromSettings(
                                        enabled = sequential.enabled,
                                        actionNames = sequential.actions.map { it.name },
                                        vibrate = sequential.vibrate,
                                        hideEnabled = swipes.swipeToHidePosts,
                                        stageAt = {
                                            com.orbin.core.model
                                                .sequentialStage(it, swipes.thresholds)
                                        },
                                        menuNames =
                                            swipes
                                                .longPressMenu(
                                                    com.orbin.core.model.SwipeTarget.POST,
                                                    com.orbin.core.model.SwipeLayout.SEQUENTIAL,
                                                ).map { it.name },
                                    )
                                },
                            style =
                                when (settings.syncViewMode) {
                                    com.orbin.core.model.SyncViewMode.CARDS ->
                                        com.orbin.uisync.components.SyncFeedStyle.CARDS
                                    com.orbin.core.model.SyncViewMode.FULL_HEIGHT_CARDS ->
                                        com.orbin.uisync.components.SyncFeedStyle.FULL_HEIGHT_CARDS
                                    com.orbin.core.model.SyncViewMode.SLIDES ->
                                        com.orbin.uisync.components.SyncFeedStyle.SLIDES
                                    com.orbin.core.model.SyncViewMode.COMPACT ->
                                        com.orbin.uisync.components.SyncFeedStyle.COMPACT
                                    com.orbin.core.model.SyncViewMode.SMALLER_CARDS ->
                                        com.orbin.uisync.components.SyncFeedStyle.SMALLER_CARDS
                                    com.orbin.core.model.SyncViewMode.LIST ->
                                        com.orbin.uisync.components.SyncFeedStyle.LIST
                                },
                            callbacks =
                                com.orbin.uisync.components.SyncFeedCallbacks(
                                    onOpenThread = { id ->
                                        val threadNum = id.substringAfterLast('/').toLongOrNull()
                                        if (threadNum != null) {
                                            val rowTitle = rows.firstOrNull { it?.id == id }?.subject.orEmpty()
                                            onOpenThread(viewModel.providerId, viewModel.boardId, threadNum, rowTitle)
                                        }
                                    },
                                    onOpenMedia = { id ->
                                        val thread = catalogThread(id)
                                        val attachment = thread?.originalPost?.attachments?.shownOnCard()
                                        if (thread != null && attachment != null && onOpenThreadMedia != null) {
                                            onOpenThreadMedia(
                                                viewModel.providerId,
                                                viewModel.boardId,
                                                thread.key.thread.value,
                                                attachment,
                                            )
                                        } else {
                                            onOpenMedia?.invoke(viewModel.boardId)
                                        }
                                    },
                                    onToggleWatch = { id ->
                                        catalogThread(id)?.let(viewModel::toggleThreadSubscription)
                                    },
                                    onToggleSave = { id -> catalogThread(id)?.let(viewModel::toggleSaved) },
                                    onShare = { id ->
                                        catalogThread(id)?.let { thread ->
                                            val subject = thread.originalPost.subject.orEmpty()
                                            val send =
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, subject)
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        listOfNotNull(
                                                            subject.ifBlank { null },
                                                            viewModel.shareUrl(thread),
                                                        ).joinToString("\n"),
                                                    )
                                                }
                                            context.startActivity(
                                                Intent
                                                    .createChooser(send, null)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    },
                                    onHide = { id ->
                                        id.substringAfterLast('/').toLongOrNull()?.let(viewModel::hideThread)
                                    },
                                ),
                            chrome = settings.currentFeedChrome(),
                            thumbnailSlot = { item, tileModifier ->
                                val threadNum = item.id.substringAfterLast('/').toLongOrNull()
                                val attachments =
                                    threadNum
                                        ?.let { num ->
                                            byThreadId[num]?.originalPost?.attachments
                                        }.orEmpty()
                                val attachment = attachments.shownOnCard()
                                if (attachment != null) {
                                    MediaThumbnail(
                                        attachment,
                                        fullResolution =
                                            shouldLoadSharpPreview(
                                                modeWantsSharp = true,
                                                setting = settings.effectiveSharpPreviews,
                                                isMetered = isMetered,
                                                isDataSaver = isDataSaver,
                                                mediaType = attachment.type,
                                                sizeBytes = attachment.sizeBytes,
                                            ),
                                        contentScale = ContentScale.Crop,
                                        // Only the card in view plays, muted, and only when autoplay allows it.
                                        playing =
                                            com.orbin.uisync.components.LocalInlinePlayingPost.current == item.id,
                                        badgeVideo = attachments.showsVideoBadge(),
                                        cornerRadius = 0.dp,
                                        modifier = tileModifier,
                                    )
                                }
                            },
                        )
                    }
                }
                if (failure != null &&
                    (load.content == BoardCatalogContent.CONTENT || load.content == BoardCatalogContent.EMPTY)
                ) {
                    ReaderRefreshFailure(
                        failure.readerCause,
                        threads::refresh,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        if (pickerVisible && onOpenBoard != null) {
            ReaderBoardPicker(
                boards = boardOptions,
                onSelect = { selected ->
                    pickerVisible = false
                    onOpenBoard(selected.providerId, selected.boardId, selected.title)
                },
                onDismiss = { pickerVisible = false },
                selectedProvider = viewModel.providerId,
                selectedBoard = viewModel.boardId,
            )
        }
        if (showAboutPanel) {
            BoardAboutSheet(
                boardCode = viewModel.boardId,
                title = viewModel.title,
                onDismiss = { showAboutPanel = false },
            )
        }
    }
}

/** Searches only the loaded catalog, retaining placeholders while the query is empty. */
internal fun catalogMatchingIndices(
    rows: List<FeedRow?>,
    query: String,
): List<Int> {
    val terms = query.trim().split(WHITESPACE_REGEX).filter(String::isNotBlank)
    return rows.indices.filter { index ->
        terms.isEmpty() ||
            rows[index]?.let { row ->
                terms.all { term -> "${row.subject} ${row.excerpt}".contains(term, ignoreCase = true) }
            } ==
            true
    }
}

/** The thread number encoded in a row's id, or null if the id is not one this screen made. */
private fun FeedRow.threadId(): Long? = id.substringAfterLast('/').toLongOrNull()

private val BOARD_ICON_SIZE = 28.dp
private val WHITESPACE_REGEX = Regex("\\s+")
