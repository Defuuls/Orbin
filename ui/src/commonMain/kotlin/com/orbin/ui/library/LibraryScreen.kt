package com.orbin.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.library.LibraryIntent
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_back
import com.orbin.ui.resources.library_cancel
import com.orbin.ui.resources.library_clear
import com.orbin.ui.resources.library_clear_body
import com.orbin.ui.resources.library_clear_title
import com.orbin.ui.resources.library_empty_downloads_body
import com.orbin.ui.resources.library_empty_downloads_title
import com.orbin.ui.resources.library_empty_history_body
import com.orbin.ui.resources.library_empty_history_title
import com.orbin.ui.resources.library_empty_saved_body
import com.orbin.ui.resources.library_empty_saved_title
import com.orbin.ui.resources.library_empty_watched_body
import com.orbin.ui.resources.library_empty_watched_title
import com.orbin.ui.resources.library_files
import com.orbin.ui.resources.library_mark_all_read
import com.orbin.ui.resources.library_newest
import com.orbin.ui.resources.library_oldest
import com.orbin.ui.resources.library_refresh
import com.orbin.ui.resources.library_remove_deleted
import com.orbin.ui.resources.library_scroll_top
import com.orbin.ui.resources.library_title
import com.orbin.ui.resources.library_transfers
import com.orbin.ui.resources.ui_error_body
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * Library. Tabs are Watched, Saved, History and Downloads. The host owns navigation and passes
 * [state]; this function draws it and reports [LibraryIntent]s.
 */
@Composable
fun LibraryScreen(
    state: ScreenState<LibraryPage>,
    onIntent: (LibraryIntent) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val page = (state as? ScreenState.Content)?.data
    val tab = page?.tab ?: LibraryTab.WATCHED
    Column(
        modifier
            .testTag(LibraryTags.SCREEN)
            .fillMaxSize()
            .background(LocalScheme.current.ground),
    ) {
        LibraryTopBar(onBack = onBack, onScrollToTop = { onIntent(LibraryIntent.ScrollToTop) })
        if (page != null) {
            LibraryActions(page, onIntent)
        }
        LibraryTabStrip(
            selected = tab,
            watchedUnread = page?.watchedUnread ?: 0,
            onSelect = { onIntent(LibraryIntent.SelectTab(it)) },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LibraryBody(state, onIntent)
            if (page?.pendingClear == true) {
                ClearDialog(
                    onConfirm = { onIntent(LibraryIntent.ConfirmClear) },
                    onDismiss = { onIntent(LibraryIntent.DismissClear) },
                )
            }
        }
    }
}

@Composable
private fun LibraryTopBar(
    onBack: (() -> Unit)?,
    onScrollToTop: () -> Unit,
) {
    val scheme = LocalScheme.current
    val title = stringResource(Res.string.library_title)
    val scroll = stringResource(Res.string.library_scroll_top)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.TOP_BAR.dp)
            .touchTarget()
            .clickable(role = Role.Button, onClick = onScrollToTop)
            .semantics { contentDescription = scroll }
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (onBack != null) {
            LibraryTextButton(label = stringResource(Res.string.library_back), onClick = onBack)
        }
        BasicText(
            text = title,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .testTag(LibraryTags.TITLE)
                    .semantics { heading() },
            style = LocalTextRoles.current.header.copy(color = scheme.text),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryActions(
    page: LibraryPage,
    onIntent: (LibraryIntent) -> Unit,
) {
    val bookmarkTab = page.tab == LibraryTab.WATCHED || page.tab == LibraryTab.SAVED
    val hasRows = page.threads.isNotEmpty() || page.transfers.isNotEmpty() || page.files.isNotEmpty()
    val hasDeleted = page.threads.any { it.availability == com.orbin.presentation.library.LibraryAvailability.DELETED }
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = OrbinMetrics.INSET.dp),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        LibraryTextButton(
            label = stringResource(Res.string.library_refresh),
            onClick = { onIntent(LibraryIntent.Refresh) },
            tag = LibraryTags.REFRESH,
        )
        LibraryTextButton(
            label = stringResource(if (page.newestFirst) Res.string.library_newest else Res.string.library_oldest),
            onClick = { onIntent(LibraryIntent.ToggleOrder) },
            tag = LibraryTags.ORDER,
        )
        if (bookmarkTab) {
            LibraryTextButton(
                label = stringResource(Res.string.library_mark_all_read),
                onClick = { onIntent(LibraryIntent.MarkAllRead) },
                tag = LibraryTags.MARK_ALL,
            )
        }
        if (bookmarkTab && hasDeleted) {
            LibraryTextButton(
                label = stringResource(Res.string.library_remove_deleted),
                onClick = { onIntent(LibraryIntent.RemoveDeleted) },
                tag = LibraryTags.REMOVE_DELETED,
            )
        }
        if (hasRows) {
            LibraryTextButton(
                label = stringResource(Res.string.library_clear),
                onClick = { onIntent(LibraryIntent.RequestClear) },
                tag = LibraryTags.CLEAR,
            )
        }
    }
}

@Composable
private fun LibraryBody(
    state: ScreenState<LibraryPage>,
    onIntent: (LibraryIntent) -> Unit,
) {
    when (state) {
        ScreenState.Loading -> SkeletonState()
        is ScreenState.Failed ->
            ErrorState(
                message = stringResource(Res.string.ui_error_body),
                onRetry = { onIntent(LibraryIntent.Refresh) },
            )
        is ScreenState.Empty ->
            EmptyState(
                title = stringResource(Res.string.library_empty_watched_title),
                body = stringResource(Res.string.library_empty_watched_body),
            )
        is ScreenState.Content ->
            if (!state.data.ready) {
                SkeletonState()
            } else {
                LibraryLists(state.data, onIntent)
            }
    }
}

@Composable
private fun LibraryLists(
    page: LibraryPage,
    onIntent: (LibraryIntent) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(page.scrollToken) {
        if (page.scrollToken > 0) listState.scrollToItem(0)
    }
    val empty = page.threads.isEmpty() && page.transfers.isEmpty() && page.files.isEmpty()
    if (empty) {
        val (title, body) = emptyCopy(page.tab)
        EmptyState(title = title, body = body)
        return
    }
    val markRead = page.tab == LibraryTab.WATCHED || page.tab == LibraryTab.SAVED
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(page.threads, key = { it.id }, contentType = { "thread" }) { row ->
            LibraryThreadRow(
                row = row,
                showMarkRead = markRead,
                onOpen = { onIntent(LibraryIntent.OpenThread(row.id)) },
                onRemove = { onIntent(LibraryIntent.RemoveThread(row.id)) },
                onMarkRead = { onIntent(LibraryIntent.MarkRead(row.id)) },
            )
        }
        if (page.transfers.isNotEmpty()) {
            item(key = "transfers", contentType = "heading") {
                SectionLabel(stringResource(Res.string.library_transfers))
            }
            items(page.transfers, key = { "transfer-${it.id}" }, contentType = { "transfer" }) { row ->
                LibraryTransferRow(row = row, onRetry = { onIntent(LibraryIntent.RetryTransfer(row.id)) })
            }
        }
        if (page.files.isNotEmpty()) {
            item(key = "files", contentType = "heading") {
                SectionLabel(stringResource(Res.string.library_files))
            }
            items(page.files, key = { "file-${it.id}" }, contentType = { "file" }) { row ->
                LibraryFileRow(
                    row = row,
                    revealed = row.id in page.revealedFileIds,
                    onOpen = { onIntent(LibraryIntent.OpenFile(row.id)) },
                    onReveal = { onIntent(LibraryIntent.RevealFile(row.id)) },
                    onRemove = { onIntent(LibraryIntent.RemoveFile(row.id)) },
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        style =
            LocalTextRoles.current.meta.copy(
                color = LocalScheme.current.muted,
                letterSpacing = OrbinMetrics.SECTION_TRACKING.sp,
            ),
    )
}

@Composable
private fun emptyCopy(tab: LibraryTab): Pair<String, String> =
    when (tab) {
        LibraryTab.WATCHED ->
            stringResource(Res.string.library_empty_watched_title) to
                stringResource(Res.string.library_empty_watched_body)
        LibraryTab.SAVED ->
            stringResource(Res.string.library_empty_saved_title) to
                stringResource(Res.string.library_empty_saved_body)
        LibraryTab.HISTORY ->
            stringResource(Res.string.library_empty_history_title) to
                stringResource(Res.string.library_empty_history_body)
        LibraryTab.DOWNLOADS ->
            stringResource(Res.string.library_empty_downloads_title) to
                stringResource(Res.string.library_empty_downloads_body)
    }

@Composable
private fun ClearDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.scrim)
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(OrbinMetrics.SCREEN.dp)
                .fillMaxWidth()
                .background(scheme.raised)
                .padding(OrbinMetrics.SCREEN.dp)
                .clickable(enabled = false, onClick = {}),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
        ) {
            BasicText(
                text = stringResource(Res.string.library_clear_title),
                style = LocalTextRoles.current.header.copy(color = scheme.text),
            )
            BasicText(
                text = stringResource(Res.string.library_clear_body),
                style = LocalTextRoles.current.body.copy(color = scheme.muted),
            )
            LibraryTextButton(
                label = stringResource(Res.string.library_clear),
                onClick = onConfirm,
                tag = LibraryTags.CONFIRM,
            )
            LibraryTextButton(
                label = stringResource(Res.string.library_cancel),
                onClick = onDismiss,
                tag = LibraryTags.DISMISS,
            )
        }
    }
}
