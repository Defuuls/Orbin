package com.orbin.uisync.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens

/**
 * The thread's bottom comment-navigation bar: step between top-level posts, jump to unread
 * replies, collapse every branch and search the thread.
 *
 * Long-pressing the bar (or its unread chip) opens [filterOptions], such as OP only or new only;
 * [selectedFilter] is the index of the active one, and anything but the first shows its name in
 * the chip so the reader can see that replies are being filtered.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommentNavBar(
    unreadCount: Int,
    onPrevPost: () -> Unit,
    onNextPost: () -> Unit,
    onNextUnread: () -> Unit,
    onCollapseAll: () -> Unit,
    onSearchThread: () -> Unit,
    modifier: Modifier = Modifier,
    filterOptions: List<String> = emptyList(),
    selectedFilter: Int = 0,
    onSelectFilter: (Int) -> Unit = {},
) {
    var filterMenu by remember { mutableStateOf(false) }
    val canFilter = filterOptions.size > 1
    val openFilters = { if (canFilter) filterMenu = true }
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(canFilter) { detectTapGestures(onLongPress = { openFilters() }) }
                .semantics {
                    if (canFilter) {
                        onLongClick(label = "Filter replies") {
                            openFilters()
                            true
                        }
                    }
                },
        shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
        tonalElevation = OrbinDesignTokens.ELEVATION.dp,
        shadowElevation = OrbinDesignTokens.ELEVATION.dp,
        border = BorderStroke(OrbinDesignTokens.HAIRLINE.dp, MaterialTheme.colorScheme.outlineVariant),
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
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous post")
            }
            IconButton(onClick = onNextPost) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next post")
            }
            val filtering = canFilter && selectedFilter > 0 && selectedFilter in filterOptions.indices
            val highlighted = unreadCount > 0 || filtering
            val chipBg =
                if (highlighted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
            val chipFg =
                if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            Box {
                Text(
                    text =
                        when {
                            filtering -> filterOptions[selectedFilter]
                            unreadCount > 0 -> "$unreadCount new"
                            else -> "Unread"
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = chipFg,
                    modifier =
                        Modifier
                            .background(chipBg, RoundedCornerShape(16.dp))
                            .combinedClickable(
                                onClickLabel = "Next unread reply",
                                onLongClickLabel = if (canFilter) "Filter replies" else null,
                                onLongClick = if (canFilter) openFilters else null,
                                onClick = onNextUnread,
                            ).padding(horizontal = 12.dp, vertical = 6.dp),
                )
                DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                    filterOptions.forEachIndexed { index, label ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            leadingIcon =
                                if (index == selectedFilter) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                            onClick = {
                                filterMenu = false
                                onSelectFilter(index)
                            },
                        )
                    }
                }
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
