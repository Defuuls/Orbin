package com.orbin.uisync.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import kotlinx.collections.immutable.ImmutableList

enum class SyncDestination(
    val label: String,
    val icon: ImageVector,
) {
    HOME("Home", Icons.Outlined.Home),
    SAVED("Saved", Icons.Outlined.Bookmarks),
    SETTINGS("Settings", Icons.Outlined.Settings),
}

@Immutable
data class SyncDrawerBoardRow(
    val id: String,
    val code: String,
    val title: String,
    val siteLabel: String,
    val favorite: Boolean,
    val unreadCount: Int = 0,
    val visitCount: Int = 0,
)

@Composable
fun SyncBottomBar(
    selected: SyncDestination,
    savedBadgeCount: Int,
    onSelect: (SyncDestination) -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
) {
    val primaryTabs = SyncDestination.entries
    Column(modifier = modifier) {
        HorizontalDivider(
            thickness = OrbinDesignTokens.HAIRLINE.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = OrbinDesignTokens.ELEVATION.dp,
        ) {
            primaryTabs.forEach { destination ->
                NavigationBarItem(
                    selected = selected == destination,
                    onClick = { onSelect(destination) },
                    alwaysShowLabel = showLabels,
                    icon = {
                        BadgedBox(
                            badge = {
                                if (destination == SyncDestination.SAVED && savedBadgeCount > 0) {
                                    Badge { Text(savedBadgeCount.toString()) }
                                }
                            },
                        ) {
                            Icon(destination.icon, contentDescription = destination.label)
                        }
                    },
                    label = { Text(destination.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}

@Composable
fun SyncNavigationRail(
    selected: SyncDestination,
    savedBadgeCount: Int,
    onSelect: (SyncDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxHeight()) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxHeight(),
        ) {
            SyncDestination.entries.forEach { destination ->
                NavigationRailItem(
                    selected = selected == destination,
                    onClick = { onSelect(destination) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (destination == SyncDestination.SAVED && savedBadgeCount > 0) {
                                    Badge { Text(savedBadgeCount.toString()) }
                                }
                            },
                        ) {
                            Icon(destination.icon, contentDescription = destination.label)
                        }
                    },
                    label = { Text(destination.label, maxLines = 1) },
                )
            }
        }
        VerticalDivider(
            thickness = OrbinDesignTokens.HAIRLINE.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/**
 * Orbin sliding panel drawer showing primary destinations (Home, Saved, Settings),
 * Downloads, A-Z board search filter, Favorites with reordering, Most Visited, Followed boards,
 * and an orange accent edge.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SyncSlidingDrawer(
    selected: SyncDestination,
    boards: ImmutableList<SyncDrawerBoardRow>,
    onSelectDestination: (SyncDestination) -> Unit,
    onOpenBoard: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDownloads: (() -> Unit)? = null,
    onOpenBoardOnTop: ((String) -> Unit)? = null,
    onReorderFavorites: ((List<String>) -> Unit)? = null,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isReorderingFavorites by rememberSaveable { mutableStateOf(false) }

    val favorites = remember(boards) { boards.filter { it.favorite } }
    val mostVisited =
        remember(boards) {
            boards
                .filter { !it.favorite && (it.visitCount > 0 || it.unreadCount > 0) }
                .sortedByDescending { it.visitCount.coerceAtLeast(it.unreadCount) }
                .take(4)
        }
    val followedAlphabetical =
        remember(boards) {
            boards.filter { !it.favorite }.sortedBy { it.code.lowercase() }
        }
    val searchResults =
        remember(boards, searchQuery) {
            if (searchQuery.isBlank()) {
                emptyList()
            } else {
                boards
                    .filter {
                        it.code.contains(searchQuery, ignoreCase = true) ||
                            it.title.contains(searchQuery, ignoreCase = true)
                    }.sortedBy { it.code.lowercase() }
            }
        }

    ModalDrawerSheet(
        modifier = modifier.width(320.dp),
        drawerShape =
            RoundedCornerShape(
                topEnd = OrbinDesignTokens.CARD_CORNER.dp,
                bottomEnd = OrbinDesignTokens.CARD_CORNER.dp,
            ),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerTonalElevation = OrbinDesignTokens.ELEVATION.dp,
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 12.dp),
            ) {
                Text(
                    text = "Orbin",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                SyncDestination.entries.forEach { destination ->
                    NavigationDrawerItem(
                        label = { Text(destination.label) },
                        selected = selected == destination,
                        onClick = { onSelectDestination(destination) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                if (onOpenDownloads != null) {
                    NavigationDrawerItem(
                        label = { Text("Downloads") },
                        selected = false,
                        onClick = onOpenDownloads,
                        icon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search boards (A-Z)...",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Search boards",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Outlined.Clear,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = RoundedCornerShape(12.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (searchQuery.isNotBlank()) {
                        item(key = "header_search") {
                            Text(
                                text = "Search results (${searchResults.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                            )
                        }
                        items(searchResults, key = { "search_${it.id}" }) { board ->
                            DrawerBoardItem(
                                board = board,
                                onOpenBoard = onOpenBoard,
                                onOpenBoardOnTop = onOpenBoardOnTop,
                            )
                        }
                    } else {
                        if (favorites.isNotEmpty()) {
                            item(key = "header_favorites") {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Favorites",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (onReorderFavorites != null && favorites.size > 1) {
                                        TextButton(onClick = { isReorderingFavorites = !isReorderingFavorites }) {
                                            Text(
                                                text = if (isReorderingFavorites) "Done" else "Reorder",
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                }
                            }
                            items(favorites, key = { "fav_${it.id}" }) { board ->
                                val index = favorites.indexOf(board)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DrawerBoardItem(
                                        board = board,
                                        onOpenBoard = onOpenBoard,
                                        onOpenBoardOnTop = onOpenBoardOnTop,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isReorderingFavorites && onReorderFavorites != null) {
                                        Row(modifier = Modifier.padding(end = 8.dp)) {
                                            if (index > 0) {
                                                IconButton(
                                                    onClick = {
                                                        val reordered = favorites.toMutableList()
                                                        val temp = reordered.removeAt(index)
                                                        reordered.add(index - 1, temp)
                                                        onReorderFavorites(reordered.map { it.id })
                                                    },
                                                    modifier = Modifier.size(28.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.KeyboardArrowUp,
                                                        contentDescription = "Move up",
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                            if (index < favorites.size - 1) {
                                                IconButton(
                                                    onClick = {
                                                        val reordered = favorites.toMutableList()
                                                        val temp = reordered.removeAt(index)
                                                        reordered.add(index + 1, temp)
                                                        onReorderFavorites(reordered.map { it.id })
                                                    },
                                                    modifier = Modifier.size(28.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.KeyboardArrowDown,
                                                        contentDescription = "Move down",
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (mostVisited.isNotEmpty()) {
                            item(key = "header_most_visited") {
                                Text(
                                    text = "Most visited",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                            items(mostVisited, key = { "visited_${it.id}" }) { board ->
                                DrawerBoardItem(
                                    board = board,
                                    onOpenBoard = onOpenBoard,
                                    onOpenBoardOnTop = onOpenBoardOnTop,
                                )
                            }
                        }

                        if (followedAlphabetical.isNotEmpty()) {
                            item(key = "header_followed") {
                                Text(
                                    text = "Followed boards",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                            items(followedAlphabetical, key = { "all_${it.id}" }) { board ->
                                DrawerBoardItem(
                                    board = board,
                                    onOpenBoard = onOpenBoard,
                                    onOpenBoardOnTop = onOpenBoardOnTop,
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier =
                    Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerBoardItem(
    board: SyncDrawerBoardRow,
    onOpenBoard: (String) -> Unit,
    onOpenBoardOnTop: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { onOpenBoard(board.id) },
                    onLongClick = { (onOpenBoardOnTop ?: onOpenBoard).invoke(board.id) },
                ).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(34.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = board.code.take(3),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "/${board.code}/ — ${board.title}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = board.siteLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (board.favorite) {
            Icon(
                imageVector = Icons.Outlined.Star,
                contentDescription = "Favorite",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
