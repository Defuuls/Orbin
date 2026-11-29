package com.orbin.feature.thread

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.orbin.uisync.components.SyncCommentNavBar

/**
 * Sync for Reddit v22 thread comment-navigation overlay wired to [ThreadViewModel] actions.
 */
@Composable
fun SyncThreadNavOverlay(
    unreadCount: Int,
    onPrevPost: () -> Unit,
    onNextPost: () -> Unit,
    onNextUnread: () -> Unit,
    onCollapseAll: () -> Unit,
    onSearchThread: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SyncCommentNavBar(
        unreadCount = unreadCount,
        onPrevPost = onPrevPost,
        onNextPost = onNextPost,
        onNextUnread = onNextUnread,
        onCollapseAll = onCollapseAll,
        onSearchThread = onSearchThread,
        modifier = modifier,
    )
}
