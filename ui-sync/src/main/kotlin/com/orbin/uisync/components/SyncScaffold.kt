package com.orbin.uisync.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens

/**
 * Orbin flat scaffold shared across Android screens
 * (Home, Saved, Downloads, Board Catalog, and Settings).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScaffold(
    title: String,
    modifier: Modifier = Modifier,
    selectedDestination: SyncDestination? = null,
    savedBadgeCount: Int = 0,
    wideWindow: Boolean = false,
    showBottomBar: Boolean = true,
    onSelectDestination: ((SyncDestination) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    /** The toolbar and bottom bar slide away while the content scrolls down, as an option. */
    hideBarsOnScroll: Boolean = false,
    toolbarQuickReturn: Boolean = true,
    expandedToolbar: Boolean = false,
    showBottomNavLabels: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    val bars = rememberSyncBarsOnScroll(hideBarsOnScroll, toolbarQuickReturn)
    val railVisible = wideWindow && selectedDestination != null && onSelectDestination != null
    val bottomBarVisible = !wideWindow && showBottomBar && selectedDestination != null && onSelectDestination != null

    Row(modifier = modifier.fillMaxSize()) {
        if (railVisible) {
            SyncNavigationRail(
                selected = selectedDestination,
                savedBadgeCount = savedBadgeCount,
                onSelect = onSelectDestination,
            )
        }
        Scaffold(
            modifier = Modifier.weight(1f).then(bars.modifier),
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = title,
                                maxLines = if (expandedToolbar) 2 else 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back",
                                    )
                                }
                            }
                        },
                        actions = actions,
                        scrollBehavior = bars.topBar,
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                scrolledContainerColor = MaterialTheme.colorScheme.background,
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                            ),
                    )
                    HorizontalDivider(
                        thickness = OrbinDesignTokens.HAIRLINE.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = bottomBarVisible && bars.bottomBarShown,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it },
                ) {
                    if (selectedDestination != null && onSelectDestination != null) {
                        SyncBottomBar(
                            selected = selectedDestination,
                            savedBadgeCount = savedBadgeCount,
                            onSelect = onSelectDestination,
                            showLabels = showBottomNavLabels,
                        )
                    }
                }
            },
            floatingActionButton = floatingActionButton,
            snackbarHost = {
                if (snackbarHostState != null) {
                    SnackbarHost(hostState = snackbarHostState)
                }
            },
            content = { innerPadding ->
                Box(modifier = Modifier.fillMaxSize()) {
                    content(innerPadding)
                }
            },
        )
    }
}

/**
 * Orbin overflow menu button for top app bar actions.
 */
@Composable
fun SyncOverflowMenuButton(
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expanded = remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded.value = true },
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).then(modifier),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "More options",
            )
        }
        DropdownMenu(
            expanded = expanded.value,
            onDismissRequest = { expanded.value = false },
        ) {
            DropdownMenuItem(
                text = { Text(actionLabel) },
                onClick = {
                    expanded.value = false
                    onAction()
                },
            )
        }
    }
}

/**
 * The toolbar and bottom bar hiding while content scrolls, for any Sync screen's scaffold: put
 * [modifier] on the scaffold, [topBar] on its TopAppBar, and show the bottom bar while
 * [bottomBarShown]. When off, nothing moves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
class SyncBarsOnScroll internal constructor(
    val enabled: Boolean,
    private val topBehavior: TopAppBarScrollBehavior,
    private val bottom: BottomBarOnScroll,
) {
    val modifier: Modifier =
        if (enabled) Modifier.nestedScroll(topBehavior.nestedScrollConnection).nestedScroll(bottom) else Modifier

    val topBar: TopAppBarScrollBehavior? get() = topBehavior.takeIf { enabled }

    val bottomBarShown: Boolean get() = !enabled || bottom.visible
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSyncBarsOnScroll(
    enabled: Boolean,
    quickReturn: Boolean = true,
): SyncBarsOnScroll {
    val top =
        if (quickReturn) {
            TopAppBarDefaults.enterAlwaysScrollBehavior(canScroll = { enabled })
        } else {
            TopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = { enabled })
        }
    val bottom = remember { BottomBarOnScroll() }
    return remember(enabled, quickReturn, top, bottom) { SyncBarsOnScroll(enabled, top, bottom) }
}

/**
 * Hides the bottom bar once the content has scrolled a little way down, and shows it again on any
 * scroll back up, like the toolbar's enter-always behaviour.
 */
internal class BottomBarOnScroll : NestedScrollConnection {
    var visible by mutableStateOf(true)
    private var travelled = 0f

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        travelled = if (travelled * available.y < 0f) available.y else travelled + available.y
        if (travelled < -HIDE_AFTER_PX) {
            visible = false
        } else if (travelled > SHOW_AFTER_PX) {
            visible = true
        }
        return Offset.Zero
    }

    private companion object {
        const val HIDE_AFTER_PX = 48f
        const val SHOW_AFTER_PX = 16f
    }
}
