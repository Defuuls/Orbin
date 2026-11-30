package com.orbin.uisync.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList

enum class SyncDestination(
    val label: String,
    val icon: ImageVector,
) {
    POSTS("Posts", Icons.Outlined.Forum),
    BOARDS("Boards", Icons.Outlined.Dashboard),
    SEARCH("Search", Icons.Outlined.Search),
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
)

@Composable
fun SyncBottomBar(
    selected: SyncDestination,
    savedBadgeCount: Int,
    onSelect: (SyncDestination) -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
) {
    val primaryTabs =
        listOf(
            SyncDestination.POSTS,
            SyncDestination.BOARDS,
            SyncDestination.SEARCH,
            SyncDestination.SAVED,
        )
    NavigationBar(modifier = modifier) {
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

@Composable
fun SyncNavigationRail(
    selected: SyncDestination,
    savedBadgeCount: Int,
    onSelect: (SyncDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(modifier = modifier.fillMaxHeight()) {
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
}

/**
 * Sync for Reddit v22 Discord-style sliding panel drawer showing primary destinations,
 * favorite/followed boards, and Settings.
 */
@Composable
fun SyncSlidingDrawer(
    selected: SyncDestination,
    boards: ImmutableList<SyncDrawerBoardRow>,
    onSelectDestination: (SyncDestination) -> Unit,
    onOpenBoard: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDownloads: (() -> Unit)? = null,
) {
    ModalDrawerSheet(
        modifier = modifier.width(320.dp),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
    ) {
        Column(
            modifier =
                Modifier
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
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(
                text = "Followed boards",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(boards, key = { it.id }) { board ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenBoard(board.id) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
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
            }
        }
    }
}
