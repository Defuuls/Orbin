package com.orbin.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.library.LibraryAvailability
import com.orbin.presentation.library.LibraryFileRow
import com.orbin.presentation.library.LibraryMediaKind
import com.orbin.presentation.library.LibraryThreadRow
import com.orbin.presentation.library.LibraryTransferRow
import com.orbin.presentation.library.LibraryTransferStatus
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_archived
import com.orbin.ui.resources.library_completed
import com.orbin.ui.resources.library_deleted
import com.orbin.ui.resources.library_failed
import com.orbin.ui.resources.library_live
import com.orbin.ui.resources.library_mark_read
import com.orbin.ui.resources.library_new
import com.orbin.ui.resources.library_new_replies
import com.orbin.ui.resources.library_open
import com.orbin.ui.resources.library_queued
import com.orbin.ui.resources.library_remove_from_library
import com.orbin.ui.resources.library_retry
import com.orbin.ui.resources.library_running
import com.orbin.ui.resources.ui_meta_dot
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal data class MetaPiece(
    val text: String,
    val time: Boolean = false,
    val content: Boolean = false,
)

// TODO(follow-up): delete and call TextStyle.userText() from shared chrome.
private fun TextStyle.userText(): TextStyle = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

// TODO(follow-up): delete and call String.isolateLtr() from shared chrome.
private fun String.isolateLtr(): String = if (isEmpty()) this else "$LTR_ISOLATE_START$this$LTR_ISOLATE_END"

// TODO(follow-up): delete and use the shared AnnotatedString LTR-isolate builder.
private fun String.isolateEmbeds(): String {
    if (isEmpty()) return this
    val ranges =
        EMBEDDED_LTR
            .findAll(this)
            .map { it.range }
            .sortedBy { it.first }
            .fold(mutableListOf<IntRange>()) { kept, range ->
                if (kept.isEmpty() || range.first > kept.last().last) kept += range
                kept
            }
    if (ranges.isEmpty()) return this
    val out = StringBuilder()
    var cursor = 0
    for (range in ranges) {
        out.append(substring(cursor, range.first))
        out.append(substring(range.first, range.last + 1).isolateLtr())
        cursor = range.last + 1
    }
    out.append(substring(cursor))
    return out.toString()
}

@Composable
internal fun LibraryThreadRow(
    row: LibraryThreadRow,
    showMarkRead: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    onMarkRead: () -> Unit,
) {
    val scheme = LocalScheme.current
    val open = stringResource(Res.string.library_open)
    val remove = stringResource(Res.string.library_remove_from_library)
    val markRead = stringResource(Res.string.library_mark_read)
    val spoken = threadSpoken(row)
    val pieces = threadPieces(row)
    Column(
        Modifier
            .testTag(LibraryTags.thread(row.id))
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .touchTarget()
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics {
                contentDescription = spoken
                customActions =
                    buildList {
                        add(
                            CustomAccessibilityAction(open) {
                                onOpen()
                                true
                            },
                        )
                        add(
                            CustomAccessibilityAction(remove) {
                                onRemove()
                                true
                            },
                        )
                        if (showMarkRead) {
                            add(
                                CustomAccessibilityAction(markRead) {
                                    onMarkRead()
                                    true
                                },
                            )
                        }
                    }
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            BasicText(
                text = row.title.isolateEmbeds(),
                modifier = Modifier.fillMaxWidth(),
                style =
                    LocalTextRoles.current.title
                        .copy(color = scheme.text)
                        .userText(),
            )
            LibraryMeta(pieces = pieces, modifier = Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (row.unread > 0) NewMark()
                LibraryIconButton(icon = LibraryIcons.Clear, label = remove, onClick = onRemove)
            }
        }
        Hairline()
    }
}

@Composable
internal fun LibraryTransferRow(
    row: LibraryTransferRow,
    onRetry: () -> Unit,
) {
    val scheme = LocalScheme.current
    val retry = stringResource(Res.string.library_retry)
    val spoken = "${row.fileName}, ${transferLabel(row.status)}"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .touchTarget()
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
            .semantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
            BasicText(
                text = row.fileName.isolateEmbeds(),
                style =
                    LocalTextRoles.current.title
                        .copy(color = scheme.text)
                        .userText(),
            )
            BasicText(text = transferDetail(row), style = LocalTextRoles.current.figures.copy(color = scheme.muted))
        }
        if (row.status == LibraryTransferStatus.FAILED) {
            LibraryTextButton(label = retry, onClick = onRetry, tag = LibraryTags.retry(row.id))
        }
    }
}

@Composable
internal fun LibraryFileRow(
    row: LibraryFileRow,
    revealed: Boolean,
    onOpen: () -> Unit,
    onReveal: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = LocalScheme.current
    val open = stringResource(Res.string.library_open)
    val remove = stringResource(Res.string.library_remove_from_library)
    val sealed = row.covered && !revealed
    val time = LocalLibraryTime.current.format(row.timeMillis).isolateLtr()
    Row(
        Modifier
            .testTag(LibraryTags.file(row.id))
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
            .semantics {
                contentDescription = row.fileName
                customActions =
                    listOf(
                        CustomAccessibilityAction(open) {
                            onOpen()
                            true
                        },
                        CustomAccessibilityAction(remove) {
                            onRemove()
                            true
                        },
                    )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        MediaImage(
            media =
                MediaVisual(
                    width = row.width,
                    height = row.height,
                    kind = row.kind.toMediaKind(),
                    spoiler = row.covered,
                    description = row.fileName,
                    model = if (sealed) null else row.imageKey,
                ),
            revealed = revealed || !row.covered,
            onReveal = onReveal,
            onRetry = onReveal,
            onClick = onOpen,
            modifier = Modifier.size(OrbinMetrics.LIST_THUMB_SIZE.dp),
            cornerRadius = OrbinMetrics.LIST_THUMB_RADIUS.dp,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
            BasicText(
                text = row.fileName.isolateEmbeds(),
                style =
                    LocalTextRoles.current.title
                        .copy(color = scheme.text)
                        .userText(),
            )
            BasicText(
                text = time,
                modifier = Modifier.testTag(LibraryTags.TIME),
                style = LocalTextRoles.current.figures.copy(color = scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
        LibraryIconButton(icon = LibraryIcons.Clear, label = remove, onClick = onRemove)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryMeta(
    pieces: List<MetaPiece>,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val figures = LocalTextRoles.current.figures.copy(color = LocalScheme.current.muted)
    val dot = stringResource(Res.string.ui_meta_dot)
    FlowRow(modifier) {
        pieces.forEachIndexed { index, piece ->
            val pieceStyle = if (piece.content) figures.userText() else figures
            BasicText(
                text = if (index == 0) piece.text else dot + piece.text,
                modifier = if (piece.time) Modifier.testTag(LibraryTags.TIME) else Modifier,
                style = pieceStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
        trailing?.invoke()
    }
}

@Composable
internal fun LibraryTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_OUTLINED.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.INSET.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = LocalTextRoles.current.label.copy(color = scheme.text))
    }
}

@Composable
private fun NewMark() {
    BasicText(
        text = stringResource(Res.string.library_new),
        modifier = Modifier.padding(start = OrbinMetrics.INSET.dp),
        style = newLabelStyle(),
    )
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(LocalScheme.current.hairline))
}

@Composable
private fun threadSpoken(row: LibraryThreadRow): String {
    val dot = stringResource(Res.string.ui_meta_dot)
    val unread =
        if (row.unread > 0) {
            pluralStringResource(Res.plurals.library_new_replies, row.unread, row.unread)
        } else {
            ""
        }
    val time = LocalLibraryTime.current.format(row.timeMillis).isolateLtr()
    return listOf(row.title, row.site, "/${row.boardId}/", time, unread).filter { it.isNotBlank() }.joinToString(dot)
}

@Composable
private fun threadPieces(row: LibraryThreadRow): List<MetaPiece> {
    val time = LocalLibraryTime.current.format(row.timeMillis)
    return buildList {
        if (row.site.isNotBlank()) add(MetaPiece(row.site.isolateEmbeds(), content = true))
        add(MetaPiece("/${row.boardId}/"))
        if (time.isNotBlank()) add(MetaPiece(time.isolateLtr(), time = true))
        availabilityLabel(row.availability)?.let { add(MetaPiece(it)) }
    }
}

@Composable
private fun availabilityLabel(availability: LibraryAvailability): String? =
    when (availability) {
        LibraryAvailability.UNKNOWN -> null
        LibraryAvailability.LIVE -> stringResource(Res.string.library_live)
        LibraryAvailability.ARCHIVED -> stringResource(Res.string.library_archived)
        LibraryAvailability.DELETED -> stringResource(Res.string.library_deleted)
    }

@Composable
private fun transferLabel(status: LibraryTransferStatus): String =
    when (status) {
        LibraryTransferStatus.QUEUED -> stringResource(Res.string.library_queued)
        LibraryTransferStatus.RUNNING -> stringResource(Res.string.library_running)
        LibraryTransferStatus.COMPLETED -> stringResource(Res.string.library_completed)
        LibraryTransferStatus.FAILED -> stringResource(Res.string.library_failed)
    }

@Composable
private fun transferDetail(row: LibraryTransferRow): String {
    val label = transferLabel(row.status)
    val percent = row.progress?.let { (it * PERCENT).toInt().coerceIn(0, PERCENT) }
    return if (percent == null) label else "$label ${"$percent%".isolateLtr()}"
}

@Composable
private fun newLabelStyle(): TextStyle {
    val step = OrbinMetrics.newLabel
    return TextStyle(
        fontFamily = LocalTextRoles.current.title.fontFamily,
        fontSize = step.size.sp,
        lineHeight = step.line.sp,
        fontWeight = FontWeight(step.weight),
        letterSpacing = step.tracking.sp,
        color = LocalScheme.current.live,
    )
}

private fun LibraryMediaKind.toMediaKind(): MediaKind =
    when (this) {
        LibraryMediaKind.STILL, LibraryMediaKind.OTHER -> MediaKind.Still
        LibraryMediaKind.GIF -> MediaKind.Gif
        LibraryMediaKind.VIDEO -> MediaKind.Video
    }

private const val PERCENT = 100
private const val LTR_ISOLATE_START = "\u2066"
private const val LTR_ISOLATE_END = "\u2069"
private val EMBEDDED_LTR = Regex("""https?://\S+|>>>?/[A-Za-z0-9]+/\d+|>>\d+""")
