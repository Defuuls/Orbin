package com.orbin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.search.SearchIntent
import com.orbin.presentation.search.SearchTab
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_selected
import com.orbin.ui.resources.search_tab_history
import com.orbin.ui.resources.search_tab_results
import com.orbin.ui.resources.search_tab_saved
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** Results, saved searches, and history. The strip is 40 dp; the hit area is the platform minimum. */
@Composable
internal fun SearchTabStrip(
    selected: SearchTab,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Row(
        modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
    ) {
        SearchTab.entries.forEach { tab ->
            SearchTabControl(tab, selected = tab == selected) {
                onIntent(SearchIntent.TabSelected(tab))
            }
        }
        Box(
            Modifier
                .weight(1f)
                .align(Alignment.Bottom)
                .height(OrbinMetrics.DIVIDER.dp)
                .background(scheme.hairline),
        )
    }
}

@Composable
private fun SearchTabControl(
    tab: SearchTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val label = tab.label()
    val description = if (selected) "$label, ${stringResource(Res.string.search_selected)}" else label
    Box(
        Modifier
            .touchTarget()
            .padding(end = OrbinMetrics.SCREEN.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(SearchTags.TAB + tab.name)
            .semantics {
                this.selected = selected
                contentDescription = description
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .width(IntrinsicSize.Max)
                .height(OrbinMetrics.TABS.dp)
                .testTag(SearchTags.TAB_VISUAL),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                BasicText(
                    label,
                    style = roles.label.copy(color = if (selected) scheme.text else scheme.muted),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(OrbinMetrics.TAB_INDICATOR.dp)
                    .background(if (selected) scheme.accent.mark else scheme.hairline),
            )
        }
    }
}

@Composable
private fun SearchTab.label(): String =
    when (this) {
        SearchTab.RESULTS -> stringResource(Res.string.search_tab_results)
        SearchTab.SAVED -> stringResource(Res.string.search_tab_saved)
        SearchTab.HISTORY -> stringResource(Res.string.search_tab_history)
    }
