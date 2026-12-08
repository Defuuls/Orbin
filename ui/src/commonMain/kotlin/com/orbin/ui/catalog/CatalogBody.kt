package com.orbin.ui.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.ui.boards.BoardsBadge
import com.orbin.ui.boards.isolateEmbeds
import com.orbin.ui.boards.isolateLtr
import com.orbin.ui.boards.userText
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.catalog_closed
import com.orbin.ui.resources.catalog_empty_body
import com.orbin.ui.resources.catalog_files
import com.orbin.ui.resources.catalog_no_match
import com.orbin.ui.resources.catalog_search
import com.orbin.ui.resources.catalog_sticky
import com.orbin.ui.resources.ui_gif
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.resources.ui_spoiler
import com.orbin.ui.state.EmptyState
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
) {
    val metrics = CatalogMetrics
    if (rows.isEmpty()) {
        val title =
            if (noMatch) stringResource(Res.string.catalog_no_match) else stringResource(Res.string.catalog_empty_body)
        EmptyState(title, stringResource(Res.string.catalog_search), modifier)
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
            CatalogCell(row, onIntent)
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
                        .background(scheme.raised),
                )
                repeat(SKELETON_BARS) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (it == SKELETON_BARS - 1) HALF else 1f)
                            .height(OrbinMetrics.meta.line.dp)
                            .clip(RoundedCornerShape(metrics.badgeRadius.dp))
                            .background(scheme.raised),
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogCell(
    row: CatalogRow,
    onIntent: (CatalogIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val metrics = CatalogMetrics
    val replies = pluralStringResource(Res.plurals.ui_replies, row.replies, row.replies).isolateLtr()
    val files = pluralStringResource(Res.plurals.catalog_files, row.files, row.files).isolateLtr()
    val sticky = if (row.sticky) stringResource(Res.string.catalog_sticky) else null
    val closed = if (row.closed) stringResource(Res.string.catalog_closed) else null
    val spoiler = if (row.spoiler) stringResource(Res.string.ui_spoiler) else null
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
                Box(Modifier.fillMaxSize().background(scheme.raised))
            }
            StatusBadges(row, Modifier.align(Alignment.TopStart).padding(metrics.badgeInset.dp))
            MediaBadge(row, Modifier.align(Alignment.BottomEnd).padding(metrics.badgeInset.dp))
        }
        BasicText(
            text = row.title.isolateEmbeds(),
            style = roles.title.copy(color = scheme.text).userText(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(metrics.countGap.dp)) {
            Count(replies.keepWithItsUnit(), roles.figures.copy(color = scheme.muted))
            Count(files.keepWithItsUnit(), roles.figures.copy(color = scheme.muted))
        }
    }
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
        if (row.sticky) Badge(stringResource(Res.string.catalog_sticky), BadgeMark.Pin)
        if (row.closed) Badge(stringResource(Res.string.catalog_closed), BadgeMark.Lock)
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
    Badge(label, BadgeMark.None, modifier)
}

private enum class BadgeMark { None, Pin, Lock }

@Composable
private fun Count(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
) {
    BasicText(text = text, maxLines = 1, softWrap = false, style = style)
}

private fun String.keepWithItsUnit(): String = replace(' ', '\u00A0')

@Composable
private fun Badge(
    label: String,
    mark: BadgeMark,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Row(
        modifier
            .clip(RoundedCornerShape(CatalogMetrics.badgeRadius.dp))
            .background(BoardsBadge)
            .padding(horizontal = CatalogMetrics.badgeInset.dp, vertical = CatalogMetrics.badgeInset.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        when (mark) {
            BadgeMark.Pin -> PinGlyph(scheme.onMedia)
            BadgeMark.Lock -> LockGlyph(scheme.onMedia)
            BadgeMark.None -> Unit
        }
        BasicText(
            text = label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            style =
                LocalTextRoles.current.caption.copy(
                    color = scheme.onMedia,
                    letterSpacing = 0.sp,
                ),
        )
    }
}

@Composable
private fun PinGlyph(color: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(OrbinMetrics.ICON_BADGE.dp)) {
        val head = size.minDimension * PIN_HEAD
        drawCircle(color, radius = head, center = Offset(size.width / 2f, head + size.height * PIN_TOP))
        drawLine(
            color = color,
            start = Offset(size.width / 2f, head * 2f),
            end = Offset(size.width / 2f, size.height),
            strokeWidth = size.minDimension * PIN_STROKE,
        )
    }
}

@Composable
private fun LockGlyph(color: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(OrbinMetrics.ICON_BADGE.dp)) {
        val stroke = size.minDimension * PIN_STROKE
        drawArc(
            color = color,
            startAngle = LOCK_START,
            sweepAngle = LOCK_SWEEP,
            useCenter = false,
            topLeft = Offset(size.width * LOCK_INSET, 0f),
            size = Size(size.width * LOCK_BODY, size.height * LOCK_BODY),
            style = Stroke(width = stroke),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, size.height * LOCK_BODY),
            size = Size(size.width, size.height * LOCK_BODY),
            cornerRadius =
                androidx.compose.ui.geometry
                    .CornerRadius(stroke),
        )
    }
}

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

private const val PIN_HEAD = 0.22f
private const val PIN_TOP = 0.08f
private const val PIN_STROKE = 0.16f
private const val LOCK_START = 180f
private const val LOCK_SWEEP = 180f
private const val LOCK_INSET = 0.2f
private const val LOCK_BODY = 0.6f

private const val SKELETON_BARS = 3
private const val HALF = 0.6f
