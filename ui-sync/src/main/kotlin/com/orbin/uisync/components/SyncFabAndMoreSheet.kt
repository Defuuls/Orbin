package com.orbin.uisync.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class SyncMoreAction(
    val label: String,
    val icon: ImageVector,
) {
    CHANGE_VIEW("Change view", Icons.Outlined.ViewAgenda),
    SORT("Sort", Icons.AutoMirrored.Outlined.Sort),
    REFRESH("Refresh", Icons.Outlined.Refresh),
    SCROLL_TO_TOP("Scroll to top", Icons.Outlined.VerticalAlignTop),
    WATCH("Watch", Icons.Outlined.BookmarkAdd),
    HIDE("Hide read", Icons.Outlined.VisibilityOff),
    DIM("Dim screen", Icons.Outlined.DarkMode),
    OPEN_BROWSER("Open in browser", Icons.Outlined.OpenInBrowser),
}

/**
 * Sync for Reddit v22 rounded-square MD3 FAB. Tap runs the user's configured FAB action;
 * long-press opens More Actions (or, when the FAB action is More Actions, runs the first tile).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SyncFloatingActionButton(
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingActionButton(
        onClick = onTap,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Surface(
            color = Color.Transparent,
            modifier =
                Modifier.combinedClickable(
                    onClick = onTap,
                    onLongClick = onLongPress,
                ),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreHoriz,
                contentDescription = "More actions",
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncMoreActionsSheet(
    actions: List<SyncMoreAction> = SyncMoreAction.entries,
    onSelect: (SyncMoreAction) -> Unit,
    onDismiss: () -> Unit,
    onReorderActions: ((List<SyncMoreAction>) -> Unit)? = null,
) {
    var isReordering by remember { mutableStateOf(false) }
    var currentActions by remember(actions) { mutableStateOf(actions) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "More actions",
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = { isReordering = !isReordering }) {
                Text(
                    text = if (isReordering) "Done" else "Reorder",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(currentActions, key = { it.name }) { action ->
                val index = currentActions.indexOf(action)
                Surface(
                    onClick = {
                        if (!isReordering) {
                            onSelect(action)
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isReordering) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (index > 0) {
                                    IconButton(
                                        onClick = {
                                            val reordered = currentActions.toMutableList()
                                            val temp = reordered.removeAt(index)
                                            reordered.add(index - 1, temp)
                                            currentActions = reordered
                                            onReorderActions?.invoke(reordered)
                                        },
                                        modifier = Modifier.size(22.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                            contentDescription = "Move left",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (index < currentActions.size - 1) {
                                    IconButton(
                                        onClick = {
                                            val reordered = currentActions.toMutableList()
                                            val temp = reordered.removeAt(index)
                                            reordered.add(index + 1, temp)
                                            currentActions = reordered
                                            onReorderActions?.invoke(reordered)
                                        },
                                        modifier = Modifier.size(22.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = "Move right",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
