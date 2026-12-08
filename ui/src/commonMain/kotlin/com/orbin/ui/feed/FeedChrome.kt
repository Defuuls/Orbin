package com.orbin.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.FeedSortChoice
import com.orbin.presentation.state.PartialFailure
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_actions
import com.orbin.ui.resources.feed_all
import com.orbin.ui.resources.feed_choose_boards
import com.orbin.ui.resources.feed_close
import com.orbin.ui.resources.feed_hide
import com.orbin.ui.resources.feed_hide_read
import com.orbin.ui.resources.feed_home
import com.orbin.ui.resources.feed_layout_action
import com.orbin.ui.resources.feed_most_media
import com.orbin.ui.resources.feed_most_replies
import com.orbin.ui.resources.feed_new_count
import com.orbin.ui.resources.feed_open
import com.orbin.ui.resources.feed_recent
import com.orbin.ui.resources.feed_refresh
import com.orbin.ui.resources.feed_refreshing
import com.orbin.ui.resources.feed_save
import com.orbin.ui.resources.feed_show_hidden
import com.orbin.ui.resources.feed_show_new
import com.orbin.ui.resources.feed_show_read
import com.orbin.ui.resources.feed_starred
import com.orbin.ui.resources.feed_unsave
import com.orbin.ui.resources.feed_unwatch
import com.orbin.ui.resources.feed_watch
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TABULAR_FIGURES
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Stand-in for the shared top bar. Layout and refresh use color.text. */
@Composable
internal fun FeedTopBar(
    content: FeedContent,
    refreshing: Boolean,
    onIntent: (FeedIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val title = heading(content.heading)
    val layout = stringResource(Res.string.feed_layout_action)
    val refresh = stringResource(Res.string.feed_refresh)
    Column(Modifier.fillMaxWidth().background(scheme.ground)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.TOP_BAR.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(horizontal = OrbinMetrics.SCREEN.dp)
                        .semantics { heading() },
                style = roles.header.copy(color = scheme.text),
                maxLines = 1,
            )
            FeedIconButton(FeedGlyph.grid, layout, { onIntent(FeedIntent.OpenLayout) })
            FeedIconButton(FeedGlyph.refresh, refresh, { onIntent(FeedIntent.Refresh) })
        }
        if (refreshing) {
            BasicText(
                text = stringResource(Res.string.feed_refreshing),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.EDGE.dp),
                style = roles.meta.copy(color = scheme.muted),
            )
        }
        FeedSortTabs(content, onIntent)
    }
}

/**
 * Stand-in for the shared tabs. Labels are 16 dp apart and the first starts at 16 dp.
 * Each hit rect has 8 dp of padding on a side and meets the next edge to edge.
 * A label under 32 dp grows equally on both sides until the hit rect is 48 dp.
 * The underline is the label width. Swap for OrbinTabs from #1108, which uses this geometry.
 */
@Composable
private fun FeedSortTabs(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
) {
    val selected =
        when (content.sort) {
            FeedSortChoice.Recent -> RECENT
            FeedSortChoice.Replies -> REPLIES
            FeedSortChoice.Media -> MEDIA
        }
    Row(
        Modifier
            .testTag(FeedTags.SORT)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = OrbinMetrics.TIGHT.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeedSortTab(RECENT, stringResource(Res.string.feed_recent), selected == RECENT) {
            onIntent(FeedIntent.SetSort(FeedSortChoice.Recent))
        }
        FeedSortTab(REPLIES, stringResource(Res.string.feed_most_replies), selected == REPLIES) {
            onIntent(FeedIntent.SetSort(FeedSortChoice.Replies))
        }
        FeedSortTab(MEDIA, stringResource(Res.string.feed_most_media), selected == MEDIA) {
            onIntent(FeedIntent.SetSort(FeedSortChoice.Media))
        }
    }
}

@Composable
internal fun FeedSortTab(
    id: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val underline = scheme.accent.mark
    Layout(
        content = {
            BasicText(
                text = label,
                modifier =
                    Modifier
                        .drawBehind {
                            if (!selected) return@drawBehind
                            val thickness = OrbinMetrics.TAB_INDICATOR.dp.toPx()
                            drawRect(
                                color = underline,
                                topLeft = Offset(0f, size.height - thickness),
                                size = Size(size.width, thickness),
                            )
                        }.padding(bottom = OrbinMetrics.TAB_INDICATOR.dp),
                style = roles.label.copy(color = if (selected) scheme.text else scheme.muted),
                maxLines = 1,
                softWrap = false,
            )
        },
        modifier =
            Modifier
                .testTag(FeedTags.tab(id))
                .height(OrbinMetrics.ICON_BUTTON.dp)
                .clickable(role = Role.Tab, onClick = onClick)
                .semantics { this.selected = selected },
    ) { measurables, constraints ->
        val text = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val side = OrbinMetrics.TIGHT.dp.roundToPx()
        val minHit = OrbinMetrics.TOUCH_ANDROID.dp.roundToPx()
        val width = maxOf(text.width + side * 2, minHit).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height =
            OrbinMetrics.ICON_BUTTON.dp
                .roundToPx()
                .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            text.placeRelative((width - text.width) / 2, (height - text.height) / 2)
        }
    }
}

private const val RECENT = "recent"
private const val REPLIES = "replies"
private const val MEDIA = "media"

/** Stand-in for the shared new-count pill. Stays in the feed until the chrome follow-up replaces it. */
@Composable
internal fun NewPill(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val label = pluralStringResource(Res.plurals.feed_new_count, count, count).isolateLtr()
    val action = stringResource(Res.string.feed_show_new)
    Box(
        modifier
            .testTag(FeedTags.PILL)
            .touchTarget()
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(FeedChromeMetrics.pillHeight.dp)
                .clip(RoundedCornerShape(OrbinMetrics.PILL.dp))
                .background(scheme.accent.fill)
                .padding(horizontal = OrbinMetrics.SCREEN.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                style =
                    LocalTextRoles.current.label.copy(
                        color = scheme.accent.onFill,
                        fontFeatureSettings = TABULAR_FIGURES,
                    ),
            )
        }
    }
}

@Composable
internal fun FailureBanner(
    failure: PartialFailure,
    onRetry: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        Modifier
            .testTag(FeedTags.FAILURE)
            .fillMaxWidth()
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        BasicText(text = failure.siteName, style = roles.label.copy(color = scheme.text))
        BasicText(text = failure.error.detail.text(), style = roles.body.copy(color = scheme.muted))
        failure.error.hint?.let { hint ->
            BasicText(text = hint.text(), style = roles.meta.copy(color = scheme.muted))
        }
        ChromeButton(stringResource(Res.string.ui_try_again), null, onRetry)
    }
}

@Composable
internal fun ChooseBoardsButton(onClick: () -> Unit) {
    ChromeButton(stringResource(Res.string.feed_choose_boards), FeedTags.CHOOSE, onClick)
}

/** Stand-in for the shared actions menu. */
@Composable
internal fun FeedMenu(
    post: FeedPost,
    onIntent: (FeedIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Column(
        modifier
            .testTag(FeedTags.MENU)
            .fillMaxWidth()
            .clip(RoundedCornerShape(OrbinMetrics.SHEET_RADIUS.dp))
            .background(scheme.raised)
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        BasicText(
            text = stringResource(Res.string.feed_actions),
            style = LocalTextRoles.current.header.copy(color = scheme.text),
        )
        ChromeButton(stringResource(Res.string.feed_open), null) { onIntent(FeedIntent.OpenPost(post.id)) }
        ChromeButton(
            stringResource(if (post.watched) Res.string.feed_unwatch else Res.string.feed_watch),
            null,
        ) { onIntent(FeedIntent.SetWatched(post.id, !post.watched)) }
        ChromeButton(
            stringResource(if (post.saved) Res.string.feed_unsave else Res.string.feed_save),
            null,
        ) { onIntent(FeedIntent.SetSaved(post.id, !post.saved)) }
        ChromeButton(stringResource(Res.string.feed_hide), null) { onIntent(FeedIntent.HidePost(post.id)) }
        ChromeButton(stringResource(Res.string.feed_close), null) { onIntent(FeedIntent.DismissMenu) }
    }
}

@Composable
internal fun HiddenRow(
    content: FeedContent,
    onIntent: (FeedIntent) -> Unit,
) {
    if (content.hiddenCount == 0 && !content.hideRead) return
    Row(horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
        if (content.hiddenCount > 0) {
            ChromeButton(stringResource(Res.string.feed_show_hidden), null) { onIntent(FeedIntent.ToggleHidden) }
        }
        ChromeButton(
            stringResource(if (content.hideRead) Res.string.feed_show_read else Res.string.feed_hide_read),
            null,
        ) { onIntent(FeedIntent.SetHideRead(!content.hideRead)) }
    }
}

/** Stand-in for the shared text button. The label stays violetText. */
@Composable
internal fun ChromeButton(
    label: String,
    tag: String?,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    BasicText(
        text = label,
        modifier =
            Modifier
                .touchTarget()
                .clickable(role = Role.Button, onClick = onClick)
                .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .padding(horizontal = OrbinMetrics.INSET.dp),
        style = LocalTextRoles.current.label.copy(color = scheme.accentText),
    )
}

@Composable
internal fun heading(heading: FeedHeading): String =
    when (heading) {
        FeedHeading.Home -> stringResource(Res.string.feed_home)
        FeedHeading.Starred -> stringResource(Res.string.feed_starred)
        FeedHeading.All -> stringResource(Res.string.feed_all)
        is FeedHeading.Board -> "/${heading.code}/"
    }
