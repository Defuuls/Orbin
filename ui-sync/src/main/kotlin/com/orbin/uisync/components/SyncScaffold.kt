package com.orbin.uisync.components

import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Sync for Reddit Material 3 Expressive scaffold shared across all Android screens
 * (Posts, Boards, Search, Saved/Library, Downloads, Board Catalog, and Settings).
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
    content: @Composable (PaddingValues) -> Unit,
) {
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
            modifier = Modifier.weight(1f),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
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
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                )
            },
            bottomBar = {
                if (bottomBarVisible) {
                    SyncBottomBar(
                        selected = selectedDestination,
                        savedBadgeCount = savedBadgeCount,
                        onSelect = onSelectDestination,
                    )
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
 * Sync for Reddit Material 3 overflow menu button for top app bar actions.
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
