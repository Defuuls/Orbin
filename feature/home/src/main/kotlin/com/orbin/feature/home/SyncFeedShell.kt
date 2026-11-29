package com.orbin.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.orbin.core.model.SyncNavigationStyle
import com.orbin.core.model.SyncViewMode
import com.orbin.media.image.MediaThumbnail
import com.orbin.uisync.components.SyncBottomBar
import com.orbin.uisync.components.SyncDestination
import com.orbin.uisync.components.SyncDrawerBoardRow
import com.orbin.uisync.components.SyncFeedCallbacks
import com.orbin.uisync.components.SyncFeedCollection
import com.orbin.uisync.components.SyncFeedItem
import com.orbin.uisync.components.SyncFeedStyle
import com.orbin.uisync.components.SyncFloatingActionButton
import com.orbin.uisync.components.SyncMoreAction
import com.orbin.uisync.components.SyncMoreActionsSheet
import com.orbin.uisync.components.SyncSlidingDrawer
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
 * Sync for Reddit v22 feed shell for Android, hosting the Discord-style sliding drawer,
 * optional bottom navigation bar, rounded-square FAB + More Actions sheet, and 6 view modes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncFeedShell(
    title: String,
    items: ImmutableList<SyncFeedItem>,
    drawerBoards: ImmutableList<SyncDrawerBoardRow>,
    viewMode: SyncViewMode,
    navigationStyle: SyncNavigationStyle,
    savedBadgeCount: Int,
    thumbnailUrlById: (String) -> String?,
    onCycleViewMode: () -> Unit,
    onRefresh: () -> Unit,
    onSelectDestination: (SyncDestination) -> Unit,
    onOpenBoard: (String) -> Unit,
    callbacks: SyncFeedCallbacks,
    modifier: Modifier = Modifier,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showMoreSheet by remember { mutableStateOf(false) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SyncSlidingDrawer(
                selected = SyncDestination.POSTS,
                boards = drawerBoards,
                onSelectDestination = { dest ->
                    scope.launch { drawerState.close() }
                    onSelectDestination(dest)
                },
                onOpenBoard = { boardId ->
                    scope.launch { drawerState.close() }
                    onOpenBoard(boardId)
                },
            )
        },
        modifier = modifier,
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Open drawer")
                        }
                    },
                    actions = {
                        IconButton(onClick = onCycleViewMode) {
                            Icon(Icons.Outlined.ViewAgenda, contentDescription = "Switch view mode")
                        }
                    },
                )
            },
            bottomBar = {
                if (navigationStyle == SyncNavigationStyle.BOTTOM_BAR) {
                    SyncBottomBar(
                        selected = SyncDestination.POSTS,
                        savedBadgeCount = savedBadgeCount,
                        onSelect = onSelectDestination,
                    )
                }
            },
            floatingActionButton = {
                SyncFloatingActionButton(
                    onTap = { showMoreSheet = true },
                    onLongPress = onCycleViewMode,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                SyncFeedCollection(
                    items = items,
                    style = viewMode.toSyncFeedStyle(),
                    callbacks = callbacks,
                    thumbnailSlot = { item, thumbModifier ->
                        val url = thumbnailUrlById(item.id)
                        if (url != null) {
                            MediaThumbnail(
                                url = url,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = thumbModifier,
                            )
                        }
                    },
                )
            }
        }
    }

    if (showMoreSheet) {
        SyncMoreActionsSheet(
            onSelect = { action ->
                when (action) {
                    SyncMoreAction.CHANGE_VIEW -> onCycleViewMode()
                    SyncMoreAction.REFRESH -> onRefresh()
                    SyncMoreAction.SORT,
                    SyncMoreAction.SCROLL_TO_TOP,
                    SyncMoreAction.WATCH,
                    SyncMoreAction.HIDE,
                    SyncMoreAction.OPEN_BROWSER,
                    -> Unit
                }
            },
            onDismiss = { showMoreSheet = false },
        )
    }
}
