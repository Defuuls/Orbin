package com.orbin.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.ui.chrome.OrbinBadge
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.catalog_closed
import com.orbin.ui.resources.catalog_empty_body
import com.orbin.ui.resources.catalog_files
import com.orbin.ui.resources.catalog_no_match
import com.orbin.ui.resources.catalog_search
import com.orbin.ui.resources.catalog_spoiler
import com.orbin.ui.resources.catalog_sticky
import com.orbin.ui.resources.ui_gif
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SKELETON_CELLS = 4

@Composable
fun CatalogGrid(
    rows: List<CatalogRow>,
    noMatch: Boolean,
    onIntent: (CatalogIntent) -> Unit,
    modifier: Modifier = Modifier,
    query: String = "",
) {
    val metrics = CatalogMetrics
    if (rows.isEmpty()) {
        val title =
            if (noMatch) stringResource(Res.string.catalog_no_match) else stringResource(Res.string.catalog_empty_body)
        Column(modifier.fillMaxWidth()) {
            StateIcon(
                if (noMatch) OrbinIcons.Search else OrbinIcons.Boards,
                Modifier.padding(start = OrbinMetrics.SECTION.dp, top = OrbinMetrics.SECTION.dp),
            )
            EmptyState(title, stringResource(Res.string.catalog_search))
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(metrics.COLUMNS),
        modifier = modifier,
        contentPadding = PaddingValues(metrics.gridPadding.dp),
        horizontalArrangement = Arrangement.spacedBy(metrics.columnGap.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap.dp),
    ) {
        items(rows, key = { it.threadId }) { row ->
            CatalogCell(row, query, onIntent)
        }
    }
}

@Composable
fun CatalogSkeleton(modifier: Modifier = Modifier) {
    val metrics = CatalogMetrics
    val scheme = LocalScheme.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(metrics.COLUMNS),
        modifier = modifier.testTag(CatalogTags.SKELETON),
        contentPadding = PaddingValues(metrics.gridPadding.dp),
        horizontalArrangement = Arrangement.spacedBy(metrics.columnGap.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap.dp),
        userScrollEnabled = false,
    ) {
        items(SKELETON_CELLS) {
            Column(verticalArrangement = Arrangement.spacedBy(metrics.badgeInset.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(metrics.THUMB_WIDTH_PARTS.toFloat() / metrics.THUMB_HEIGHT_PARTS)
                        .clip(RoundedCornerShape(metrics.thumbRadius.dp))
                        .background(scheme.placeholder),
                )
                repeat(SKELETON_BARS) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (it == SKELETON_BARS - 1) HALF else 1f)
                            .height(OrbinMetrics.meta.line.dp)
                            .clip(RoundedCornerShape(metrics.badgeRadius.dp))
                            .background(scheme.placeholder),
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogCell(
    row: CatalogRow,
    query: String,
    onIntent: (CatalogIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val metrics = CatalogMetrics
    val replies = pluralStringResource(Res.plurals.ui_replies, row.replies, row.replies).isolateLtr()
    val files = pluralStringResource(Res.plurals.catalog_files, row.files, row.files).isolateLtr()
    val sticky = if (row.sticky) stringResource(Res.string.catalog_sticky) else null
    val closed = if (row.closed) stringResource(Res.string.catalog_closed) else null
    val spoiler = if (row.spoiler) stringResource(Res.string.catalog_spoiler) else null
    val described =
        listOfNotNull(row.title, replies, files, sticky, closed, row.durationLabel, spoiler).joinToString(". ")
    var revealed by remember(row.threadId) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .touchTarget()
            .testTag(CatalogTags.row(row.threadId))
            .semantics { contentDescription = described }
            .clickable(role = Role.Button) { onIntent(CatalogIntent.OpenThread(row.threadId)) },
        verticalArrangement = Arrangement.spacedBy(metrics.badgeInset.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(metrics.THUMB_WIDTH_PARTS.toFloat() / metrics.THUMB_HEIGHT_PARTS)
                .clip(RoundedCornerShape(metrics.thumbRadius.dp)),
        ) {
            if (row.media != CatalogMedia.None) {
                MediaImage(
                    media = row.visual(),
                    revealed = revealed || !row.spoiler,
                    onReveal = { revealed = true },
                    onRetry = {},
                    onClick = { onIntent(CatalogIntent.OpenThread(row.threadId)) },
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = metrics.thumbRadius.dp,
                )
            } else {
                Box(Modifier.fillMaxSize().background(scheme.placeholder))
            }
            StatusBadges(row, Modifier.align(Alignment.TopStart).padding(metrics.badgeInset.dp))
            MediaBadge(row, Modifier.align(Alignment.BottomEnd).padding(metrics.badgeInset.dp))
        }
        CatalogTitle(row.title.isolateEmbeds(), query, roles.title.copy(color = scheme.text).userText())
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(metrics.countGap.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            Count(replies.keepWithItsUnit(), roles.figures.copy(color = scheme.muted))
            Count(files.keepWithItsUnit(), roles.figures.copy(color = scheme.muted))
        }
    }
}

@Composable
private fun CatalogTitle(
    title: String,
    query: String,
    style: TextStyle,
) {
    val highlight = if (query.isBlank()) null else title.highlighting(query, LocalScheme.current.accentText)
    if (highlight == null || highlight.spanStyles.isEmpty()) {
        BasicText(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        BasicText(
            text = highlight,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun String.highlighting(
    query: String,
    match: Color,
): AnnotatedString {
    val source = this
    val ranges = query.terms().flatMap { source.occurrences(it) }.mergeTouching()
    if (ranges.isEmpty()) return AnnotatedString(source)
    return buildAnnotatedString {
        var cursor = 0
        for (range in ranges) {
            if (range.first > cursor) append(source.substring(cursor, range.first))
            withStyle(SpanStyle(color = match)) {
                append(source.substring(range.first, range.last + 1))
            }
            cursor = range.last + 1
        }
        if (cursor < source.length) append(source.substring(cursor))
    }
}

private fun String.terms(): List<String> = trim().split(HIGHLIGHT_SPACE).filter { it.isNotEmpty() }

private fun String.occurrences(term: String): List<IntRange> {
    val found = ArrayList<IntRange>()
    var start = 0
    while (start < length) {
        val index = indexOf(term, start, ignoreCase = true)
        if (index < 0) return found
        found += index until index + term.length
        start = index + term.length
    }
    return found
}

private fun List<IntRange>.mergeTouching(): List<IntRange> {
    val merged = ArrayList<IntRange>()
    for (range in sortedBy { it.first }) {
        val current = merged.lastOrNull()
        if (current != null && range.first <= current.last + 1) {
            merged[merged.lastIndex] = current.first..maxOf(current.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}

@Composable
private fun StatusBadges(
    row: CatalogRow,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(CatalogMetrics.badgeInset.dp),
        verticalArrangement = Arrangement.spacedBy(CatalogMetrics.badgeInset.dp),
    ) {
        if (row.sticky) OrbinBadge(stringResource(Res.string.catalog_sticky))
        if (row.closed) OrbinBadge(stringResource(Res.string.catalog_closed))
    }
}

@Composable
private fun MediaBadge(
    row: CatalogRow,
    modifier: Modifier = Modifier,
) {
    val label =
        when {
            row.spoiler || row.media == CatalogMedia.None || row.media == CatalogMedia.Still -> return
            row.media == CatalogMedia.Gif -> stringResource(Res.string.ui_gif)
            else -> row.durationLabel?.isolateLtr()
        } ?: return
    OrbinBadge(label, modifier)
}

@Composable
private fun Count(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
) {
    BasicText(text = text, maxLines = 1, softWrap = false, style = style)
}

private fun String.keepWithItsUnit(): String = replace(' ', '\u00A0')

private fun CatalogRow.visual(): MediaVisual =
    MediaVisual(
        width = mediaWidth.coerceAtLeast(1),
        height = mediaHeight.coerceAtLeast(1),
        kind =
            when (media) {
                CatalogMedia.Video -> MediaKind.Video
                CatalogMedia.Gif -> MediaKind.Gif
                CatalogMedia.Still, CatalogMedia.None -> MediaKind.Still
            },
        spoiler = spoiler,
        description = title,
        model = thumbnailUrl,
    )

private const val SKELETON_BARS = 3
private const val HALF = 0.6f
private val HIGHLIGHT_SPACE = Regex("\\s+")
