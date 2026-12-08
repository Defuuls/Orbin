package com.orbin.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.catalog_archived
import com.orbin.ui.resources.catalog_closed
import com.orbin.ui.resources.catalog_files
import com.orbin.ui.resources.catalog_no_match
import com.orbin.ui.resources.catalog_search
import com.orbin.ui.resources.catalog_sticky
import com.orbin.ui.resources.empty_no_threads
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
            if (noMatch) stringResource(Res.string.catalog_no_match) else stringResource(Res.string.empty_no_threads)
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
    val replies = pluralStringResource(Res.plurals.ui_replies, row.replies, row.replies)
    val files = pluralStringResource(Res.plurals.catalog_files, row.files, row.files)
    Column(
        Modifier
            .fillMaxWidth()
            .touchTarget()
            .testTag(CatalogTags.row(row.threadId))
            .semantics { contentDescription = "${row.title}. $replies. $files" }
            .clickable(role = Role.Button) { onIntent(CatalogIntent.OpenThread(row.threadId)) },
        verticalArrangement = Arrangement.spacedBy(metrics.badgeInset.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(metrics.THUMB_WIDTH_PARTS.toFloat() / metrics.THUMB_HEIGHT_PARTS)
                .clip(RoundedCornerShape(metrics.thumbRadius.dp)),
        ) {
            if (row.media != CatalogMedia.None && !row.spoiler) {
                MediaImage(
                    media = row.visual(),
                    revealed = true,
                    onReveal = {},
                    onRetry = {},
                    onClick = { onIntent(CatalogIntent.OpenThread(row.threadId)) },
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = metrics.thumbRadius.dp,
                )
            } else if (row.spoiler) {
                SpoilerCover()
            } else {
                Box(Modifier.fillMaxSize().background(scheme.raised))
            }
            StatusBadges(row, Modifier.align(Alignment.TopStart).padding(metrics.badgeInset.dp))
            MediaBadge(row, Modifier.align(Alignment.BottomEnd).padding(metrics.badgeInset.dp))
        }
        BasicText(
            text = row.title,
            style = roles.title.copy(color = scheme.text),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(metrics.countGap.dp)) {
            BasicText(replies, style = roles.figures.copy(color = scheme.muted))
            BasicText(files, style = roles.figures.copy(color = scheme.muted))
        }
    }
}

@Composable
private fun SpoilerCover() {
    val scheme = LocalScheme.current
    Box(
        Modifier.fillMaxSize().background(scheme.surface).testTag(CatalogTags.SPOILER),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(Res.string.ui_spoiler),
            style =
                LocalTextRoles.current.caption.copy(
                    color = scheme.text,
                    letterSpacing = OrbinMetrics.EMPHASIS_TRACKING.sp,
                ),
        )
    }
}

@Composable
private fun StatusBadges(
    row: CatalogRow,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(CatalogMetrics.badgeInset.dp)) {
        if (row.sticky) Badge(stringResource(Res.string.catalog_sticky))
        if (row.closed) Badge(stringResource(Res.string.catalog_closed))
        if (row.archived) Badge(stringResource(Res.string.catalog_archived))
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
            else -> row.durationLabel
        } ?: return
    Badge(label, modifier)
}

@Composable
private fun Badge(
    label: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    BasicText(
        text = label,
        modifier =
            modifier
                .clip(RoundedCornerShape(CatalogMetrics.badgeRadius.dp))
                .background(scheme.scrim)
                .padding(horizontal = CatalogMetrics.badgeInset.dp, vertical = CatalogMetrics.badgeInset.dp),
        style =
            LocalTextRoles.current.caption.copy(
                color = scheme.onMedia,
                letterSpacing = 0.sp,
            ),
    )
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
        spoiler = false,
        description = title,
    )

private const val SKELETON_BARS = 3
private const val HALF = 0.6f
