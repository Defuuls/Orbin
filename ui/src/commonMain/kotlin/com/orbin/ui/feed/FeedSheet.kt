package com.orbin.ui.feed

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_card
import com.orbin.ui.resources.feed_compact
import com.orbin.ui.resources.feed_grid
import com.orbin.ui.resources.feed_immersive
import com.orbin.ui.resources.feed_layout_card_sub
import com.orbin.ui.resources.feed_layout_compact_sub
import com.orbin.ui.resources.feed_layout_footer
import com.orbin.ui.resources.feed_layout_for
import com.orbin.ui.resources.feed_layout_grid_sub
import com.orbin.ui.resources.feed_layout_immersive_sub
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LayoutSheet(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
) {
    if (!content.layoutSheet) return
    val scheme = LocalScheme.current
    val shape = RoundedCornerShape(topStart = OrbinMetrics.SHEET_RADIUS.dp, topEnd = OrbinMetrics.SHEET_RADIUS.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.scrim)
            .clickable { onIntent(FeedIntent.DismissLayout) },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .testTag(FeedTags.SHEET)
                .fillMaxWidth()
                .clip(shape)
                .background(FeedCardMetrics.sheetFill(scheme))
                .clickable(onClick = {})
                .padding(bottom = OrbinMetrics.SCREEN.dp),
        ) {
            BasicText(
                text = stringResource(Res.string.feed_layout_for, sheetBoard(content)),
                modifier = Modifier.padding(OrbinMetrics.SCREEN.dp),
                style = LocalTextRoles.current.title.copy(color = scheme.text),
            )
            SheetRow(
                stringResource(Res.string.feed_card),
                stringResource(Res.string.feed_layout_card_sub),
                content.layout == FeedLayout.Card,
            ) {
                onIntent(FeedIntent.SetLayout(FeedLayout.Card))
            }
            SheetRow(
                stringResource(Res.string.feed_compact),
                stringResource(Res.string.feed_layout_compact_sub),
                content.layout == FeedLayout.Compact,
            ) {
                onIntent(FeedIntent.SetLayout(FeedLayout.Compact))
            }
            SheetRow(
                stringResource(Res.string.feed_grid),
                stringResource(Res.string.feed_layout_grid_sub),
                content.layout == FeedLayout.Grid,
            ) {
                onIntent(FeedIntent.SetLayout(FeedLayout.Grid))
            }
            SheetRow(
                stringResource(Res.string.feed_immersive),
                stringResource(Res.string.feed_layout_immersive_sub),
                selected = false,
            ) {
                onIntent(FeedIntent.OpenImmersive)
            }
            BasicText(
                text = stringResource(Res.string.feed_layout_footer),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
                style = LocalTextRoles.current.meta.copy(color = scheme.muted),
            )
        }
    }
}

@Composable
private fun SheetRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FeedCardMetrics.sheetRow.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(FeedCardMetrics.sheetIcon.dp).padding(end = OrbinMetrics.TIGHT.dp))
        Column(Modifier.weight(1f).padding(vertical = OrbinMetrics.TIGHT.dp)) {
            BasicText(text = title, style = LocalTextRoles.current.title.copy(color = scheme.text))
            BasicText(text = subtitle, style = LocalTextRoles.current.meta.copy(color = scheme.muted))
        }
        if (selected) CheckMark()
    }
}

@Composable
private fun CheckMark() {
    val color = LocalScheme.current.accentText
    Canvas(Modifier.size(OrbinMetrics.ICON_DEFAULT.dp)) {
        val path =
            Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.5f)
                lineTo(size.width * 0.4f, size.height * 0.72f)
                lineTo(size.width * 0.8f, size.height * 0.28f)
            }
        drawPath(path, color, style = Stroke(width = OrbinMetrics.TAB_INDICATOR.dp.toPx()))
    }
}

private fun sheetBoard(content: FeedContent): String =
    when (val heading = content.heading) {
        is FeedHeading.Board -> heading.code
        else ->
            content.posts
                .firstOrNull()
                ?.board
                ?.trim('/')
                ?.ifBlank { null } ?: "home"
    }
