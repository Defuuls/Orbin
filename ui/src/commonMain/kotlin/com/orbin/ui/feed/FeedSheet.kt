package com.orbin.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinSheet
import com.orbin.ui.chrome.OrbinSheetRow
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_all
import com.orbin.ui.resources.feed_card
import com.orbin.ui.resources.feed_compact
import com.orbin.ui.resources.feed_grid
import com.orbin.ui.resources.feed_layout_footer
import com.orbin.ui.resources.feed_layout_for
import com.orbin.ui.resources.feed_layout_for_home
import com.orbin.ui.resources.feed_layout_for_named
import com.orbin.ui.resources.feed_starred
import com.orbin.ui.resources.immersive_name
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LayoutSheet(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
    showImmersive: Boolean = false,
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
            showImmersive = showImmersive,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** The shared sheet at its own height, so a golden can show every row. */
@Composable
internal fun FeedSheetPanel(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
    modifier: Modifier = Modifier,
    showImmersive: Boolean = false,
) {
    val scheme = LocalScheme.current
    OrbinSheet(
        onDismiss = { onIntent(FeedIntent.DismissLayout) },
        modifier = modifier,
        reserveIconSlot = true,
    ) {
        BasicText(
            text = sheetTitle(content),
            modifier = Modifier.padding(OrbinMetrics.SCREEN.dp),
            style = LocalTextRoles.current.title.copy(color = scheme.text),
        )
        OrbinSheetRow(
            label = stringResource(Res.string.feed_card),
            selected = content.layout == FeedLayout.Card,
            onClick = { onIntent(FeedIntent.SetLayout(FeedLayout.Card)) },
            icon = layoutIcon(FeedLayout.Card),
        )
        OrbinSheetRow(
            label = stringResource(Res.string.feed_compact),
            selected = content.layout == FeedLayout.Compact,
            onClick = { onIntent(FeedIntent.SetLayout(FeedLayout.Compact)) },
            icon = layoutIcon(FeedLayout.Compact),
        )
        OrbinSheetRow(
            label = stringResource(Res.string.feed_grid),
            selected = content.layout == FeedLayout.Grid,
            onClick = { onIntent(FeedIntent.SetLayout(FeedLayout.Grid)) },
            icon = layoutIcon(FeedLayout.Grid),
        )
        if (showImmersive) {
            OrbinSheetRow(
                label = stringResource(Res.string.immersive_name),
                selected = false,
                onClick = { onIntent(FeedIntent.OpenImmersive) },
                icon = immersiveLayoutIcon(),
            )
        }
        BasicText(
            text = stringResource(Res.string.feed_layout_footer),
            modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            style = LocalTextRoles.current.meta.copy(color = scheme.muted),
        )
    }
}

/**
 * One full-screen card with a play mark. Private to this sheet so the immersive row
 * does not reuse the Collapse chevron, and so the shared icon set stays unchanged.
 */
internal fun immersiveLayoutIcon(): ImageVector = ImmersiveLayoutMark

@Suppress("MagicNumber")
private val ImmersiveLayoutMark: ImageVector =
    ImageVector
        .Builder(
            name = "ImmersiveLayout",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(8f, 2f)
                lineTo(16f, 2f)
                lineTo(16f, 22f)
                lineTo(8f, 22f)
                close()
                moveTo(10f, 4.5f)
                lineTo(14f, 4.5f)
                lineTo(14f, 19.5f)
                lineTo(10f, 19.5f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 9.5f)
                lineTo(14.2f, 12f)
                lineTo(11f, 14.5f)
                close()
            }
        }.build()

/** Card is a picture, Compact is stacked rows, Grid is the 2×2 tile. */
internal fun layoutIcon(layout: FeedLayout): ImageVector =
    when (layout) {
        FeedLayout.Card -> OrbinIcons.Image
        FeedLayout.Compact -> OrbinIcons.Boards
        FeedLayout.Grid -> OrbinIcons.Layout
    }

@Composable
private fun sheetTitle(content: FeedContent): String =
    when (val heading = content.heading) {
        FeedHeading.Home -> stringResource(Res.string.feed_layout_for_home)
        is FeedHeading.Board -> stringResource(Res.string.feed_layout_for, heading.code)
        FeedHeading.Starred -> stringResource(Res.string.feed_layout_for_named, stringResource(Res.string.feed_starred))
        FeedHeading.All -> stringResource(Res.string.feed_layout_for_named, stringResource(Res.string.feed_all))
    }
