package com.orbin.uisync.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Sync for Reddit v22 bottom comment-navigation bar for stepping between top-level posts,
 * jumping to unread replies, collapsing all branches, and searching within a thread.
 */
@Composable
fun SyncCommentNavBar(
    unreadCount: Int,
    onPrevPost: () -> Unit,
    onNextPost: () -> Unit,
    onNextUnread: () -> Unit,
    onCollapseAll: () -> Unit,
    onSearchThread: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 4.dp,
        shadowElevation = 2.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevPost) {
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous top-level post")
            }
            IconButton(onClick = onNextPost) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next top-level post")
            }
            val unreadBg =
                if (unreadCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
            val unreadFg =
                if (unreadCount > 0) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            Surface(
                onClick = onNextUnread,
                shape = RoundedCornerShape(16.dp),
                color = unreadBg,
            ) {
                Text(
                    text = if (unreadCount > 0) "$unreadCount new" else "Unread",
                    style = MaterialTheme.typography.labelMedium,
                    color = unreadFg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            IconButton(onClick = onCollapseAll) {
                Icon(Icons.Outlined.UnfoldLess, contentDescription = "Collapse all")
            }
            IconButton(onClick = onSearchThread) {
                Icon(Icons.Outlined.Search, contentDescription = "Search thread")
            }
        }
    }
}
