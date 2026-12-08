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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.library.LibraryAvailability
import com.orbin.presentation.library.LibraryFileRow
import com.orbin.presentation.library.LibraryMediaKind
import com.orbin.presentation.library.LibraryThreadRow
import com.orbin.presentation.library.LibraryTransferRow
import com.orbin.presentation.library.LibraryTransferStatus
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinNewCount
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
import com.orbin.ui.resources.library_new_replies
import com.orbin.ui.resources.library_open
import com.orbin.ui.resources.library_queued
import com.orbin.ui.resources.library_remove_from_library
import com.orbin.ui.resources.library_retry
import com.orbin.ui.resources.library_running
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.appendLtrIsolated
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal fun userParagraph(value: String): AnnotatedString =
    buildAnnotatedString {
        var cursor = 0
        EMBEDDED_LTR.findAll(value).forEach { match ->
            val raw = match.value
            val kept = raw.withoutTrailingPunctuation()
            append(value.substring(cursor, match.range.first))
            if (kept.isNotEmpty()) appendLtrIsolated(kept)
            append(raw.substring(kept.length))
            cursor = match.range.last + 1
        }
        append(value.substring(cursor))
    }

private fun String.withoutTrailingPunctuation(): String {
    var end = length
    while (end > 0 && this[end - 1] in TRAILING_PUNCTUATION) {
        val keepCloser = this[end - 1] in CLOSERS && substring(0, end).bracketsBalanced()
        if (keepCloser) break
        end--
    }
    return substring(0, end)
}

private fun String.bracketsBalanced(): Boolean {
    var round = 0
    var square = 0
    var curly = 0
    var doubleQuote = 0
    var singleQuote = 0
    for (ch in this) {
        when (ch) {
            '(' -> round++
            ')' -> round--
            '[' -> square++
            ']' -> square--
            '{' -> curly++
            '}' -> curly--
            '"' -> doubleQuote++
            '\'' -> singleQuote++
        }
        if (round < 0 || square < 0 || curly < 0) return false
    }
    return round == 0 && square == 0 && curly == 0 && doubleQuote % 2 == 0 && singleQuote % 2 == 0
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
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
        ) {
            Column(
                Modifier.weight(1f).testTag(LibraryTags.TITLE_COLUMN),
                verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
            ) {
                OrbinUserText(
                    text = userParagraph(row.title),
                    modifier = Modifier.fillMaxWidth(),
                    style = LocalTextRoles.current.title,
                    color = scheme.text,
                )
                LibraryMeta(row = row, modifier = Modifier.fillMaxWidth())
            }
            OrbinIconButton(
                icon = OrbinIcons.Clear,
                label = remove,
                onClick = onRemove,
                tint = scheme.muted,
            )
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
        Column(
            Modifier.weight(1f).testTag(LibraryTags.TITLE_COLUMN),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            OrbinUserText(
                text = userParagraph(row.fileName),
                modifier = Modifier.fillMaxWidth(),
                style = LocalTextRoles.current.title,
                color = scheme.text,
            )
            BasicText(
                text = transferDetail(row),
                modifier = Modifier.fillMaxWidth(),
                style = LocalTextRoles.current.figures.copy(color = scheme.muted),
            )
        }
        if (row.status == LibraryTransferStatus.FAILED) {
            OrbinIconButton(
                icon = OrbinIcons.Refresh,
                label = retry,
                onClick = onRetry,
                modifier = Modifier.testTag(LibraryTags.retry(row.id)),
                tint = scheme.text,
            )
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
        Column(
            Modifier.weight(1f).testTag(LibraryTags.TITLE_COLUMN),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            OrbinUserText(
                text = userParagraph(row.fileName),
                modifier = Modifier.fillMaxWidth(),
                style = LocalTextRoles.current.title,
                color = scheme.text,
            )
            BasicText(
                text = time,
                modifier = Modifier.fillMaxWidth().testTag(LibraryTags.TIME),
                style = LocalTextRoles.current.figures.copy(color = scheme.muted),
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OrbinIconButton(
            icon = OrbinIcons.Clear,
            label = remove,
            onClick = onRemove,
            tint = scheme.muted,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryMeta(
    row: LibraryThreadRow,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val figures = LocalTextRoles.current.figures
    val muted = figures.copy(color = scheme.muted)
    val time = LocalLibraryTime.current.format(row.timeMillis)
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        if (row.site.isNotBlank()) {
            OrbinUserText(text = userParagraph(row.site), style = figures, color = scheme.muted)
        }
        BasicText(
            text = "/${row.boardId}/",
            style = muted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
        if (time.isNotBlank()) {
            BasicText(
                text = time.isolateLtr(),
                modifier = Modifier.testTag(LibraryTags.TIME),
                style = muted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
        availabilityLabel(row.availability)?.let { label ->
            BasicText(text = label, style = muted, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        }
        if (row.unread > 0) OrbinNewCount(row.unread)
    }
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(LocalScheme.current.hairline))
}

@Composable
private fun threadSpoken(row: LibraryThreadRow): String {
    val unread =
        if (row.unread > 0) {
            pluralStringResource(Res.plurals.library_new_replies, row.unread, row.unread)
        } else {
            ""
        }
    val time = LocalLibraryTime.current.format(row.timeMillis).isolateLtr()
    return listOf(row.title, row.site, "/${row.boardId}/", time, unread).filter { it.isNotBlank() }.joinToString(", ")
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

private fun LibraryMediaKind.toMediaKind(): MediaKind =
    when (this) {
        LibraryMediaKind.STILL, LibraryMediaKind.OTHER -> MediaKind.Still
        LibraryMediaKind.GIF -> MediaKind.Gif
        LibraryMediaKind.VIDEO -> MediaKind.Video
    }

private const val PERCENT = 100
private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
private val CLOSERS = setOf(')', ']', '}', '"', '\'')
private val EMBEDDED_LTR = Regex("""https?://\S+|>>>?/[A-Za-z0-9]+/\d+|>>\d+""")
