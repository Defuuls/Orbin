package com.orbin.feature.downloads

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.DownloadStatus
import com.orbin.uinext.components.DownloadRow
import com.orbin.uinext.components.DownloadTags
import com.orbin.uinext.components.NextConfirmDialog
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.components.PlatformSegments
import com.orbin.uinext.screens.ReaderEmptyState
import com.orbin.uinext.tokens.ReaderSpace

/**
 * Download history on the Next language. Transfer + notifications stay with the platform download
 * manager; this screen only lists what Orbin asked for.
 *
 * Back returns to the previous screen; Clear is available from the shared app bar's overflow.
 * A supplied [bottomBar] owns its system-bottom safe inset.
 */
@Composable
fun DownloadsScreen(
    onBack: (() -> Unit)? = null,
    onDestination: ((NextDestination) -> Unit)? = null,
    viewModel: DownloadsViewModel = hiltViewModel(),
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    var showClearDialog by remember { mutableStateOf(false) }
    var librarySelected by rememberSaveable { mutableStateOf(false) }
    val clearLabel = stringResource(R.string.downloads_clear_action)
    val title = stringResource(R.string.downloads_title)

    com.orbin.uisync.theme.SyncTheme {
        Column(Modifier.fillMaxSize()) {
            com.orbin.uisync.components.SyncScaffold(
                title = title,
                modifier = Modifier.weight(1f),
                selectedDestination =
                    com.orbin.uisync.components.SyncDestination.SAVED
                        .takeIf { onDestination != null },
                onSelectDestination =
                    onDestination?.let { navigate ->
                        { dest ->
                            val nextDest =
                                when (dest) {
                                    com.orbin.uisync.components.SyncDestination.POSTS -> NextDestination.FEED
                                    com.orbin.uisync.components.SyncDestination.BOARDS -> NextDestination.BOARDS
                                    com.orbin.uisync.components.SyncDestination.SEARCH -> NextDestination.SEARCH
                                    com.orbin.uisync.components.SyncDestination.SAVED -> NextDestination.SAVED
                                    com.orbin.uisync.components.SyncDestination.SETTINGS -> NextDestination.SETTINGS
                                }
                            navigate(nextDest)
                        }
                    },
                onBack = onBack,
                actions = {
                    if (!librarySelected && downloads.isNotEmpty()) {
                        var overflowOpen by remember { mutableStateOf(false) }
                        androidx.compose.foundation.layout.Box {
                            androidx.compose.material3.IconButton(
                                onClick = { overflowOpen = true },
                                modifier =
                                    Modifier.testTag(
                                        com.orbin.uinext.components
                                            .ReaderAppBarTags.OVERFLOW,
                                    ),
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector =
                                        androidx.compose.material.icons.Icons.Outlined
                                            .MoreVert,
                                    contentDescription = "More options",
                                )
                            }
                            androidx.compose.material3.DropdownMenu(
                                expanded = overflowOpen,
                                onDismissRequest = { overflowOpen = false },
                            ) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { androidx.compose.material3.Text(clearLabel) },
                                    onClick = {
                                        overflowOpen = false
                                        showClearDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                val bottomPad =
                    androidx.compose.foundation.layout
                        .PaddingValues(bottom = innerPadding.calculateBottomPadding())
                Column(Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                    PlatformSegments(
                        labels =
                            listOf(
                                stringResource(R.string.downloads_library),
                                stringResource(R.string.downloads_transfers),
                            ),
                        selected = if (librarySelected) 0 else 1,
                        onSelect = { librarySelected = it == 0 },
                        modifier = Modifier.padding(horizontal = ReaderSpace.gutter, vertical = 8.dp),
                    )
                    if (librarySelected) {
                        SavedMediaLibraryContent()
                    } else {
                        DownloadsContent(
                            downloads = downloads,
                            // A supplied navigation bar consumes its own system-bottom safe inset.
                            bottomPad = if (bottomBar == null) bottomPad else PaddingValues(),
                            onRetry = { viewModel.retry(it) },
                        )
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
