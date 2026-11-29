package com.orbin.feature.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.isWideWindow
import com.orbin.core.model.shouldLoadSharpPreview
import com.orbin.core.reader.boardLabel
import com.orbin.media.image.MediaThumbnail
import com.orbin.uinext.components.FeedRow
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.components.NextPullToRefresh
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.components.ReaderBoardPicker
import com.orbin.uinext.components.ReaderCatalogSearch
import com.orbin.uinext.components.ReaderNavigation
import com.orbin.uinext.components.ReaderScaffold
import com.orbin.uinext.screens.BoardScreen
import com.orbin.uinext.screens.BoardScreenActions
import com.orbin.uinext.screens.BoardScreenState
import com.orbin.uinext.screens.CatalogMode
import com.orbin.uinext.screens.ReaderCatalogSkeleton
import com.orbin.uinext.screens.ReaderEmptyState
import com.orbin.uinext.screens.ReaderErrorState
import com.orbin.uinext.screens.ReaderRefreshFailure
import com.orbin.uinext.screens.catalogSortTabs
import com.orbin.core.model.CatalogMode as StoredCatalogMode

/** A paged catalog keeps its frame and loaded rows through refresh failures. */
@Composable
fun NextBoardScreen(
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenMedia: ((board: String) -> Unit)? = null,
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
    val catalogItemKey = threads.itemKey { prepared -> prepared.row.id }
    val visitedThreadIds by viewModel.visitedThreadIds.collectAsStateWithLifecycle()
    val watchedUnread by viewModel.watchedUnread.collectAsStateWithLifecycle()
    val catalogSort by viewModel.catalogSort.collectAsStateWithLifecycle()
    val retainedRefreshFailure by viewModel.catalogRefreshFailure.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isMetered by viewModel.isMetered.collectAsStateWithLifecycle()
    val isDataSaver by viewModel.isDataSaver.collectAsStateWithLifecycle()
    val boardOptions by picker.options.collectAsStateWithLifecycle()
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val uriHandler = LocalUriHandler.current
    var query by rememberSaveable { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var pickerVisible by rememberSaveable { mutableStateOf(false) }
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
    val matching = remember(rows, query) { catalogMatchingIndices(rows, query) }
    val rowFor: (Int) -> FeedRow? = { index ->
        val sourceIndex = matching[index]
        // Accessing the Paging item triggers prefetch without rebuilding the presentation.
        if (sourceIndex in 0 until threads.itemCount) threads[sourceIndex]
        rows.getOrNull(sourceIndex)
    }
    val mode =
        when (settings.catalogMode) {
            StoredCatalogMode.LIST -> CatalogMode.LIST
            StoredCatalogMode.GRID -> CatalogMode.GRID
            StoredCatalogMode.CARD -> CatalogMode.CARD
        }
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
    val browserUrl = picker.boardWebUrl(viewModel.providerId, viewModel.boardId)

    NextTheme {
        ReaderScaffold(
            title = board,
            modifier = modifier,
            destination = NextDestination.BOARDS,
            onDestination = onDestination,
            onBack = onBack.takeIf { onDestination == null },
            drawAppBar = false,
        ) {
            Box(Modifier.fillMaxSize()) {
                NextPullToRefresh(isRefreshing = load.isRefreshing, onRefresh = threads::refresh) {
                    if (settings.usePlatformNativeUi) {
                        val syncItems =
                            remember(matching, rows, byThreadId) {
                                val list =
                                    matching.mapNotNull { sourceIdx ->
                                        val row = rows.getOrNull(sourceIdx) ?: return@mapNotNull null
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
                                        )
                                    }
                                kotlinx.collections.immutable
                                    .persistentListOf<com.orbin.uisync.components.SyncFeedItem>()
                                    .addingAll(list)
                            }
                        com.orbin.uisync.components.SyncFeedCollection(
                            items = syncItems,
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
                                    onOpenMedia = { _ -> onOpenMedia?.invoke(viewModel.boardId) },
                                    onToggleWatch = {},
                                    onToggleSave = {},
                                    onShare = {},
                                    onHide = {},
                                ),
                            thumbnailSlot = { item, tileModifier ->
                                val threadNum = item.id.substringAfterLast('/').toLongOrNull()
                                val attachment =
                                    threadNum?.let { num ->
                                        byThreadId[num]?.originalPost?.attachments?.firstOrNull()
                                    }
                                if (attachment != null) {
                                    MediaThumbnail(
                                        attachment.copy(isSpoiler = false),
                                        contentScale = ContentScale.Crop,
                                        cornerRadius = 0.dp,
                                        modifier = tileModifier,
                                    )
                                }
                            },
                        )
                        return@NextPullToRefresh
                    }
                    BoardScreen(
                        state =
                            BoardScreenState(
                                board = board,
                                description = viewModel.title,
                                itemCount = matching.size,
                                rowAt = rowFor,
                                rowKey = { index -> catalogItemKey(matching[index]) },
                                sortLabel = catalogSort.label,
                                sortTabs = catalogSortTabs(),
                                selectedSortId = catalogSort.name,
                                navigation = if (onBack != null) ReaderNavigation.BACK else ReaderNavigation.NONE,
                                mode = mode,
                                reloading = load.isRefreshing,
                                wideWindow = wide,
                                selectedRowId =
                                    selectedThread?.let {
                                        "${viewModel.providerId}/${viewModel.boardId}/$it"
                                    },
                            ),
                        actions =
                            BoardScreenActions(
                                onSort = viewModel::cycleCatalogSort,
                                onSelectSort = { id ->
                                    runCatching { CatalogSort.valueOf(id) }.getOrNull()?.let(viewModel::setCatalogSort)
                                },
                                onNavigation = onBack ?: {},
                                onPickBoard =
                                    onOpenBoard?.let {
                                        {
                                            picker.refresh()
                                            pickerVisible = true
                                        }
                                    },
                                onSearch = {
                                    searchVisible = !searchVisible
                                    if (!searchVisible) query = ""
                                },
                                onOpenBrowser = browserUrl?.let { url -> { uriHandler.openUri(url) } },
                                onOpenMedia = onOpenMedia?.let { open -> { open(viewModel.boardId) } },
                                onOpenRow = { row ->
                                    row.threadId()?.let { id ->
                                        onOpenThread(
                                            viewModel.providerId,
                                            viewModel.boardId,
                                            id,
                                            byThreadId[id]?.originalPost?.subject ?: "No.$id",
                                        )
                                    }
                                },
                                onModeChange = { selected ->
                                    viewModel.setCatalogMode(
                                        when (selected) {
                                            CatalogMode.LIST -> StoredCatalogMode.LIST
                                            CatalogMode.GRID -> StoredCatalogMode.GRID
                                            CatalogMode.CARD -> StoredCatalogMode.CARD
                                        },
                                    )
                                },
                                onReload = threads::refresh,
                            ),
                        headerContent =
                            if (searchVisible) {
                                {
                                    ReaderCatalogSearch(query, { query = it }, {
                                        query = ""
                                        searchVisible = false
                                    })
                                }
                            } else {
                                null
                            },
                        stateContent =
                            when (load.content) {
                                BoardCatalogContent.LOADING -> {
                                    { ReaderCatalogSkeleton(mode = mode, wideWindow = wide, showProgress = false) }
                                }
                                BoardCatalogContent.ERROR -> {
                                    { ReaderErrorState(failure!!.readerCause, threads::retry) }
                                }
                                BoardCatalogContent.EMPTY -> {
                                    {
                                        ReaderEmptyState(
                                            stringResource(R.string.next_board_empty),
                                            stringResource(R.string.board_empty_hint),
                                            threads::refresh,
                                        )
                                    }
                                }
                                BoardCatalogContent.CONTENT ->
                                    if (matching.isEmpty()) {
                                        {
                                            ReaderEmptyState(
                                                stringResource(R.string.board_no_matches),
                                                stringResource(R.string.board_no_matches_hint),
                                            )
                                        }
                                    } else {
                                        null
                                    }
                            },
                        thumbnail = { row, tileModifier ->
                            row.threadId()?.let { id ->
                                byThreadId[id]?.originalPost?.attachments?.firstOrNull()?.let { attachment ->
                                    MediaThumbnail(
                                        // The shared catalog slot owns spoiler reveal before composing media.
                                        attachment = attachment.copy(isSpoiler = false),
                                        fullResolution =
                                            shouldLoadSharpPreview(
                                                modeWantsSharp = mode.sharpensThumbnails,
                                                setting = settings.sharpPreviews,
                                                isMetered = isMetered,
                                                isDataSaver = isDataSaver,
                                                mediaType = attachment.type,
                                                sizeBytes = attachment.sizeBytes,
                                            ),
                                        contentScale = ContentScale.Crop,
                                        cornerRadius = 0.dp,
                                        modifier = tileModifier,
                                    )
                                }
                            }
                        },
                    )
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
    }
}

/** Searches only the loaded catalog, retaining placeholders while the query is empty. */
internal fun catalogMatchingIndices(
    rows: List<FeedRow?>,
    query: String,
): List<Int> {
    val terms = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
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
