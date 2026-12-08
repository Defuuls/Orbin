package com.orbin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.search.SavedQuery
import com.orbin.presentation.search.SearchHit
import com.orbin.presentation.search.SearchIntent
import com.orbin.ui.chrome.OrbinNewCount
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_files
import com.orbin.ui.resources.search_history_open
import com.orbin.ui.resources.search_open_result
import com.orbin.ui.resources.search_saved_header
import com.orbin.ui.resources.search_saved_open
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SearchResultList(
    rows: List<SearchHit>,
    saved: List<SavedQuery>,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxWidth()) {
        items(rows, key = { it.id }, contentType = { "search-hit" }) { hit ->
            SearchResultRow(hit) { onIntent(SearchIntent.HitOpened(hit.id)) }
        }
        if (saved.isNotEmpty()) {
            item(key = "saved-header", contentType = "search-header") { SavedHeader() }
            items(saved, key = { "saved-${it.id}" }, contentType = { "saved-search" }) { query ->
                SavedSearchRow(query) { onIntent(SearchIntent.SavedSelected(query.id)) }
            }
        }
    }
}

@Composable
internal fun SavedSearchList(
    saved: List<SavedQuery>,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxWidth()) {
        items(saved, key = { it.id }, contentType = { "saved-search" }) { query ->
            SavedSearchRow(query) { onIntent(SearchIntent.SavedSelected(query.id)) }
        }
    }
}

@Composable
internal fun HistoryList(
    queries: List<String>,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxWidth()) {
        items(queries, key = { it }, contentType = { "recent-search" }) { text ->
            PlainSearchRow(text, stringResource(Res.string.search_history_open, text)) {
                onIntent(SearchIntent.RecentSelected(text))
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    hit: SearchHit,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val layout = SearchResultsLayout
    val description = stringResource(Res.string.search_open_result, hit.title, hit.board)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = layout.ROW_MIN.dp)
            .touchTarget()
            .testTag(SearchTags.RESULT)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .background(scheme.ground),
    ) {
        Row(
            Modifier.padding(horizontal = layout.PADDING_X.dp, vertical = layout.PADDING_Y.dp),
            horizontalArrangement = Arrangement.spacedBy(layout.GAP.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ResultThumb(hit, onClick)
            Column(Modifier.weight(1f).testTag(SearchTags.TEXT)) {
                MetaLine(hit)
                BasicText(
                    hit.title.withIsolatedEmbeds(),
                    Modifier.fillMaxWidth().padding(vertical = OrbinMetrics.EDGE.dp),
                    style = roles.title.userText().copy(color = scheme.text),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                CountsLine(hit)
            }
        }
        Box(Modifier.fillMaxWidth().height(layout.DIVIDER.dp).background(scheme.hairline))
    }
}

@Composable
private fun ResultThumb(
    hit: SearchHit,
    onClick: () -> Unit,
) {
    val layout = SearchResultsLayout
    val media =
        MediaVisual(
            width = layout.THUMB,
            height = layout.THUMB,
            kind = if (hit.video) MediaKind.Video else MediaKind.Still,
            spoiler = hit.covered,
            description = hit.title,
            model = if (hit.covered) null else hit.thumbnailUrl,
        )
    MediaImage(
        media = media,
        revealed = !hit.covered,
        onReveal = onClick,
        onRetry = onClick,
        onClick = onClick,
        modifier =
            Modifier
                .size(layout.THUMB.dp)
                .then(if (hit.covered) Modifier.testTag(SearchTags.SPOILER) else Modifier),
        cornerRadius = layout.THUMB_RADIUS.dp,
    )
}

@Composable
private fun MetaLine(hit: SearchHit) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        BasicText(
            "/${hit.board}/".withIsolatedEmbeds(),
            style =
                roles.meta.userText().copy(
                    color = scheme.accentText,
                    fontWeight = FontWeight(OrbinMetrics.title.weight),
                ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
        if (hit.time.isNotBlank()) {
            BasicText(
                hit.time.isolateLtr(),
                style = roles.figures.copy(color = scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        } else if (hit.providerLabel.isNotBlank()) {
            BasicText(
                hit.providerLabel.withIsolatedEmbeds(),
                Modifier.fillMaxWidth(),
                style = roles.meta.userText().copy(color = scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

@Composable
private fun CountsLine(hit: SearchHit) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        hit.replies?.let { count ->
            BasicText(
                pluralStringResource(Res.plurals.ui_replies, count, count).isolateLtr(),
                style = roles.figures.copy(color = scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
        hit.files?.let { count ->
            BasicText(
                pluralStringResource(Res.plurals.search_files, count, count).isolateLtr(),
                style = roles.figures.copy(color = scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
        if (hit.replies == null && hit.snippet.isNotBlank()) {
            BasicText(
                hit.snippet.withIsolatedEmbeds(),
                Modifier.fillMaxWidth(),
                style = roles.meta.userText().copy(color = scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
        hit.freshCount?.let { count ->
            OrbinNewCount(count)
        }
    }
}

@Composable
private fun SavedHeader() {
    val scheme = LocalScheme.current
    BasicText(
        stringResource(Res.string.search_saved_header).uppercase(),
        Modifier.padding(
            start = OrbinMetrics.SCREEN.dp,
            end = OrbinMetrics.SCREEN.dp,
            top = OrbinMetrics.SCREEN.dp,
            bottom = OrbinMetrics.EDGE.dp,
        ),
        style =
            LocalTextRoles.current.caption.copy(
                color = scheme.muted,
                letterSpacing = OrbinMetrics.SECTION_TRACKING.sp,
            ),
    )
}

@Composable
private fun SavedSearchRow(
    query: SavedQuery,
    onClick: () -> Unit,
) {
    PlainSearchRow(query.text, stringResource(Res.string.search_saved_open, query.text), onClick)
}

@Composable
private fun PlainSearchRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(Modifier.fillMaxWidth().background(scheme.ground)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
                .touchTarget()
                .testTag(SearchTags.SAVED)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(OrbinMetrics.LEADING_ICON.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.THUMB_RADIUS.dp))
                    .background(scheme.raised),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(title.take(1).uppercase(), style = roles.label.copy(color = scheme.accentText))
            }
            BasicText(
                title.withIsolatedEmbeds(),
                Modifier.weight(1f),
                style = roles.title.userText().copy(color = scheme.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
}

private val embeddedLtr = Regex("""https?://\S+|>>\d+""")
private const val URL_TRAILING = ".,;:!?]}\"'"

/** URLs and >>N inside a user paragraph, each wrapped by [isolateLtr]. */
internal fun String.withIsolatedEmbeds(): AnnotatedString {
    val source = this
    return buildAnnotatedString {
        var cursor = 0
        for (match in embeddedLtr.findAll(source)) {
            if (match.range.first > cursor) {
                append(source.substring(cursor, match.range.first))
            }
            val raw = match.value
            val url = if (raw.startsWith(">>")) raw else raw.withoutTrailingUrlPunctuation()
            append(url.isolateLtr())
            if (url.length < raw.length) append(raw.substring(url.length))
            cursor = match.range.last + 1
        }
        if (cursor < source.length) append(source.substring(cursor))
    }
}

/** Drops .,;:!?]}"' and a trailing ')' only while ')' outnumber '('. */
private fun String.withoutTrailingUrlPunctuation(): String {
    var end = length
    while (end > 0) {
        val ch = this[end - 1]
        val head = take(end)
        val stripParen = ch == ')' && head.count { it == ')' } > head.count { it == '(' }
        if (ch !in URL_TRAILING && !stripParen) break
        end -= 1
    }
    return take(end)
}
