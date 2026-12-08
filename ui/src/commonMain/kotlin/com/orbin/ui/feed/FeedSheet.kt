package com.orbin.ui.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_all
import com.orbin.ui.resources.feed_card
import com.orbin.ui.resources.feed_close
import com.orbin.ui.resources.feed_compact
import com.orbin.ui.resources.feed_grid
import com.orbin.ui.resources.feed_layout_footer
import com.orbin.ui.resources.feed_layout_for
import com.orbin.ui.resources.feed_layout_for_home
import com.orbin.ui.resources.feed_layout_for_named
import com.orbin.ui.resources.feed_starred
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** Stand-in for the shared layout sheet. The close mark uses color.text. */
@Composable
internal fun LayoutSheet(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
) {
    if (!content.layoutSheet) return
    val scheme = LocalScheme.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim)
                .clickable { onIntent(FeedIntent.DismissLayout) },
        )
        FeedSheetPanel(
            content = content,
            onIntent = onIntent,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** The sheet itself, at its own height, so a golden can show every row. */
@Composable
internal fun FeedSheetPanel(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val focus = remember { FocusRequester() }
    val close = stringResource(Res.string.feed_close)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        modifier
            .testTag(FeedTags.SHEET)
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = OrbinMetrics.SHEET_RADIUS.dp, topEnd = OrbinMetrics.SHEET_RADIUS.dp))
            .background(FeedCardMetrics.sheetFill(scheme))
            .semantics { dialog() }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val dismiss = event.type == KeyEventType.KeyUp && (event.key == Key.Escape || event.key == Key.Back)
                if (dismiss) {
                    onIntent(FeedIntent.DismissLayout)
                    true
                } else {
                    false
                }
            }.padding(bottom = OrbinMetrics.SCREEN.dp),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = OrbinMetrics.TIGHT.dp)) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = OrbinMetrics.EDGE.dp)
                    .size(width = OrbinMetrics.BLOCK.dp, height = OrbinMetrics.EDGE.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                    .background(scheme.muted),
            )
            FeedIconButton(
                icon = FeedGlyph.clear,
                label = close,
                onClick = { onIntent(FeedIntent.DismissLayout) },
                modifier = Modifier.align(Alignment.TopEnd),
                tint = scheme.text,
            )
        }
        BasicText(
            text = sheetTitle(content),
            modifier = Modifier.padding(OrbinMetrics.SCREEN.dp),
            style = LocalTextRoles.current.title.copy(color = scheme.text),
        )
        LayoutChoice(FeedLayout.Card, stringResource(Res.string.feed_card), content.layout, onIntent)
        LayoutChoice(FeedLayout.Compact, stringResource(Res.string.feed_compact), content.layout, onIntent)
        LayoutChoice(FeedLayout.Grid, stringResource(Res.string.feed_grid), content.layout, onIntent)
        BasicText(
            text = stringResource(Res.string.feed_layout_footer),
            modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            style = LocalTextRoles.current.meta.copy(color = scheme.muted),
        )
    }
}

@Composable
private fun LayoutChoice(
    layout: FeedLayout,
    label: String,
    current: FeedLayout,
    onIntent: (FeedIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val selected = layout == current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.BOTTOM_NAV.dp)
            .clickable(role = Role.RadioButton) { onIntent(FeedIntent.SetLayout(layout)) }
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        Image(
            imageVector = sheetIcon(layout),
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp).testTag(FeedTags.sheetIcon(layout.name)),
            colorFilter = ColorFilter.tint(scheme.text),
        )
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = LocalTextRoles.current.label.copy(color = scheme.text),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Image(
                imageVector = FeedGlyph.check,
                contentDescription = null,
                modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
                colorFilter = ColorFilter.tint(scheme.accentText),
            )
        }
    }
}

/** Stand-in for the shared icon button. The glyph defaults to color.text. */
@Composable
internal fun FeedIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color? = null,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
            colorFilter = ColorFilter.tint(tint ?: scheme.text),
        )
    }
}

@Composable
private fun sheetTitle(content: FeedContent): String =
    when (val heading = content.heading) {
        FeedHeading.Home -> stringResource(Res.string.feed_layout_for_home)
        is FeedHeading.Board -> stringResource(Res.string.feed_layout_for, heading.code)
        FeedHeading.Starred -> stringResource(Res.string.feed_layout_for_named, stringResource(Res.string.feed_starred))
        FeedHeading.All -> stringResource(Res.string.feed_layout_for_named, stringResource(Res.string.feed_all))
    }
