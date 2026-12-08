package com.orbin.ui.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.core.model.CatalogSort
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.boards.LocalMark
import com.orbin.ui.boards.MarkedStatus
import com.orbin.ui.boards.isolateEmbeds
import com.orbin.ui.boards.isolateLtr
import com.orbin.ui.boards.userText
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.boards_open_browser
import com.orbin.ui.resources.catalog_about
import com.orbin.ui.resources.catalog_back
import com.orbin.ui.resources.catalog_close_about
import com.orbin.ui.resources.catalog_close_sort
import com.orbin.ui.resources.catalog_empty_body
import com.orbin.ui.resources.catalog_empty_title
import com.orbin.ui.resources.catalog_search
import com.orbin.ui.resources.catalog_sort
import com.orbin.ui.resources.catalog_sort_az
import com.orbin.ui.resources.catalog_sort_latest
import com.orbin.ui.resources.catalog_sort_media_sub
import com.orbin.ui.resources.catalog_sort_newest
import com.orbin.ui.resources.catalog_sort_newest_sub
import com.orbin.ui.resources.catalog_sort_newest_title
import com.orbin.ui.resources.catalog_sort_oldest
import com.orbin.ui.resources.catalog_sort_recent_sub
import com.orbin.ui.resources.catalog_sort_recent_title
import com.orbin.ui.resources.catalog_sort_replies_sub
import com.orbin.ui.resources.catalog_sort_sticky_footer
import com.orbin.ui.resources.catalog_star
import com.orbin.ui.resources.catalog_tab_media
import com.orbin.ui.resources.catalog_tab_recent
import com.orbin.ui.resources.catalog_tab_replies
import com.orbin.ui.resources.catalog_threads
import com.orbin.ui.resources.catalog_threads_joiner
import com.orbin.ui.resources.catalog_unstar
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

object CatalogTags {
    const val BACK = "catalog-back"
    const val REFRESH = "catalog-refresh"
    const val SEARCH = "catalog-search"
    const val QUERY = "catalog-query"
    const val STAR = "catalog-star"
    const val MORE = "catalog-more"
    const val SORT = "catalog-sort"
    const val ROW = "catalog-tab-row"
    const val SHEET = "catalog-sort-sheet"
    const val ABOUT = "catalog-about"
    const val SKELETON = "catalog-skeleton"
    const val SPOILER = "catalog-spoiler"

    fun row(id: Long) = "catalog-row-$id"

    fun tab(name: String) = "catalog-tab-$name"

    fun option(name: String) = "catalog-option-$name"
}

/** Board catalog: header, two-column grid, badges, and the sort sheet. */
@Composable
fun CatalogContent(
    title: String,
    state: ScreenState<CatalogData>,
    onIntent: (CatalogIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val data = (state as? ScreenState.Content)?.data
    Box(modifier.fillMaxSize().background(scheme.ground)) {
        Column(Modifier.fillMaxSize()) {
            CatalogBar(data?.boardId?.value?.let { "/$it/" } ?: title, data, onIntent)
            if (data?.searching == true) {
                CatalogSearch(data.query) { onIntent(CatalogIntent.SetQuery(it)) }
            }
            if (data != null) {
                BoardHeader(data)
                SortTabs(data, onIntent)
            }
            when (state) {
                ScreenState.Loading -> CatalogSkeleton(Modifier.weight(1f))
                is ScreenState.Empty ->
                    MarkedStatus(
                        title = stringResource(Res.string.catalog_empty_title),
                        body = stringResource(Res.string.catalog_empty_body),
                        mark = LocalMark.Boards,
                    )
                is ScreenState.Failed ->
                    MarkedStatus(
                        title = state.error.title.text(),
                        body = state.error.detail.text(),
                        mark = LocalMark.Offline,
                        onRetry = { onIntent(CatalogIntent.Retry) },
                    )
                is ScreenState.Content ->
                    CatalogGrid(state.data.rows, state.data.noMatch, onIntent, Modifier.weight(1f))
            }
        }
        if (data?.sortOpen == true) {
            val closeSort = stringResource(Res.string.catalog_close_sort)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.scrim)
                    .semantics { contentDescription = closeSort }
                    .clickable(role = Role.Button) { onIntent(CatalogIntent.ToggleSort) },
            )
            SortSheet(data, onIntent, Modifier.align(Alignment.BottomCenter))
        }
        if (data?.aboutOpen == true) {
            AboutSheet(data, Modifier.align(Alignment.BottomCenter)) { onIntent(CatalogIntent.ToggleAbout) }
        }
    }
}

@Composable
private fun CatalogBar(
    title: String,
    data: CatalogData?,
    onIntent: (CatalogIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        Modifier.fillMaxWidth().height(CatalogMetrics.topBar.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(stringResource(Res.string.catalog_back), "‹", CatalogTags.BACK) { onIntent(CatalogIntent.Back) }
        BasicText(title, Modifier.weight(1f), roles.header.copy(color = scheme.text), maxLines = 1)
        BarButton(stringResource(Res.string.catalog_search), "⌕", CatalogTags.SEARCH) {
            onIntent(CatalogIntent.ToggleSearch)
        }
        BarButton(
            stringResource(if (data?.favorite == true) Res.string.catalog_unstar else Res.string.catalog_star),
            if (data?.favorite == true) "★" else "☆",
            CatalogTags.STAR,
        ) { onIntent(CatalogIntent.StarBoard) }
        BarButton(stringResource(Res.string.boards_open_browser), "···", CatalogTags.MORE) {
            onIntent(CatalogIntent.OpenInBrowser)
        }
    }
}

@Composable
private fun BoardHeader(data: CatalogData) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val metrics = CatalogMetrics
    val threads =
        pluralStringResource(Res.plurals.catalog_threads, data.threadCount, data.threadCount).isolateLtr()
    val sub = stringResource(Res.string.catalog_threads_joiner, data.siteName, threads)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = metrics.header.dp)
            .padding(horizontal = metrics.headerPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.headerGap.dp),
    ) {
        Box(
            Modifier
                .size(metrics.leading.dp)
                .clip(RoundedCornerShape(metrics.thumbRadius.dp))
                .background(scheme.raised),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = data.boardId.value,
                style = roles.caption.copy(color = scheme.accentText),
                maxLines = 1,
            )
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                text = data.title.isolateEmbeds(),
                style = roles.title.copy(color = scheme.text).userText(),
                maxLines = 1,
            )
            BasicText(sub, style = roles.meta.copy(color = scheme.muted), maxLines = 1)
        }
    }
}

@Composable
private fun SortTabs(
    data: CatalogData,
    onIntent: (CatalogIntent) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(CatalogMetrics.tabHit.dp).testTag(CatalogTags.ROW),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            data.sorts.forEach { sort ->
                val label = sort.readerLabel()
                SortTab(label, data.sort == sort, CatalogTags.tab(sort.name)) {
                    onIntent(CatalogIntent.SetSort(sort))
                }
            }
        }
        SortButton { onIntent(CatalogIntent.ToggleSort) }
    }
}

@Composable
private fun SortTab(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .height(CatalogMetrics.tabHit.dp)
            .touchTarget()
            .testTag(tag)
            .semantics {
                contentDescription = label
                this.selected = selected
            }.clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = CatalogMetrics.headerGap.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Box(Modifier.height(CatalogMetrics.tabs.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BasicText(
                text = label,
                style = LocalTextRoles.current.label.copy(color = if (selected) scheme.text else scheme.muted),
                maxLines = 1,
                softWrap = false,
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(CatalogMetrics.tabIndicator.dp)
                    .background(if (selected) scheme.accent.mark else scheme.ground),
            )
        }
    }
}

@Composable
private fun SortSheet(
    data: CatalogData,
    onIntent: (CatalogIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val options =
        listOf(
            CatalogSort.BUMP_ORDER to Res.string.catalog_sort_recent_title to Res.string.catalog_sort_recent_sub,
            CatalogSort.REPLY_COUNT to Res.string.catalog_tab_replies to Res.string.catalog_sort_replies_sub,
            CatalogSort.IMAGE_COUNT to Res.string.catalog_tab_media to Res.string.catalog_sort_media_sub,
            CatalogSort.CREATION_DATE to Res.string.catalog_sort_newest_title to Res.string.catalog_sort_newest_sub,
        )
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = CatalogMetrics.sheetRadius.dp, topEnd = CatalogMetrics.sheetRadius.dp))
            .background(if (scheme.dark) scheme.raised else scheme.surface)
            .testTag(CatalogTags.SHEET)
            .padding(bottom = CatalogMetrics.gridPadding.dp),
    ) {
        options.forEach { (pair, sub) ->
            val (sort, title) = pair
            if (sort !in data.sorts) return@forEach
            val selected = data.sort == sort
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CatalogMetrics.sheetRow.dp)
                    .touchTarget()
                    .testTag(CatalogTags.option(sort.name))
                    .clickable(role = Role.Button) {
                        onIntent(CatalogIntent.SetSort(sort))
                        onIntent(CatalogIntent.ToggleSort)
                    }.padding(horizontal = CatalogMetrics.headerPadding.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText(stringResource(title), style = roles.title.copy(color = scheme.text))
                    BasicText(stringResource(sub), style = roles.meta.copy(color = scheme.muted))
                }
                if (selected) {
                    BasicText("✓", style = roles.title.copy(color = scheme.accentText))
                }
            }
        }
        BasicText(
            stringResource(Res.string.catalog_sort_sticky_footer),
            Modifier.padding(horizontal = CatalogMetrics.headerPadding.dp, vertical = CatalogMetrics.badgeInset.dp),
            roles.meta.copy(color = scheme.muted),
        )
    }
}

@Composable
private fun AboutSheet(
    data: CatalogData,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    val scheme = LocalScheme.current
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = CatalogMetrics.header.dp * HEADER_LINES)
            .clip(RoundedCornerShape(topStart = CatalogMetrics.sheetRadius.dp, topEnd = CatalogMetrics.sheetRadius.dp))
            .background(if (scheme.dark) scheme.raised else scheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(CatalogMetrics.headerPadding.dp),
        verticalArrangement = Arrangement.spacedBy(CatalogMetrics.badgeInset.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                stringResource(Res.string.catalog_about),
                Modifier.weight(1f),
                LocalTextRoles.current.header.copy(color = scheme.text),
            )
            BarButton(stringResource(Res.string.catalog_close_about), "×", CatalogTags.ABOUT, onClose)
        }
        if (data.description.isNotBlank()) {
            BasicText(
                data.description.isolateEmbeds(),
                style =
                    LocalTextRoles.current.body
                        .copy(color = scheme.text)
                        .userText(),
            )
        }
    }
}

@Composable
private fun SortButton(onClick: () -> Unit) {
    val label = stringResource(Res.string.catalog_sort)
    Box(
        Modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .touchTarget()
            .testTag(CatalogTags.SORT)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SortGlyph(LocalScheme.current.text)
    }
}

@Composable
private fun SortGlyph(color: Color) {
    Canvas(Modifier.size(OrbinMetrics.ICON_DEFAULT.dp)) {
        val radius = CornerRadius(size.minDimension * SORT_CORNER)
        listOf(SORT_WIDE to SORT_TOP, SORT_MID_W to SORT_MID, SORT_NARROW to SORT_LOW).forEach { (width, top) ->
            drawRoundRect(
                color,
                topLeft = Offset(size.width * SORT_INSET, size.height * top),
                size = Size(size.width * width, size.height * SORT_THICK),
                cornerRadius = radius,
            )
        }
    }
}

private const val SORT_CORNER = 0.08f
private const val SORT_INSET = 0.16f
private const val SORT_WIDE = 0.68f
private const val SORT_MID_W = 0.5f
private const val SORT_NARROW = 0.32f
private const val SORT_TOP = 0.22f
private const val SORT_MID = 0.45f
private const val SORT_LOW = 0.68f
private const val SORT_THICK = 0.1f

@Composable
private fun CatalogSearch(
    query: String,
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
                .testTag(CatalogTags.QUERY)
                .clip(RoundedCornerShape(percent = 50))
                .background(scheme.raised)
                .padding(horizontal = CatalogMetrics.headerPadding.dp),
        decorator =
            TextFieldDecorator { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        BasicText(label, style = LocalTextRoles.current.body.copy(color = scheme.muted))
                    }
                    inner()
                }
            },
    )
}

@Composable
private fun BarButton(
    label: String,
    mark: String,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(CatalogMetrics.icon.dp)
            .touchTarget()
            .testTag(tag)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(mark, style = LocalTextRoles.current.title.copy(color = LocalScheme.current.accentText))
    }
}

private const val HEADER_LINES = 8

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
