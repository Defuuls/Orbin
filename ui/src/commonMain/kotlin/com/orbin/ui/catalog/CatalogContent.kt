package com.orbin.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogKeys
import com.orbin.presentation.catalog.closeDetail
import com.orbin.presentation.catalog.focus
import com.orbin.presentation.catalog.move
import com.orbin.presentation.nav.ShortcutStep
import com.orbin.presentation.nav.dispatchShortcut
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.boards.BoardCodeTile
import com.orbin.ui.chrome.BarAction
import com.orbin.ui.chrome.LocalRawWindow
import com.orbin.ui.chrome.LocalWindowDirectory
import com.orbin.ui.chrome.LocalWindowId
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinSheet
import com.orbin.ui.chrome.OrbinSheetRow
import com.orbin.ui.chrome.OrbinTabSpec
import com.orbin.ui.chrome.OrbinTabs
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.OrbinTwoPane
import com.orbin.ui.chrome.backAction
import com.orbin.ui.chrome.showsTwoPanes
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.keyboard.SearchFocus
import com.orbin.ui.keyboard.bindSearchFocus
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.boards_open_browser
import com.orbin.ui.resources.catalog_about
import com.orbin.ui.resources.catalog_empty_body
import com.orbin.ui.resources.catalog_empty_title
import com.orbin.ui.resources.catalog_search
import com.orbin.ui.resources.catalog_sort
import com.orbin.ui.resources.catalog_sort_az
import com.orbin.ui.resources.catalog_sort_latest
import com.orbin.ui.resources.catalog_sort_newest
import com.orbin.ui.resources.catalog_sort_newest_title
import com.orbin.ui.resources.catalog_sort_oldest
import com.orbin.ui.resources.catalog_sort_recent_title
import com.orbin.ui.resources.catalog_sort_sticky_footer
import com.orbin.ui.resources.catalog_star
import com.orbin.ui.resources.catalog_tab_media
import com.orbin.ui.resources.catalog_tab_recent
import com.orbin.ui.resources.catalog_tab_replies
import com.orbin.ui.resources.catalog_threads
import com.orbin.ui.resources.catalog_unstar
import com.orbin.ui.resources.ui_empty_body
import com.orbin.ui.resources.ui_empty_title
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.thread.LocalRetainedThreadList
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

object CatalogTags {
    const val BACK = "catalog-back"
    const val REFRESH = "catalog-refresh"
    const val SEARCH = "catalog-search"
    const val QUERY = "catalog-query"
    const val FIELD = "catalog-field"
    const val STAR = "catalog-star"
    const val MORE = "catalog-more"
    const val SORT = "catalog-sort"
    const val ROW = "catalog-tab-row"
    const val SHEET = "catalog-sort-sheet"
    const val ABOUT = "catalog-about"
    const val SKELETON = "catalog-skeleton"
    const val SPOILER = "catalog-spoiler"
    const val GRID = "catalog-grid"
    const val THREADS = "catalog-threads"
    const val DETAIL_EMPTY = "catalog-detail-empty"

    fun row(id: Long) = "catalog-row-$id"

    fun tab(name: String) = "catalog-tab-$name"

    fun option(name: String) = "catalog-option-$name"
}

/**
 * Closes the thread open beside the catalog. The thread screen's own back calls this.
 */
val LocalCatalogDetailClose = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Board catalog: header, grid or list, badges, and the sort sheet.
 *
 * A window at least 700 dp wide and 600 dp tall shows this list beside [threadPane].
 * Tapping a row on a narrower window sends [CatalogIntent.OpenThread] so the host opens
 * that thread, instead of marking the row here. With [threadsBeside] false the list is always
 * full width and every tap goes to the host, as on a narrow window: iOS passes false while it
 * keeps the previous thread screen, which cannot sit in [threadPane].
 * The list scroll state lives here, so it survives closing the thread and a resize across
 * 700 dp. Back closes the open thread first, then leaves the board.
 * [onDetailSelection] is the open thread, or null once the pane is closed. A resize does not
 * change it, so the host can drop the thread model on close without dropping it on a resize.
 *
 * `j` and `k` move the focus ring and scroll that row into view. On a two-pane window those
 * keys also open the row beside the list. Escape closes that pane before it leaves the board.
 * Command or Ctrl+R refreshes. Command or Ctrl+L focuses search.
 */
@Composable
fun CatalogContent(
    title: String,
    state: ScreenState<CatalogData>,
    onIntent: (CatalogIntent) -> Unit,
    modifier: Modifier = Modifier,
    threadPane: @Composable (Long) -> Unit = {},
    onDetailSelection: (Long?) -> Unit = {},
    threadsBeside: Boolean = true,
) {
    val scheme = LocalScheme.current
    val data = (state as? ScreenState.Content)?.data
    var focusRaw by rememberSaveable { mutableLongStateOf(NO_SELECTION) }
    var openRaw by rememberSaveable { mutableLongStateOf(NO_SELECTION) }
    var focusToken by rememberSaveable { mutableIntStateOf(0) }
    val focusId = focusRaw.takeIf { it >= 0L }
    val selectedId = openRaw.takeIf { it >= 0L }
    val keys = CatalogKeys(focusId = focusId, openId = selectedId, focusToken = focusToken)
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val threadList = rememberSaveable(selectedId, saver = LazyListState.Saver) { LazyListState() }
    val search = remember { SearchFocus() }
    var wantSearch by remember { mutableStateOf(false) }
    val windows = LocalWindowDirectory.current
    val windowId = LocalWindowId.current
    val reduceMotion = LocalReduceMotion.current
    val apply = { next: CatalogKeys ->
        focusRaw = next.focusId ?: NO_SELECTION
        openRaw = next.openId ?: NO_SELECTION
        focusToken = next.focusToken
    }
    val closeDetail = { apply(keys.closeDetail()) }
    val leave = { onIntent(CatalogIntent.Back) }
    SideEffect {
        if (windows != null && windowId != null) windows.replaceKeys(windowId, keys)
    }
    LaunchedEffect(selectedId) { onDetailSelection(selectedId) }
    LaunchedEffect(data?.searching, wantSearch) {
        if (wantSearch && data?.searching == true) {
            search.focus()
            wantSearch = false
        }
    }
    LaunchedEffect(focusToken, data?.rows, data?.mode) {
        if (focusToken == 0) return@LaunchedEffect
        val id = focusId ?: return@LaunchedEffect
        val rows = data?.rows ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.threadId == id }
        if (index < 0) return@LaunchedEffect
        val listMode = data.mode == CatalogMode.LIST
        if (listMode) {
            if (reduceMotion) listState.scrollToItem(index) else listState.animateScrollToItem(index)
        } else if (reduceMotion) {
            gridState.scrollToItem(index)
        } else {
            gridState.animateScrollToItem(index)
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().background(scheme.ground)) {
        val raw = LocalRawWindow.current
        val twoPane = threadsBeside && showsTwoPanes(raw?.width ?: maxWidth, raw?.height ?: maxHeight)
        val rowIds = data?.rows?.map { it.threadId }.orEmpty()
        val openRow = { id: Long ->
            apply(keys.focus(id, open = twoPane))
            if (!twoPane) onIntent(CatalogIntent.OpenThread(id))
        }
        val openFile = { id: Long, fileId: String ->
            onIntent(CatalogIntent.OpenShownFile(id, fileId))
        }
        KeyboardShortcuts(
            onShortcut = { shortcut ->
                when (val step = dispatchShortcut(shortcut, detailOpen = selectedId != null, split = twoPane)) {
                    is ShortcutStep.Move -> apply(keys.move(rowIds, step.forward, step.openBeside))
                    ShortcutStep.Refresh -> onIntent(CatalogIntent.Refresh)
                    ShortcutStep.FocusSearch ->
                        if (data?.searching == true) {
                            search.focus()
                        } else {
                            wantSearch = true
                            onIntent(CatalogIntent.ToggleSearch)
                        }
                    ShortcutStep.CloseDetail -> closeDetail()
                    ShortcutStep.Back -> leave()
                    is ShortcutStep.Side -> Unit
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                CatalogPanes(
                    title = data?.boardId?.value?.let { "/$it/" } ?: title,
                    state = state,
                    onIntent = onIntent,
                    selectedId = selectedId,
                    focusedId = focusId,
                    gridState = gridState,
                    listState = listState,
                    threadList = threadList,
                    search = search,
                    closeDetail = closeDetail,
                    leave = leave,
                    openRow = openRow,
                    openFile = openFile,
                    threadPane = threadPane,
                    threadsBeside = threadsBeside,
                )
                if (data?.sortOpen == true) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(scheme.scrim)
                            .clickable(role = Role.Button) { onIntent(CatalogIntent.ToggleSort) },
                    )
                    SortSheet(data, onIntent, Modifier.align(Alignment.BottomCenter))
                }
                if (data?.aboutOpen == true) {
                    AboutSheet(data, Modifier.align(Alignment.BottomCenter)) { onIntent(CatalogIntent.ToggleAbout) }
                }
            }
        }
    }
}

@Composable
private fun CatalogPanes(
    title: String,
    state: ScreenState<CatalogData>,
    onIntent: (CatalogIntent) -> Unit,
    selectedId: Long?,
    focusedId: Long?,
    gridState: LazyGridState,
    listState: LazyListState,
    threadList: LazyListState,
    search: SearchFocus,
    closeDetail: () -> Unit,
    leave: () -> Unit,
    openRow: (Long) -> Unit,
    openFile: (Long, String) -> Unit,
    threadPane: @Composable (Long) -> Unit,
    threadsBeside: Boolean,
) {
    val list: @Composable () -> Unit = {
        CatalogColumn(
            title = title,
            state = state,
            onIntent = onIntent,
            selectedId = selectedId,
            focusedId = focusedId,
            gridState = gridState,
            listState = listState,
            search = search,
            onOpen = openRow,
            onOpenFile = openFile,
            onBack = { if (selectedId != null) closeDetail() else leave() },
        )
    }
    if (!threadsBeside) {
        list()
        return
    }
    CompositionLocalProvider(
        LocalCatalogDetailClose provides closeDetail,
        LocalRetainedThreadList provides threadList,
    ) {
        OrbinTwoPane(
            selected = selectedId != null,
            onCloseDetail = closeDetail,
            onBack = leave,
            list = list,
            detail = {
                val id = selectedId
                if (id != null) threadPane(id)
            },
            detailEmpty = { CatalogDetailEmpty() },
        )
    }
}

@Composable
private fun CatalogColumn(
    title: String,
    state: ScreenState<CatalogData>,
    onIntent: (CatalogIntent) -> Unit,
    selectedId: Long?,
    focusedId: Long?,
    gridState: LazyGridState,
    listState: LazyListState,
    search: SearchFocus,
    onOpen: (Long) -> Unit,
    onOpenFile: (Long, String) -> Unit,
    onBack: () -> Unit,
) {
    val data = (state as? ScreenState.Content)?.data
    Column(Modifier.fillMaxSize().background(LocalScheme.current.ground)) {
        CatalogBar(title, data, onIntent, onBack)
        if (data?.searching == true) {
            CatalogSearch(data.query, search) { onIntent(CatalogIntent.SetQuery(it)) }
        }
        if (data != null) {
            BoardHeader(data)
            SortTabs(data, onIntent)
        }
        when (state) {
            ScreenState.Loading -> CatalogSkeleton(Modifier.weight(1f))
            is ScreenState.Empty ->
                ScreenEmpty(
                    stringResource(Res.string.catalog_empty_title),
                    stringResource(Res.string.catalog_empty_body),
                )
            is ScreenState.Failed ->
                ErrorState(
                    title = state.error.title.text(),
                    body = state.error.detail.text(),
                    onRetry = { onIntent(CatalogIntent.Retry) },
                    icon = OrbinIcons.NoConnection,
                )
            is ScreenState.Content -> {
                val rows = state.data
                if (rows.mode == CatalogMode.LIST) {
                    CatalogList(
                        rows.rows,
                        rows.noMatch,
                        onIntent,
                        Modifier.weight(1f),
                        rows.query,
                        listState,
                        selectedId,
                        focusedId,
                        onOpen,
                        onOpenFile,
                    )
                } else {
                    CatalogGrid(
                        rows.rows,
                        rows.noMatch,
                        onIntent,
                        Modifier.weight(1f),
                        rows.query,
                        gridState,
                        selectedId,
                        focusedId,
                        onOpen,
                        onOpenFile,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenEmpty(
    title: String,
    body: String,
) {
    Column(Modifier.fillMaxWidth()) {
        StateIcon(
            OrbinIcons.Boards,
            Modifier.padding(start = OrbinMetrics.SECTION.dp, top = OrbinMetrics.SECTION.dp),
        )
        EmptyState(title, body)
    }
}

@Composable
private fun CatalogBar(
    title: String,
    data: CatalogData?,
    onIntent: (CatalogIntent) -> Unit,
    onBack: () -> Unit,
) {
    val search = stringResource(Res.string.catalog_search)
    val star = stringResource(if (data?.favorite == true) Res.string.catalog_unstar else Res.string.catalog_star)
    val browser = stringResource(Res.string.boards_open_browser)
    OrbinTopBar(
        title = title,
        back = backAction(onBack).copy(tag = CatalogTags.BACK),
        actions =
            listOf(
                BarAction(OrbinIcons.Search, search, tag = CatalogTags.SEARCH) {
                    onIntent(CatalogIntent.ToggleSearch)
                },
                BarAction(
                    icon = OrbinIcons.Save,
                    label = star,
                    secondary = data?.favorite != true,
                    tag = CatalogTags.STAR,
                    onClick = { onIntent(CatalogIntent.StarBoard) },
                ),
            ),
        overflow =
            listOf(
                BarAction(OrbinIcons.OpenExternal, browser, tag = CatalogTags.MORE) {
                    onIntent(CatalogIntent.OpenInBrowser)
                },
            ),
        overflowTag = CatalogTags.MORE,
    )
}

@Composable
private fun BoardHeader(data: CatalogData) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val metrics = CatalogMetrics
    val threads =
        pluralStringResource(Res.plurals.catalog_threads, data.threadCount, data.threadCount).isolateLtr()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = metrics.header.dp)
            .padding(horizontal = metrics.headerPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.headerGap.dp),
    ) {
        BoardCodeTile(data.boardId.value)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
            BasicText(
                text = data.title.isolateEmbeds(),
                modifier = Modifier.fillMaxWidth(),
                style = roles.title.copy(color = scheme.text).userText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
                verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
            ) {
                BasicText(data.siteName, style = roles.meta.copy(color = scheme.muted), maxLines = 1)
                BasicText(threads, style = roles.meta.copy(color = scheme.muted), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SortTabs(
    data: CatalogData,
    onIntent: (CatalogIntent) -> Unit,
) {
    val sort = stringResource(Res.string.catalog_sort)
    Row(Modifier.fillMaxWidth().testTag(CatalogTags.ROW), verticalAlignment = Alignment.Top) {
        OrbinTabs(
            tabs = data.sorts.map { OrbinTabSpec(it.name, it.readerLabel()) },
            selectedId = data.sort.name,
            onSelect = { name -> onIntent(CatalogIntent.SetSort(CatalogSort.valueOf(name))) },
            modifier = Modifier.weight(1f),
        )
        OrbinIconButton(
            icon = OrbinIcons.Sort,
            label = sort,
            onClick = { onIntent(CatalogIntent.ToggleSort) },
            modifier = Modifier.testTag(CatalogTags.SORT),
        )
    }
}

@Composable
private fun SortSheet(
    data: CatalogData,
    onIntent: (CatalogIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options =
        listOf(
            CatalogSort.BUMP_ORDER to Res.string.catalog_sort_recent_title,
            CatalogSort.REPLY_COUNT to Res.string.catalog_tab_replies,
            CatalogSort.IMAGE_COUNT to Res.string.catalog_tab_media,
            CatalogSort.CREATION_DATE to Res.string.catalog_sort_newest_title,
        )
    OrbinSheet(onDismiss = { onIntent(CatalogIntent.ToggleSort) }, modifier = modifier) {
        options.forEach { (sort, title) ->
            if (sort !in data.sorts) return@forEach
            OrbinSheetRow(
                label = stringResource(title),
                selected = data.sort == sort,
                onClick = {
                    onIntent(CatalogIntent.SetSort(sort))
                    onIntent(CatalogIntent.ToggleSort)
                },
                modifier = Modifier.testTag(CatalogTags.option(sort.name)),
            )
        }
        BasicText(
            stringResource(Res.string.catalog_sort_sticky_footer),
            Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            LocalTextRoles.current.meta.copy(color = LocalScheme.current.muted),
        )
    }
}

@Composable
private fun AboutSheet(
    data: CatalogData,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    OrbinSheet(onDismiss = onClose, modifier = modifier) {
        BasicText(
            stringResource(Res.string.catalog_about),
            style = LocalTextRoles.current.header.copy(color = LocalScheme.current.text),
        )
        if (data.description.isNotBlank()) {
            BasicText(
                data.description.isolateEmbeds(),
                modifier = Modifier.fillMaxWidth(),
                style =
                    LocalTextRoles.current.body
                        .copy(color = LocalScheme.current.text)
                        .userText(),
            )
        }
    }
}

@Composable
private fun CatalogSearch(
    query: String,
    focus: SearchFocus,
    onQuery: (String) -> Unit,
) {
    val scheme = LocalScheme.current
    val label = stringResource(Res.string.catalog_search)
    val field = rememberTextFieldState(query)
    val currentQuery by androidx.compose.runtime.rememberUpdatedState(query)
    val currentChange by androidx.compose.runtime.rememberUpdatedState(onQuery)
    androidx.compose.runtime.LaunchedEffect(query) {
        if (field.text.toString() != query) {
            field.edit { replace(0, length, query) }
        }
    }
    androidx.compose.runtime.LaunchedEffect(field) {
        androidx.compose.runtime.snapshotFlow { field.text.toString() }.collect { text ->
            if (text != currentQuery) currentChange(text)
        }
    }
    BasicTextField(
        state = field,
        textStyle =
            LocalTextRoles.current.body
                .copy(color = scheme.text)
                .userText(),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CatalogMetrics.headerPadding.dp, vertical = CatalogMetrics.badgeInset.dp)
                .heightIn(min = CatalogMetrics.field.dp)
                .touchTarget()
                .bindSearchFocus(focus)
                .testTag(CatalogTags.FIELD)
                .clip(RoundedCornerShape(percent = 50))
                .background(scheme.raised)
                .padding(horizontal = CatalogMetrics.headerPadding.dp),
        decorator =
            TextFieldDecorator { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Box(
                        Modifier.fillMaxWidth().wrapContentHeight().testTag(CatalogTags.QUERY),
                        propagateMinConstraints = true,
                    ) {
                        if (query.isEmpty()) {
                            BasicText(label, style = LocalTextRoles.current.body.copy(color = scheme.muted))
                        }
                        inner()
                    }
                }
            },
    )
}

@Composable
private fun CatalogDetailEmpty() {
    Column(
        Modifier
            .fillMaxSize()
            .background(LocalScheme.current.ground)
            .testTag(CatalogTags.DETAIL_EMPTY),
    ) {
        StateIcon(
            OrbinIcons.Chat,
            Modifier.padding(start = OrbinMetrics.SECTION.dp, top = OrbinMetrics.SECTION.dp),
        )
        EmptyState(
            title = stringResource(Res.string.ui_empty_title),
            body = stringResource(Res.string.ui_empty_body),
        )
    }
}

private const val NO_SELECTION = -1L

@Composable
private fun CatalogSort.readerLabel(): String =
    when (this) {
        CatalogSort.BUMP_ORDER -> stringResource(Res.string.catalog_tab_recent)
        CatalogSort.REPLY_COUNT -> stringResource(Res.string.catalog_tab_replies)
        CatalogSort.IMAGE_COUNT -> stringResource(Res.string.catalog_tab_media)
        CatalogSort.CREATION_DATE -> stringResource(Res.string.catalog_sort_newest)
        CatalogSort.LAST_REPLY -> stringResource(Res.string.catalog_sort_latest)
        CatalogSort.SUBJECT -> stringResource(Res.string.catalog_sort_az)
        CatalogSort.OLDEST -> stringResource(Res.string.catalog_sort_oldest)
    }
