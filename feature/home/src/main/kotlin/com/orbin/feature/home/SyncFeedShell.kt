package com.orbin.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.model.SwipeLayout
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.SyncFabAction
import com.orbin.core.model.SyncNavigationStyle
import com.orbin.core.model.SyncViewMode
import com.orbin.core.model.sequentialStage
import com.orbin.uisync.components.FeedCardOptions
import com.orbin.uisync.components.SyncBottomBar
import com.orbin.uisync.components.SyncDestination
import com.orbin.uisync.components.SyncDrawerBoardRow
import com.orbin.uisync.components.SyncFeedCallbacks
import com.orbin.uisync.components.SyncFeedCollection
import com.orbin.uisync.components.SyncFeedItem
import com.orbin.uisync.components.SyncFeedStyle
import com.orbin.uisync.components.SyncMoreAction
import com.orbin.uisync.components.SyncMoreActionsSheet
import com.orbin.uisync.components.SyncPostSwipe
import com.orbin.uisync.components.SyncSlidingDrawer
import com.orbin.uisync.components.rememberSyncBarsOnScroll
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch

fun SyncViewMode.toSyncFeedStyle(): SyncFeedStyle =
    when (this) {
        SyncViewMode.CARDS -> SyncFeedStyle.CARDS
        SyncViewMode.FULL_HEIGHT_CARDS -> SyncFeedStyle.FULL_HEIGHT_CARDS
        SyncViewMode.SLIDES -> SyncFeedStyle.SLIDES
        SyncViewMode.COMPACT -> SyncFeedStyle.COMPACT
        SyncViewMode.SMALLER_CARDS -> SyncFeedStyle.SMALLER_CARDS
        SyncViewMode.LIST -> SyncFeedStyle.LIST
    }

/**
 * Orbin flat feed shell for Android, hosting the sliding drawer,
 * bottom navigation bar (or side rail), Home top bar actions, More Actions sheet, and view modes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UnusedParameter")
@Composable
fun SyncFeedShell(
    title: String,
    items: ImmutableList<SyncFeedItem>,
    drawerBoards: ImmutableList<SyncDrawerBoardRow>,
    viewMode: SyncViewMode,
    navigationStyle: SyncNavigationStyle,
    fabAction: SyncFabAction = SyncFabAction.MORE_ACTIONS,
    savedBadgeCount: Int,
    wideWindow: Boolean = false,
    onCycleViewMode: () -> Unit,
    onRefresh: () -> Unit,
    onHideRead: () -> Unit,
    onSelectDestination: (SyncDestination) -> Unit,
    onOpenBoard: (String) -> Unit,
    callbacks: SyncFeedCallbacks,
    thumbnailSlot: @Composable (SyncFeedItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    swipe: SyncPostSwipe = SyncPostSwipe.HideOnly,
    hideBarsOnScroll: Boolean = false,
    backOpensDrawer: Boolean = false,
    confirmExit: Boolean = false,
    toolbarQuickReturn: Boolean = true,
    showBottomNavLabels: Boolean = true,
    chrome: com.orbin.uisync.components.SyncFeedChrome =
        com.orbin.uisync.components.SyncFeedChrome.Default,
    mediaOnly: Boolean = false,
    onToggleMediaOnly: (() -> Unit)? = null,
    onOpenBoards: (() -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
    onToggleDim: (() -> Unit)? = null,
    onOpenDownloads: (() -> Unit)? = null,
    onSort: (() -> Unit)? = null,
    onOpenBrowser: (() -> Unit)? = null,
    cardOptions: FeedCardOptions = FeedCardOptions(),
    peekSlot: (@Composable (SyncFeedItem, Modifier) -> Unit)? = null,
    boardIconSlot: (@Composable (SyncFeedItem, Modifier) -> Unit)? = null,
) {
    val bars = rememberSyncBarsOnScroll(hideBarsOnScroll, toolbarQuickReturn)
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    // An open drawer always closes on Back; with the option on, Back on Home opens it first.
    var showExitConfirm by remember { mutableStateOf(false) }
    var drawerOpenedByBack by remember { mutableStateOf(false) }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = backOpensDrawer && drawerState.isClosed && !drawerOpenedByBack) {
        drawerOpenedByBack = true
        scope.launch { drawerState.open() }
    }
    BackHandler(enabled = confirmExit && drawerState.isClosed && (!backOpensDrawer || drawerOpenedByBack)) {
        showExitConfirm = true
    }
    var showMoreSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val pagerState = rememberPagerState(pageCount = { items.size })
    var lastViewMode by remember { mutableStateOf(viewMode) }
    LaunchedEffect(viewMode) {
        val prev = lastViewMode
        if (prev != viewMode && items.isNotEmpty()) {
            val idx =
                when (prev) {
                    SyncViewMode.SLIDES -> pagerState.currentPage
                    SyncViewMode.SMALLER_CARDS -> gridState.firstVisibleItemIndex
                    else -> listState.firstVisibleItemIndex
                }.coerceIn(0, items.lastIndex)
            when (viewMode) {
                SyncViewMode.SLIDES -> pagerState.scrollToPage(idx)
                SyncViewMode.SMALLER_CARDS -> gridState.scrollToItem(idx)
                else -> listState.scrollToItem(idx)
            }
            lastViewMode = viewMode
        }
    }

    val scrollToTop: () -> Unit = {
        scope.launch {
            when (viewMode) {
                SyncViewMode.SLIDES -> if (items.isNotEmpty()) pagerState.animateScrollToPage(0)
                SyncViewMode.SMALLER_CARDS -> gridState.animateScrollToItem(0)
                else -> listState.animateScrollToItem(0)
            }
        }
    }

    // Home is the primary tab: picking it again goes back to the top.
    val selectDestination: (SyncDestination) -> Unit = { destination ->
        routeFeedTab(destination, scrollToTop, onSelectDestination)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SyncSlidingDrawer(
                selected = SyncDestination.HOME,
                boards = drawerBoards,
                onSelectDestination = { dest ->
                    scope.launch { drawerState.close() }
                    onSelectDestination(dest)
                },
                onOpenBoard = { boardId ->
                    scope.launch { drawerState.close() }
                    onOpenBoard(boardId)
                },
                onOpenDownloads =
                    onOpenDownloads?.let { open ->
                        {
                            scope.launch { drawerState.close() }
                            open()
                        }
                    },
            )
        },
        modifier = modifier,
    ) {
        androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxSize()) {
            if (wideWindow) {
                com.orbin.uisync.components.SyncNavigationRail(
                    selected = SyncDestination.HOME,
                    savedBadgeCount = savedBadgeCount,
                    onSelect = selectDestination,
                )
            }
            Scaffold(
                modifier = Modifier.weight(1f).then(bars.modifier),
                topBar = {
                    Column {
                        TopAppBar(
                            scrollBehavior = bars.topBar,
                            colors =
                                TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.background,
                                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                                ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { scope.launch { drawerState.open() } },
                                ) {
                                    Text(
                                        text = title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.ArrowDropDown,
                                        contentDescription = "Switch feed",
                                    )
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Outlined.Menu, contentDescription = "Open drawer")
                                }
                            },
                            actions = {
                                if (onToggleMediaOnly != null) {
                                    FilterChip(
                                        selected = mediaOnly,
                                        onClick = onToggleMediaOnly,
                                        label = { Text("Media") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Image,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        colors =
                                            FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                        modifier = Modifier.padding(end = 4.dp),
                                    )
                                }
                                if (onOpenBoards != null) {
                                    TextButton(
                                        onClick = onOpenBoards,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text("Boards", maxLines = 1)
                                    }
                                }
                                if (onOpenSearch != null) {
                                    IconButton(onClick = onOpenSearch) {
                                        Icon(Icons.Outlined.Search, contentDescription = "Search")
                                    }
                                }
                                IconButton(onClick = { showMoreSheet = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                                }
                            },
                        )
                        HorizontalDivider(
                            thickness = OrbinDesignTokens.HAIRLINE.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                },
                bottomBar = {
                    AnimatedVisibility(
                        visible =
                            !wideWindow && navigationStyle == SyncNavigationStyle.BOTTOM_BAR && bars.bottomBarShown,
                        enter = slideInVertically { it },
                        exit = slideOutVertically { it },
                    ) {
                        SyncBottomBar(
                            selected = SyncDestination.HOME,
                            savedBadgeCount = savedBadgeCount,
                            onSelect = selectDestination,
                            showLabels = showBottomNavLabels,
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                ) {
                    SyncFeedCollection(
                        items = items,
                        style = viewMode.toSyncFeedStyle(),
                        callbacks = callbacks,
                        swipe = swipe,
                        listState = listState,
                        gridState = gridState,
                        pagerState = pagerState,
                        thumbnailSlot = thumbnailSlot,
                        chrome = chrome,
                        options = cardOptions,
                        peekSlot = peekSlot,
                        boardIconSlot = boardIconSlot,
                    )
                }
            }
        }
    }

    if (showExitConfirm) {
        val activity = androidx.activity.compose.LocalActivity.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { androidx.compose.material3.Text("Leave Orbin?") },
            text = { androidx.compose.material3.Text("Are you sure you want to close the app?") },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showExitConfirm = false
                        activity?.finish()
                    },
                ) { androidx.compose.material3.Text("Leave") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showExitConfirm = false }) {
                    androidx.compose.material3.Text("Stay")
                }
            },
        )
    }

    if (showMoreSheet) {
        SyncMoreActionsSheet(
            actions =
                SyncMoreAction.entries.filter { action ->
                    when (action) {
                        SyncMoreAction.SORT -> onSort != null
                        SyncMoreAction.OPEN_BROWSER -> onOpenBrowser != null
                        SyncMoreAction.DIM -> onToggleDim != null
                        else -> true
                    }
                },
            onSelect = { action ->
                when (action) {
                    SyncMoreAction.CHANGE_VIEW -> onCycleViewMode()
                    SyncMoreAction.REFRESH -> onRefresh()
                    SyncMoreAction.SCROLL_TO_TOP -> scrollToTop()
                    SyncMoreAction.HIDE -> onHideRead()
                    SyncMoreAction.WATCH -> onSelectDestination(SyncDestination.SAVED)
                    SyncMoreAction.SORT -> onSort?.invoke()
                    SyncMoreAction.OPEN_BROWSER -> onOpenBrowser?.invoke()
                    SyncMoreAction.DIM -> onToggleDim?.invoke()
                }
            },
            onDismiss = { showMoreSheet = false },
        )
    }
}

/** The post swipe the settings describe, for the feed and the board catalog alike. */
fun SwipeSettings.toSyncPostSwipe(): SyncPostSwipe {
    val sequential = sequentialSet(SwipeTarget.POST)
    return SyncPostSwipe.fromSettings(
        enabled = sequential.enabled,
        actionNames = sequential.actions.map { it.name },
        vibrate = sequential.vibrate,
        hideEnabled = swipeToHidePosts,
        stageAt = { sequentialStage(it, thresholds) },
        menuNames = longPressMenu(SwipeTarget.POST, SwipeLayout.SEQUENTIAL).map { it.name },
    )
}

/** On Home, the Home tab is the screen itself, so choosing it scrolls to the top; others navigate. */
internal fun routeFeedTab(
    destination: SyncDestination,
    scrollToTop: () -> Unit,
    navigate: (SyncDestination) -> Unit,
) {
    if (destination == SyncDestination.HOME) scrollToTop() else navigate(destination)
}
