package com.orbin.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.backAction
import com.orbin.ui.media.MediaImage
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.catalog_files
import com.orbin.ui.resources.ui_empty_body
import com.orbin.ui.resources.ui_empty_title
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The open thread beside the catalog, or in its place when the window is one pane. */
@Composable
internal fun CatalogThreadPane(
    row: CatalogRow?,
    onClose: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val heading = row?.title?.isolateEmbeds() ?: stringResource(Res.string.ui_empty_title)
    Column(Modifier.fillMaxSize().background(scheme.ground).testTag(CatalogTags.THREAD)) {
        OrbinTopBar(
            title = heading,
            back = backAction(onClose).copy(tag = CatalogTags.THREAD_BACK),
        )
        if (row == null) {
            Box(Modifier.weight(1f)) { CatalogDetailEmpty() }
            return@Column
        }
        var revealed by remember(row.threadId) { mutableStateOf(false) }
        val replies = pluralStringResource(Res.plurals.ui_replies, row.replies, row.replies).isolateLtr()
        val files = pluralStringResource(Res.plurals.catalog_files, row.files, row.files).isolateLtr()
        Row(
            Modifier
                .fillMaxWidth()
                .padding(OrbinMetrics.SCREEN.dp),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
        ) {
            Box(
                Modifier
                    .size(OrbinMetrics.THUMB_THREAD_OP.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.THUMB_RADIUS.dp)),
            ) {
                if (row.media != CatalogMedia.None) {
                    MediaImage(
                        media = row.visual(),
                        revealed = revealed || !row.spoiler,
                        onReveal = { revealed = true },
                        onRetry = {},
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = OrbinMetrics.THUMB_RADIUS.dp,
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(scheme.placeholder))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
                BasicText(
                    text = row.title.isolateEmbeds(),
                    modifier = Modifier.fillMaxWidth().testTag(CatalogTags.THREAD_TITLE),
                    style = roles.title.copy(color = scheme.text).userText(),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    text = replies.keepCountsTogether(),
                    maxLines = 1,
                    softWrap = false,
                    style = roles.figures.copy(color = scheme.muted),
                )
                BasicText(
                    text = files.keepCountsTogether(),
                    maxLines = 1,
                    softWrap = false,
                    style = roles.figures.copy(color = scheme.muted),
                )
                val duration = row.durationLabel
                if (duration != null) {
                    BasicText(
                        text = duration.isolateLtr(),
                        modifier = Modifier.testTag(CatalogTags.THREAD_TIME),
                        maxLines = 1,
                        softWrap = false,
                        style = roles.figures.copy(color = scheme.muted),
                    )
                }
            }
        }
    }
}

/** Detail pane when no thread is open. The list's own back still leaves the board. */
@Composable
internal fun CatalogDetailEmpty() {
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

private fun String.keepCountsTogether(): String = replace(' ', '\u00A0')
