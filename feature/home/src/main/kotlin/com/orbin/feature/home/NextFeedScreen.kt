package com.orbin.feature.home

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.FeedSort
import com.orbin.core.model.HomeFeedMode
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.activityMillis
import com.orbin.core.model.comparator
import com.orbin.core.model.isWideWindow
import com.orbin.core.model.shouldLoadSharpPreview
import com.orbin.core.reader.boardLabel
import com.orbin.core.reader.threadRowId
import com.orbin.core.ui.date.formatRelativeTime
import com.orbin.media.image.MediaThumbnail
import com.orbin.uinext.components.FeedRow
import com.orbin.uinext.components.NextPullToRefresh
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.components.sourceLabel
import com.orbin.uinext.screens.CatalogMode
import com.orbin.uinext.screens.FeedScreen
import com.orbin.uinext.screens.FeedScreenActions
import com.orbin.uinext.screens.FeedScreenState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.orbin.core.model.CatalogMode as StoredCatalogMode

private const val RELATIVE_TIME_TICK_MS = 60_000L

@Composable
fun NextFeedScreen(
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    showRail: Boolean = true,
    onChromeVisibleChange: (Boolean) -> Unit = {},
    onCompactTitleVisibleChange: (Boolean) -> Unit = {},
    onOpenBoards: (() -> Unit)? = null,
    onOpenDownloads: (() -> Unit)? = null,
    headerContent: @Composable () -> Unit = {},
    viewModel: SubscribedFeedViewModel = hiltViewModel(),
    providerFilter: String? = null,
    favoritesOnly: Boolean = false,
    onOpenSearch: (() -> Unit)? = null,
    onOpenSaved: (() -> Unit)? = null,
    onOpenWatched: (() -> Unit)? = null,
    onOpenLibrary: (() -> Unit)? = onOpenWatched,
    watchedBadge: Int = 0,
    sourceLabels: List<String> = emptyList(),
    selectedSource: Int = 0,
    onSelectSource: (Int) -> Unit = {},
    onOpenBoard: ((provider: String, board: String, title: String) -> Unit)? = null,
    onOpenThreadVideos: (provider: String, board: String, thread: Long, title: String) -> Unit = onOpenThread,
    onOpenMedia: (
        (
            provider: String,
            board: String,
            thread: Long,
            attachment: MediaAttachment,
        ) -> Unit
    )? = null,
    downloadBadge: Int? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val mode by viewModel.feedMode.collectAsStateWithLifecycle()
    LaunchedEffect(providerFilter) { viewModel.setProviderFilter(providerFilter) }
    LaunchedEffect(favoritesOnly) { viewModel.setFavoritesOnly(favoritesOnly) }
    val actionsViewModel: FeedActionsViewModel = hiltViewModel()
    val activeDownloads =
        if (downloadBadge != null) {
            downloadBadge
        } else {
            val badgeModel: FeedDownloadBadgeViewModel = hiltViewModel()
            val count by badgeModel.activeCount.collectAsStateWithLifecycle()
            count
        }
    val bookmarks by actionsViewModel.bookmarks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val visited by viewModel.visitedThreadKeys.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isMetered by viewModel.isMetered.collectAsStateWithLifecycle()
    val isDataSaver by viewModel.isDataSaver.collectAsStateWithLifecycle()
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val wideWindow =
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
    // Home now draws bounded catalog thumbnails. Only the dedicated media viewer owns a
    // player; a retained feed model must not keep the former inline preview prefetch alive.
    DisposableEffect(viewModel) {
        viewModel.clearFeedImagePrefetch()
        viewModel.clearFeedVideoPrefetch()
        onDispose {
            viewModel.clearFeedImagePrefetch()
            viewModel.clearFeedVideoPrefetch()
        }
    }
    var localQuery by rememberSaveable { mutableStateOf("") }
    val presentationScope =
        FeedPresentationScope(
            mode,
            providerFilter,
            localQuery,
            settings.nsfwContentHidden,
            settings.coverViolentMedia,
            settings.coverNsfwMedia,
            favoritesOnly,
            settings.hiddenThreadPatterns,
            settings.showStickyThreads,
        )
    val state =
        (uiState as? SubscribedFeedUiState.Success)?.takeIf {
            it.mode == mode &&
                it.providerFilter == providerFilter &&
                it.favoritesOnly == favoritesOnly &&
                it.hideNsfwBoards == settings.nsfwContentHidden &&
                it.coverViolentMedia == settings.coverViolentMedia &&
                it.coverNsfwMedia == settings.coverNsfwMedia
        }
    var mapped by remember { mutableStateOf<MappedFeed?>(null) }
    LaunchedEffect(state?.boards, visited, presentationScope) {
        val current = state ?: return@LaunchedEffect
        val entries =
            withContext(Dispatchers.Default) {
                feedEntries(
                    current.boards.map { board ->
                        val filters =
                            com.orbin.core.model.UserContentFilters(
                                threadPatterns = settings.hiddenThreadPatterns,
                            )
                        board.copy(
                            threads =
                                board.threads
                                    .filter { thread ->
                                        (settings.showStickyThreads || !thread.stats.isSticky) &&
                                            (settings.hiddenThreadPatterns.isEmpty() || !filters.hidesThread(thread))
                                    }.toImmutableList(),
                        )
                    },
                    visited,
                    System.currentTimeMillis(),
                    localQuery,
                    FeedSort.ACTIVITY,
                    videosOnly = false,
                )
            }
        mapped = MappedFeed(presentationScope, current.boards, entries)
    }
    // Retain rows through incremental mapping, while immediately excluding another tab/source
    // and threads removed by a newly applied visibility policy.
    val eligibleKeys =
        remember(state?.boards) {
            state
                ?.boards
                .orEmpty()
                .flatMap { it.threads }
                .mapTo(mutableSetOf()) { it.key }
        }
    val entries =
        mapped
            ?.takeIf { it.scope == presentationScope }
            ?.entries
            .orEmpty()
            .filter { it.key in eligibleKeys }
    val mappingCurrent = state != null && mapped?.scope == presentationScope && mapped?.boards === state.boards
    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(RELATIVE_TIME_TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val byId = remember(entries) { entries.associateBy { it.row.id } }
    val bookmarksByKey = remember(bookmarks) { bookmarks.associateBy { it.key } }
    val rows =
        remember(entries, bookmarksByKey) {
            entries.map { entry ->
                val bookmark = bookmarksByKey[entry.key]
                entry.row.copy(bookmarked = bookmark != null, watched = bookmark?.isWatched == true)
            }
        }
    val failedBoardCount = state?.boards?.count { it.failed } ?: 0
    val baseSubtitle = feedSubtitle(entries.size, state?.boards?.size ?: 0)
    val statusSubtitle =
        when {
            failedBoardCount > 0 -> "$baseSubtitle · ${pluralStringResource(
                R.plurals.next_feed_failed_boards,
                failedBoardCount,
                failedBoardCount,
            )}"
            state?.stale == true -> stringResource(R.string.next_feed_stale_status, baseSubtitle)
            else -> null
        }
    val loading =
        when {
            uiState is SubscribedFeedUiState.Error -> false
            state == null -> true
            entries.isEmpty() -> !mappingCurrent || state.isLoadingMore
            else -> false
        }
    val emptyError = state?.errorMessage?.takeIf { mappingCurrent && entries.isEmpty() && !state.isLoadingMore }
    NextTheme {
        NextPullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = modifier.fillMaxSize(),
        ) {
            if (settings.usePlatformNativeUi) {
                val hiddenKeys by viewModel.sessionHiddenKeys.collectAsStateWithLifecycle()
                val visibleEntries =
                    remember(entries, hiddenKeys) {
                        entries.filter { it.key !in hiddenKeys }
                    }
                val syncItems =
                    remember(rows, byId, hiddenKeys) {
                        val list =
                            rows.mapNotNull { row ->
                                val entry = byId[row.id]
                                if (entry != null && entry.key in hiddenKeys) return@mapNotNull null
                                val boardCode = entry?.let { it.key.board.value } ?: ""
                                val siteLabel = entry?.let { it.key.provider.value } ?: ""
                                val timeLabel =
                                    entry?.let { formatRelativeTime(it.activityMillis, nowMillis).orEmpty() }
                                        ?: row.activity
                                com.orbin.uisync.components.SyncFeedItem(
                                    id = row.id,
                                    boardCode = boardCode,
                                    siteLabel = siteLabel,
                                    title = row.subject,
                                    excerpt = row.excerpt,
                                    authorLabel = row.poster,
                                    timeLabel = timeLabel,
                                    replyCount = row.replies,
                                    fileCount = row.media,
                                    unreadCount = row.unread,
                                    isWatched = row.watched,
                                    isSaved = row.bookmarked,
                                    isRead = row.read,
                                    hasMedia = row.hasPreview,
                                    mediaAspectRatio = if (row.mediaAspectRatio > 0f) row.mediaAspectRatio else 4f / 3f,
                                )
                            }
                        list.toImmutableList()
                    }
                val drawerBoards =
                    remember(state?.boards) {
                        val list =
                            state
                                ?.boards
                                .orEmpty()
                                .map { boardFeed ->
                                    val b = boardFeed.board
                                    com.orbin.uisync.components.SyncDrawerBoardRow(
                                        id = "${boardFeed.providerId}/${b.id.value}",
                                        code = b.id.value,
                                        title = b.title,
                                        siteLabel = boardFeed.providerId,
                                        favorite = false,
                                    )
                                }
                        list.toImmutableList()
                    }
                SyncFeedShell(
                    title = "Home",
                    items = syncItems,
                    drawerBoards = drawerBoards,
                    viewMode = settings.syncViewMode,
                    navigationStyle = settings.syncNavigationStyle,
                    fabAction = settings.syncFabAction,
                    savedBadgeCount = activeDownloads,
                    wideWindow = wideWindow,
                    onCycleViewMode = viewModel::cycleSyncViewMode,
                    onRefresh = viewModel::refresh,
                    onHideRead = {
                        val readKeys = visibleEntries.filter { it.row.read }.map { it.key }
                        viewModel.hideReadThreads(readKeys)
                    },
                    thumbnailSlot = { item, thumbModifier ->
                        byId[item.id]?.attachment?.let { attachment ->
                            MediaThumbnail(
                                attachment.copy(isSpoiler = false),
                                contentScale = ContentScale.Crop,
                                cornerRadius = 0.dp,
                                modifier = thumbModifier,
                            )
                        }
                    },
                    onSelectDestination = { dest ->
                        when (dest) {
                            com.orbin.uisync.components.SyncDestination.POSTS -> Unit
                            com.orbin.uisync.components.SyncDestination.BOARDS -> onOpenBoards?.invoke()
                            com.orbin.uisync.components.SyncDestination.SEARCH -> onOpenSearch?.invoke()
                            com.orbin.uisync.components.SyncDestination.SAVED -> onOpenSaved?.invoke()
                            com.orbin.uisync.components.SyncDestination.SETTINGS -> onOpenSettings()
                        }
                    },
                    onOpenBoard = { compositeId ->
                        val provider = compositeId.substringBefore('/')
                        val boardCode = compositeId.substringAfter('/')
                        onOpenBoard?.invoke(provider, boardCode, "/$boardCode/")
                    },
                    callbacks =
                        com.orbin.uisync.components.SyncFeedCallbacks(
                            onOpenThread = { id ->
                                byId[id]?.let { entry ->
                                    onOpenThread(
                                        entry.key.provider.value,
                                        entry.key.board.value,
                                        entry.key.thread.value,
                                        entry.title,
                                    )
                                }
                            },
                            onOpenMedia = { id ->
                                byId[id]?.let { entry ->
                                    val att = entry.attachment
                                    if (att != null && onOpenMedia != null) {
                                        onOpenMedia(
                                            entry.key.provider.value,
                                            entry.key.board.value,
                                            entry.key.thread.value,
                                            att,
                                        )
                                    } else {
                                        onOpenThread(
                                            entry.key.provider.value,
                                            entry.key.board.value,
                                            entry.key.thread.value,
                                            entry.title,
                                        )
                                    }
                                }
                            },
                            onToggleWatch = { id ->
                                byId[id]?.let(actionsViewModel::toggleWatch)
                            },
                            onToggleSave = { id ->
                                byId[id]?.let(actionsViewModel::toggleSaved)
                            },
                            onShare = { id ->
                                byId[id]?.let { entry ->
                                    val send =
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, entry.title)
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                listOfNotNull(
                                                    entry.title,
                                                    actionsViewModel.shareUrl(entry.key),
                                                ).joinToString("\n"),
                                            )
                                        }
                                    context.startActivity(
                                        Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            onHide = { id ->
                                byId[id]?.let { viewModel.hideThread(it.key) }
                            },
                        ),
                )
                return@NextPullToRefresh
            }
            val catalogMode =
                when (settings.catalogMode) {
                    StoredCatalogMode.LIST -> CatalogMode.LIST
                    StoredCatalogMode.GRID -> CatalogMode.GRID
                    StoredCatalogMode.CARD -> CatalogMode.CARD
                }
            FeedScreen(
                state =
                    FeedScreenState(
                        rows = rows,
                        emptyTitle = stringResource(R.string.feed_favorites_empty_title).takeIf { favoritesOnly },
                        emptyMessage = stringResource(R.string.feed_favorites_empty_message).takeIf { favoritesOnly },
                        isLoading = loading,
                        errorMessage = (uiState as? SubscribedFeedUiState.Error)?.message ?: emptyError,
                        loadMoreKey = state?.discoveryLimit,
                        subtitle = baseSubtitle,
                        statusMessage = statusSubtitle,
                        showRail = showRail,
                        sourceLabels = sourceLabels,
                        selectedSource = selectedSource,
                        query = localQuery,
                        mode = catalogMode,
                        downloadBadge = activeDownloads,
                        wideWindow = wideWindow,
                        watchedBadge = watchedBadge,
                        repliesOpenComments = settings.openThreadComments,
                    ),
                actions =
                    FeedScreenActions(
                        onRetry = viewModel::refresh,
                        onLoadMore =
                            (viewModel::loadMoreDiscovery).takeIf {
                                state?.canLoadMore == true &&
                                    !state.isLoadingMore &&
                                    mappingCurrent &&
                                    (state.errorMessage == null || entries.isNotEmpty())
                            },
                        onSelectSource = onSelectSource,
                        onQueryChange = { localQuery = it },
                        onModeChange = { selected ->
                            viewModel.setCatalogMode(
                                when (selected) {
                                    CatalogMode.LIST -> StoredCatalogMode.LIST
                                    CatalogMode.GRID -> StoredCatalogMode.GRID
                                    CatalogMode.CARD -> StoredCatalogMode.CARD
                                },
                            )
                        },
                        onChromeVisibleChange = onChromeVisibleChange,
                        onCompactTitleVisibleChange = onCompactTitleVisibleChange,
                        onSettings = onOpenSettings,
                        onOpenBoards = onOpenBoards,
                        onOpenDownloads = onOpenDownloads,
                        onOpenSearch = onOpenSearch,
                        onOpenSaved = onOpenSaved,
                        onOpenWatched = onOpenWatched,
                        onOpenLibrary = onOpenLibrary,
                        onToggleWatch = { row -> byId[row.id]?.let(actionsViewModel::toggleWatch) },
                        onToggleSaved = { row -> byId[row.id]?.let(actionsViewModel::toggleSaved) },
                        onShareRow = { row ->
                            byId[row.id]?.let { entry ->
                                val intent =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, entry.title)
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            listOfNotNull(
                                                entry.title,
                                                actionsViewModel.shareUrl(entry.key),
                                            ).joinToString("\n"),
                                        )
                                    }
                                context.startActivity(
                                    Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        onOpenRow = { row ->
                            byId[row.id]?.let {
                                onOpenThread(
                                    it.key.provider.value,
                                    it.key.board.value,
                                    it.key.thread.value,
                                    it.title,
                                )
                            }
                        },
                        onOpenReplies = { row ->
                            byId[row.id]?.let {
                                val open = if (settings.openThreadComments) onOpenThread else onOpenThreadVideos
                                open(it.key.provider.value, it.key.board.value, it.key.thread.value, it.title)
                            }
                        },
                        onOpenMedia = { row ->
                            byId[row.id]?.let { entry ->
                                val attachment = entry.attachment
                                if (onOpenMedia != null && attachment != null) {
                                    onOpenMedia(
                                        entry.key.provider.value,
                                        entry.key.board.value,
                                        entry.key.thread.value,
                                        attachment,
                                    )
                                } else {
                                    onOpenThreadVideos(
                                        entry.key.provider.value,
                                        entry.key.board.value,
                                        entry.key.thread.value,
                                        entry.title,
                                    )
                                }
                            }
                        },
                        onOpenBoard =
                            onOpenBoard?.let { open ->
                                { row ->
                                    byId[row.id]?.let {
                                        open(
                                            it.key.provider.value,
                                            it.key.board.value,
                                            row.boardTitle,
                                        )
                                    }
                                }
                            },
                    ),
                headerContent = headerContent,
                activityText = { row ->
                    byId[row.id]?.let { formatRelativeTime(it.activityMillis, nowMillis).orEmpty() }
                        ?: row.activity
                },
                thumbnail = { row, tileModifier ->
                    byId[row.id]?.attachment?.let { attachment ->
                        MediaThumbnail(
                            // The shared reader owns spoiler reveal before composing the image.
                            attachment.copy(isSpoiler = false),
                            fullResolution =
                                shouldLoadSharpPreview(
                                    modeWantsSharp = catalogMode.sharpensThumbnails,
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
                },
            )
        }
    }
}

private data class FeedPresentationScope(
    val mode: HomeFeedMode,
    val source: String?,
    val query: String,
    val hideNsfw: Boolean,
    val coverViolent: Boolean,
    val coverNsfw: Boolean = false,
    val favoritesOnly: Boolean = false,
    val hiddenThreadPatterns: List<String> = emptyList(),
    val showStickyThreads: Boolean = true,
)

private data class MappedFeed(
    val scope: FeedPresentationScope,
    val boards: List<SubscribedBoardFeed>,
    val entries: List<FeedEntry>,
)

internal data class FeedEntry(
    val key: ThreadKey,
    val title: String,
    val attachment: MediaAttachment?,
    val activityMillis: Long,
    val row: FeedRow,
)

internal fun feedEntries(
    feeds: List<SubscribedBoardFeed>,
    visited: Set<ThreadKey>,
    nowMillis: Long,
    filter: String = "",
    sort: FeedSort = FeedSort.BOARD,
    videosOnly: Boolean = false,
): List<FeedEntry> =
    feeds
        .flatMap { feed -> feed.threads }
        .filter { thread -> thread.matchesFeedFilter(filter) }
        .sortedWith(sort.comparator())
        .mapNotNull { thread ->
            val preview =
                thread.originalPost.attachments.firstOrNull {
                    !videosOnly || it.type == MediaType.VIDEO && it.sourceUrl.isNotBlank()
                }
            if (videosOnly &&
                preview == null
            ) {
                null
            } else {
                thread.toEntry(visited = visited, nowMillis = nowMillis, preview = preview)
            }
        }

internal fun CatalogThread.matchesFeedFilter(filter: String): Boolean {
    val token = filter.trim()
    if (token.isEmpty()) return true
    return key.board.value.contains(token, ignoreCase = true) ||
        originalPost.subject?.contains(token, ignoreCase = true) == true ||
        originalPost.comment.raw.contains(token, ignoreCase = true) ||
        originalPost.poster.name?.contains(token, ignoreCase = true) == true ||
        originalPost.poster.tripcode?.contains(token, ignoreCase = true) == true ||
        originalPost.attachments
            .firstOrNull()
            ?.originalFileName
            ?.contains(token, ignoreCase = true) == true
}

private fun CatalogThread.toEntry(
    visited: Set<ThreadKey>,
    nowMillis: Long,
    preview: MediaAttachment?,
): FeedEntry {
    val title = originalPost.subject ?: "No.${key.thread.value}"
    val activityMillis = activityMillis()
    return FeedEntry(
        key = key,
        title = title,
        attachment = preview,
        activityMillis = activityMillis,
        row =
            FeedRow(
                id = threadRowId(key.provider.value, key.board.value, key.thread.value),
                subject = title,
                board = boardLabel(key.board.value),
                site = sourceLabel(key.provider.value),
                poster = originalPost.poster.name?.takeIf { it.isNotBlank() } ?: "Anonymous",
                mediaLabel =
                    preview
                        ?.extension
                        ?.uppercase()
                        .orEmpty(),
                activity = formatRelativeTime(activityMillis, nowMillis).orEmpty(),
                replies = stats.replyCount,
                media = stats.imageCount,
                hasPreview = preview != null,
                imageSpoiler = preview?.isSpoiler == true,
                read = key in visited,
                // The parsed comment, not the raw markup: entities decoded, line breaks kept.
                excerpt = originalPost.comment.plainText(),
                threadNumber = key.thread.value.toString(),
                mediaAspectRatio = preview?.previewAspectRatio ?: 0f,
            ),
    )
}

@Composable
internal fun feedSubtitle(
    threads: Int,
    boards: Int,
): String =
    stringResource(
        R.string.next_feed_subtitle,
        pluralStringResource(R.plurals.next_feed_thread_count, threads, threads),
        boardCountLabel(boards),
    )

@Composable
internal fun boardCountLabel(boards: Int): String =
    pluralStringResource(R.plurals.next_feed_board_count, boards, boards)
