package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadFileKindFilter
import com.orbin.presentation.thread.ThreadFileTile
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadMedia
import com.orbin.presentation.thread.matches
import com.orbin.ui.feed.FeedGridMetrics
import com.orbin.ui.media.MediaImage
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_files_all
import com.orbin.ui.resources.thread_files_empty
import com.orbin.ui.resources.thread_files_gifs
import com.orbin.ui.resources.thread_files_images
import com.orbin.ui.resources.thread_files_videos
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * Every file in the thread, in viewer order. A covered spoiler does not request its image.
 * A tap opens the existing viewer. Inline playback stays on the posts list, which elects one video.
 */
@Composable
internal fun ThreadFiles(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = content.files.filter { content.fileFilter.matches(it.kind) }
    val scheme = LocalScheme.current
    Column(modifier.fillMaxSize()) {
        FileFilters(
            content.fileFilter,
            onIntent,
            Modifier.fillMaxWidth().background(scheme.ground).testTag(ThreadTags.FILE_FILTERS),
        )
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(FeedGridMetrics.minCell.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().testTag(ThreadTags.FILES),
            contentPadding = PaddingValues(FeedGridMetrics.padding.dp),
            horizontalArrangement = Arrangement.spacedBy(FeedGridMetrics.gap.dp),
            verticalArrangement = Arrangement.spacedBy(FeedGridMetrics.gap.dp),
        ) {
            if (visible.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    BasicText(
                        text = stringResource(Res.string.thread_files_empty),
                        modifier = Modifier.padding(OrbinMetrics.SCREEN.dp),
                        style =
                            LocalTextRoles.current.body
                                .copy(color = LocalScheme.current.muted)
                                .userText(),
                    )
                }
            }
            items(visible, key = { it.viewerIndex }, contentType = { "file" }) { tile ->
                FileTile(tile, onIntent)
            }
        }
    }
}

@Composable
private fun FileFilters(
    selected: ThreadFileKindFilter,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.EDGE.dp),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        ThreadFileKindFilter.entries.forEach { filter ->
            FilterChip(
                label = stringResource(filter.label()),
                picked = filter == selected,
                tag = ThreadTags.filter(filter.name),
                onClick = { onIntent(ThreadIntent.SetFileFilter(filter)) },
            )
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    picked: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val shape = RoundedCornerShape(OrbinMetrics.PILL.dp)
    BasicText(
        text = label,
        modifier =
            Modifier
                .testTag(tag)
                .touchTarget()
                .border(
                    width = OrbinMetrics.CHIP_RING.dp,
                    color = if (picked) scheme.accent.mark else scheme.hairline,
                    shape = shape,
                ).semantics { selected = picked }
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = OrbinMetrics.INSET.dp),
        style = LocalTextRoles.current.label.copy(color = if (picked) scheme.accentText else scheme.text),
    )
}

@Composable
private fun FileTile(
    tile: ThreadFileTile,
    onIntent: (ThreadIntent) -> Unit,
) {
    MediaImage(
        media = tile.visual(),
        revealed = !tile.spoiler || tile.revealed,
        onReveal = { onIntent(ThreadIntent.RevealMedia(tile.postId, tile.viewerIndex)) },
        onRetry = { onIntent(ThreadIntent.RevealMedia(tile.postId, tile.viewerIndex)) },
        onClick = { onIntent(ThreadIntent.OpenMedia(tile.postId, tile.viewerIndex)) },
        modifier = Modifier.fillMaxWidth().testTag(ThreadTags.file(tile.viewerIndex)),
        cornerRadius = FeedGridMetrics.radius.dp,
    )
}

private fun ThreadFileKindFilter.label() =
    when (this) {
        ThreadFileKindFilter.All -> Res.string.thread_files_all
        ThreadFileKindFilter.Still -> Res.string.thread_files_images
        ThreadFileKindFilter.Gif -> Res.string.thread_files_gifs
        ThreadFileKindFilter.Video -> Res.string.thread_files_videos
    }

private fun ThreadFileTile.visual() =
    ThreadMedia(
        viewerIndex = viewerIndex,
        width = width,
        height = height,
        kind = kind,
        spoiler = spoiler,
        revealed = revealed,
        description = description,
        url = url,
    ).visual()
