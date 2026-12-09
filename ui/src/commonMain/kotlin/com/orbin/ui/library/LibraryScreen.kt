package com.orbin.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.library.LibraryAvailability
import com.orbin.presentation.library.LibraryIntent
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.BarAction
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinTabSpec
import com.orbin.ui.chrome.OrbinTabs
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.backAction
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_clear
import com.orbin.ui.resources.library_files
import com.orbin.ui.resources.library_mark_all_read
import com.orbin.ui.resources.library_newest
import com.orbin.ui.resources.library_oldest
import com.orbin.ui.resources.library_refresh
import com.orbin.ui.resources.library_remove_deleted
import com.orbin.ui.resources.library_title
import com.orbin.ui.resources.library_transfers
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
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
    var selected by remember { mutableStateOf(page?.tab ?: LibraryTab.WATCHED) }
    SideEffect {
        if (page != null) selected = page.tab
    }
    val tab = page?.tab ?: selected
    val intent = rememberUpdatedState(onIntent)
    val back = rememberUpdatedState(onBack)
    val sheetOpen = page?.pendingClear == true
    KeyboardShortcuts(
        onShortcut = { shortcut ->
            ShortcutSink(
                detailOpen = sheetOpen,
                onRefresh = { intent.value(LibraryIntent.Refresh) },
                onCloseDetail = { intent.value(LibraryIntent.DismissClear) },
                onBack = { back.value?.invoke() },
            ).perform(shortcut)
        },
        modifier = modifier,
    ) {
        LibraryFrame(state, onIntent, onBack, tab) { next ->
            selected = next
        }
    }
}

@Composable
private fun LibraryFrame(
    state: ScreenState<LibraryPage>,
    onIntent: (LibraryIntent) -> Unit,
    onBack: (() -> Unit)?,
    tab: LibraryTab,
    onSelect: (LibraryTab) -> Unit,
) {
    val page = (state as? ScreenState.Content)?.data
    Column(
        Modifier
            .testTag(LibraryTags.SCREEN)
            .fillMaxSize()
            .background(LocalScheme.current.ground),
    ) {
        LibraryBar(page = page, onBack = onBack, onIntent = onIntent)
        OrbinTabs(
            tabs = LibraryTab.entries.map { OrbinTabSpec(it.name, libraryTabLabel(it)) },
            selectedId = tab.name,
            onSelect = { id ->
                val next = LibraryTab.valueOf(id)
                onSelect(next)
                onIntent(LibraryIntent.SelectTab(next))
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LibraryBody(state = state, tab = tab, onIntent = onIntent)
            if (page?.pendingClear == true) {
                LibraryClearSheet(
                    onConfirm = { onIntent(LibraryIntent.ConfirmClear) },
                    onDismiss = { onIntent(LibraryIntent.DismissClear) },
                )
            }
        }
    }
}

@Composable
private fun LibraryBar(
    page: LibraryPage?,
    onBack: (() -> Unit)?,
    onIntent: (LibraryIntent) -> Unit,
) {
    val newest = page?.newestFirst != false
    val order = stringResource(if (newest) Res.string.library_newest else Res.string.library_oldest)
    val sort =
        BarAction(OrbinIcons.Sort, order) {
            onIntent(LibraryIntent.ToggleOrder)
        }
    OrbinTopBar(
        title = stringResource(Res.string.library_title),
        back = onBack?.let { backAction(it) },
        actions = if (page == null) emptyList() else listOf(sort),
        overflow = libraryOverflow(page, onIntent),
    )
}

@Composable
private fun libraryOverflow(
    page: LibraryPage?,
    onIntent: (LibraryIntent) -> Unit,
): List<BarAction> {
    if (page == null) return emptyList()
    val bookmarkTab = page.tab == LibraryTab.WATCHED || page.tab == LibraryTab.SAVED
    val hasRows = page.threads.isNotEmpty() || page.transfers.isNotEmpty() || page.files.isNotEmpty()
    val hasDeleted = page.threads.any { it.availability == LibraryAvailability.DELETED }
    return buildList {
        add(
            BarAction(OrbinIcons.Refresh, stringResource(Res.string.library_refresh)) {
                onIntent(LibraryIntent.Refresh)
            },
        )
        if (bookmarkTab) {
            add(
                BarAction(OrbinIcons.Check, stringResource(Res.string.library_mark_all_read)) {
                    onIntent(LibraryIntent.MarkAllRead)
                },
            )
        }
        if (bookmarkTab && hasDeleted) {
            add(
                BarAction(OrbinIcons.EyeOff, stringResource(Res.string.library_remove_deleted)) {
                    onIntent(LibraryIntent.RemoveDeleted)
                },
            )
        }
        if (hasRows) {
            add(
                BarAction(OrbinIcons.Clear, stringResource(Res.string.library_clear)) {
                    onIntent(LibraryIntent.RequestClear)
                },
            )
        }
    }
}

@Composable
private fun LibraryBody(
    state: ScreenState<LibraryPage>,
    tab: LibraryTab,
    onIntent: (LibraryIntent) -> Unit,
) {
    when (state) {
        ScreenState.Loading -> SkeletonState()
        is ScreenState.Failed -> LibraryError(onRetry = { onIntent(LibraryIntent.Refresh) })
        is ScreenState.Empty -> LibraryTabEmpty(tab)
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
        LibraryTabEmpty(page.tab)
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
private fun LibraryTabEmpty(tab: LibraryTab) {
    val (title, body) = emptyCopy(tab)
    val inset = OrbinMetrics.SECTION.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        StateIcon(
            OrbinIcons.Library,
            Modifier.padding(start = inset, top = inset),
        )
        EmptyState(title = title, body = body)
    }
}

@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text = text,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        style =
            LocalTextRoles.current.meta.copy(
                color = LocalScheme.current.muted,
                letterSpacing = OrbinMetrics.SECTION_TRACKING.sp,
            ),
    )
}
