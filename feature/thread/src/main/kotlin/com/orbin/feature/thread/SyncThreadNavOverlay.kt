package com.orbin.feature.thread

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.orbin.uinext.screens.LocalThreadReadingController
import com.orbin.uinext.screens.ThreadPostFilter
import com.orbin.uisync.components.CommentNavBar

/**
 * The thread's comment navigation bar wired to [ThreadViewModel] actions. Long-pressing it filters
 * the replies to OP only or new only; while a filter is on, the arrows step through the replies it
 * shows instead of between top-level posts.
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
    val controller = LocalThreadReadingController.current
    val filter = controller?.filter ?: ThreadPostFilter.ALL
    val filtering = filter != ThreadPostFilter.ALL
    CommentNavBar(
        unreadCount = unreadCount,
        onPrevPost = { if (filtering) controller?.step(-1) else onPrevPost() },
        onNextPost = { if (filtering) controller?.step(1) else onNextPost() },
        onNextUnread = onNextUnread,
        onCollapseAll = onCollapseAll,
        onSearchThread = onSearchThread,
        modifier =
            modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                ),
            ),
        filterOptions = if (controller != null) ThreadPostFilter.entries.map { it.label } else emptyList(),
        selectedFilter = filter.ordinal,
        onSelectFilter = { index -> controller?.filter = ThreadPostFilter.entries[index] },
    )
}
