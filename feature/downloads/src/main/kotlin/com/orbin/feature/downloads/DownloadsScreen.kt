package com.orbin.feature.downloads

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.model.Bookmark
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.DownloadStatus
import com.orbin.core.model.HistoryEntry
import com.orbin.uinext.components.DownloadRow
import com.orbin.uinext.components.DownloadTags
import com.orbin.uinext.components.NextConfirmDialog
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.screens.ReaderEmptyState
import com.orbin.uinext.tokens.OrbinType
import com.orbin.uinext.tokens.ReaderSpace

private enum class SavedHubTab {
    WATCHED,
    SAVED_THREADS,
    DOWNLOADS,
    HISTORY,
    MEDIA,
}

/**
 * Unified flat Saved hub: Watched (with unread badge), Saved threads, Downloads, History, and
 * locally saved media. Transfer + notifications stay with the platform download manager.
 *
 * Back returns to the previous screen; Clear is available from the shared app bar's overflow.
 * A supplied [bottomBar] owns its system-bottom safe inset.
 */
@Composable
fun DownloadsScreen(
    onBack: (() -> Unit)? = null,
    onDestination: ((NextDestination) -> Unit)? = null,
    onOpenThread: ((provider: String, board: String, thread: Long, title: String) -> Unit)? = null,
    viewModel: DownloadsViewModel = hiltViewModel(),
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val watchedThreads by viewModel.watchedThreads.collectAsStateWithLifecycle()
    val watchedUnreadCount by viewModel.watchedUnreadCount.collectAsStateWithLifecycle()
    val savedThreads by viewModel.savedThreads.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    var showClearDialog by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(SavedHubTab.DOWNLOADS) }
    val clearLabel = stringResource(R.string.downloads_clear_action)
    val title = stringResource(R.string.saved_hub_title)

    com.orbin.uisync.theme.ReaderTheme {
        Column(Modifier.fillMaxSize()) {
            com.orbin.uisync.components.SyncScaffold(
                title = title,
                modifier = Modifier.weight(1f),
                selectedDestination =
                    com.orbin.uisync.components.SyncDestination.SAVED
                        .takeIf { onDestination != null },
                savedBadgeCount = watchedUnreadCount,
                onSelectDestination =
                    onDestination?.let { navigate ->
                        { dest ->
                            val nextDest =
                                when (dest) {
                                    com.orbin.uisync.components.SyncDestination.HOME -> NextDestination.FEED
                                    com.orbin.uisync.components.SyncDestination.SAVED -> NextDestination.SAVED
                                    com.orbin.uisync.components.SyncDestination.SETTINGS -> NextDestination.SETTINGS
                                }
                            navigate(nextDest)
                        }
                    },
                onBack = onBack,
                actions = {
                    if (selectedTab == SavedHubTab.DOWNLOADS && downloads.isNotEmpty()) {
                        com.orbin.uisync.components.SyncOverflowMenuButton(
                            actionLabel = clearLabel,
                            onAction = { showClearDialog = true },
                            modifier =
                                Modifier.testTag(
                                    com.orbin.uinext.components
                                        .ReaderAppBarTags.OVERFLOW,
                                ),
                        )
                    }
                },
            ) { innerPadding ->
                val bottomPad = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                val effectiveBottomPad = if (bottomBar == null) bottomPad else PaddingValues()
                Column(Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                    SavedHubTabStrip(
                        selected = selectedTab,
                        watchedUnreadCount = watchedUnreadCount,
                        onSelect = { selectedTab = it },
                    )
                    when (selectedTab) {
                        SavedHubTab.WATCHED ->
                            SavedThreadsList(
                                items = watchedThreads,
                                emptyTitle = stringResource(R.string.saved_watched_empty),
                                emptyHint = stringResource(R.string.saved_watched_empty_hint),
                                bottomPad = effectiveBottomPad,
                                onOpenThread = onOpenThread,
                            )
                        SavedHubTab.SAVED_THREADS ->
                            SavedThreadsList(
                                items = savedThreads,
                                emptyTitle = stringResource(R.string.saved_threads_empty),
                                emptyHint = stringResource(R.string.saved_threads_empty_hint),
                                bottomPad = effectiveBottomPad,
                                onOpenThread = onOpenThread,
                            )
                        SavedHubTab.DOWNLOADS ->
                            DownloadsContent(
                                downloads = downloads,
                                bottomPad = effectiveBottomPad,
                                onRetry = { viewModel.retry(it) },
                            )
                        SavedHubTab.HISTORY ->
                            HistoryThreadsList(
                                items = historyEntries,
                                bottomPad = effectiveBottomPad,
                                onOpenThread = onOpenThread,
                            )
                        SavedHubTab.MEDIA -> SavedMediaLibraryContent()
                    }
                }
            }
            bottomBar?.invoke()
        }
    }

    if (showClearDialog) {
        NextConfirmDialog(
            title = stringResource(R.string.downloads_clear_dialog_title),
            message = stringResource(R.string.downloads_clear_dialog_text),
            onConfirm = {
                viewModel.clear()
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false },
        )
    }
}

@Composable
private fun SavedHubTabStrip(
    selected: SavedHubTab,
    watchedUnreadCount: Int,
    onSelect: (SavedHubTab) -> Unit,
) {
    val palette = OrbinDesignTokens.colors(dark = isSystemInDarkTheme())
    val tabs =
        listOf(
            SavedHubTab.WATCHED to stringResource(R.string.saved_tab_watched),
            SavedHubTab.SAVED_THREADS to stringResource(R.string.saved_tab_saved),
            SavedHubTab.DOWNLOADS to stringResource(R.string.saved_tab_downloads),
            SavedHubTab.HISTORY to stringResource(R.string.saved_tab_history),
            SavedHubTab.MEDIA to stringResource(R.string.saved_tab_media),
        )
    Column(Modifier.fillMaxWidth().background(Color(palette.background))) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ReaderSpace.gutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (tab, label) ->
                val isSelected = selected == tab
                val shape = RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp)
                val container = if (isSelected) Color(palette.accentFill) else Color(palette.card)
                val content = if (isSelected) Color(palette.onAccent) else Color(palette.text)
                val border = if (isSelected) Color(palette.accentFill) else Color(palette.divider)
                Row(
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(shape)
                            .background(container)
                            .border(BorderStroke(OrbinDesignTokens.HAIRLINE.dp, border), shape)
                            .clickable(role = Role.Tab) { onSelect(tab) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        color = content,
                        style = OrbinType.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    if (tab == SavedHubTab.WATCHED && watchedUnreadCount > 0) {
                        val badgeShape = RoundedCornerShape(OrbinDesignTokens.PILL_CORNER.dp)
                        val badgeBg = if (isSelected) Color(palette.onAccent) else Color(palette.accentFill)
                        val badgeFg = if (isSelected) Color(palette.accentFill) else Color(palette.onAccent)
                        Box(
                            modifier =
                                Modifier
                                    .clip(badgeShape)
                                    .background(badgeBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = watchedUnreadCount.toString(),
                                color = badgeFg,
                                style = OrbinType.footnote,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = OrbinDesignTokens.HAIRLINE.dp,
            color = Color(palette.divider),
        )
    }
}

@Composable
private fun SavedThreadsList(
    items: List<Bookmark>,
    emptyTitle: String,
    emptyHint: String,
    bottomPad: PaddingValues,
    onOpenThread: ((String, String, Long, String) -> Unit)?,
) {
    if (items.isEmpty()) {
        ReaderEmptyState(title = emptyTitle, message = emptyHint)
        return
    }
    val palette = OrbinDesignTokens.colors(dark = isSystemInDarkTheme())
    val shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = ReaderSpace.gutter,
                end = ReaderSpace.gutter,
                top = 8.dp,
                bottom = LIST_END_SPACE + bottomPad.calculateBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { "${it.key.provider.value}/${it.key.board.value}/${it.key.thread.value}" }) { bookmark ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(shape)
                        .background(Color(palette.card))
                        .border(BorderStroke(OrbinDesignTokens.HAIRLINE.dp, Color(palette.divider)), shape)
                        .clickable(enabled = onOpenThread != null, role = Role.Button) {
                            onOpenThread?.invoke(
                                bookmark.key.provider.value,
                                bookmark.key.board.value,
                                bookmark.key.thread.value,
                                bookmark.title,
                            )
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = bookmark.title.ifBlank { "/${bookmark.key.board.value}/${bookmark.key.thread.value}" },
                        color = Color(palette.text),
                        style = OrbinType.body,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${bookmark.key.provider.value} · /${bookmark.key.board.value}/",
                        color = Color(palette.textSecondary),
                        style = OrbinType.footnote,
                    )
                }
                if (bookmark.hasUnread) {
                    val badgeShape = RoundedCornerShape(OrbinDesignTokens.PILL_CORNER.dp)
                    Box(
                        modifier =
                            Modifier
                                .padding(start = 12.dp)
                                .clip(badgeShape)
                                .background(Color(palette.accentFill))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "+${bookmark.unreadCount}",
                            color = Color(palette.onAccent),
                            style = OrbinType.footnote,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryThreadsList(
    items: List<HistoryEntry>,
    bottomPad: PaddingValues,
    onOpenThread: ((String, String, Long, String) -> Unit)?,
) {
    if (items.isEmpty()) {
        ReaderEmptyState(
            title = stringResource(R.string.saved_history_empty),
            message = stringResource(R.string.saved_history_empty_hint),
        )
        return
    }
    val palette = OrbinDesignTokens.colors(dark = isSystemInDarkTheme())
    val shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = ReaderSpace.gutter,
                end = ReaderSpace.gutter,
                top = 8.dp,
                bottom = LIST_END_SPACE + bottomPad.calculateBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { "${it.key.provider.value}/${it.key.board.value}/${it.key.thread.value}" }) { entry ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(shape)
                        .background(Color(palette.card))
                        .border(BorderStroke(OrbinDesignTokens.HAIRLINE.dp, Color(palette.divider)), shape)
                        .clickable(enabled = onOpenThread != null, role = Role.Button) {
                            onOpenThread?.invoke(
                                entry.key.provider.value,
                                entry.key.board.value,
                                entry.key.thread.value,
                                entry.title,
                            )
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.title.ifBlank { "/${entry.key.board.value}/${entry.key.thread.value}" },
                    color = Color(palette.text),
                    style = OrbinType.body,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.key.provider.value} · /${entry.key.board.value}/",
                    color = Color(palette.textSecondary),
                    style = OrbinType.footnote,
                )
            }
        }
    }
}

@Composable
private fun DownloadsContent(
    downloads: List<DownloadRecord>,
    bottomPad: PaddingValues,
    onRetry: (Long) -> Unit,
) {
    if (downloads.isEmpty()) {
        ReaderEmptyState(
            title = stringResource(R.string.downloads_empty),
            message = stringResource(R.string.downloads_empty_hint),
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag(DownloadTags.LIST),
            contentPadding =
                PaddingValues(
                    start = ReaderSpace.gutter,
                    end = ReaderSpace.gutter,
                    top = 8.dp,
                    bottom = LIST_END_SPACE + bottomPad.calculateBottomPadding(),
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(downloads, key = { it.id }, contentType = { "download" }) { record ->
                DownloadRow(record = record, onRetry = { onRetry(record.id) })
            }
        }
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecord,
    onRetry: () -> Unit,
) {
    DownloadRow(
        fileName = record.fileName,
        modifier = Modifier.testTag(DownloadTags.row(record.id)),
        status = stringResource(record.status.labelRes()),
        progress = record.progressFraction,
        active = record.status.isActive,
        retryLabel = stringResource(R.string.downloads_retry_label),
        retryDescription = stringResource(R.string.downloads_retry),
        onRetry = onRetry.takeIf { record.status == DownloadStatus.FAILED },
    )
}

/** A final card remains clear of the navigation bar or system gesture area. */
private val LIST_END_SPACE = 16.dp

@StringRes
private fun DownloadStatus.labelRes(): Int =
    when (this) {
        DownloadStatus.QUEUED -> R.string.downloads_status_queued
        DownloadStatus.RUNNING -> R.string.downloads_status_running
        DownloadStatus.COMPLETED -> R.string.downloads_status_completed
        DownloadStatus.FAILED -> R.string.downloads_status_failed
    }
