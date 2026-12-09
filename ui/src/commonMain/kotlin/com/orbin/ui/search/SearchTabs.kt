package com.orbin.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.orbin.presentation.search.SearchIntent
import com.orbin.presentation.search.SearchTab
import com.orbin.ui.chrome.OrbinTabSpec
import com.orbin.ui.chrome.OrbinTabs
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_tab_history
import com.orbin.ui.resources.search_tab_results
import com.orbin.ui.resources.search_tab_saved
import org.jetbrains.compose.resources.stringResource

/** Results, saved searches, and history, drawn by the shared tab strip. */
@Composable
internal fun SearchTabStrip(
    selected: SearchTab,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs =
        SearchTab.entries.map { tab ->
            OrbinTabSpec(id = tab.name, label = tab.label())
        }
    OrbinTabs(
        tabs = tabs,
        selectedId = selected.name,
        onSelect = { id ->
            val tab = SearchTab.entries.first { it.name == id }
            onIntent(SearchIntent.TabSelected(tab))
        },
        modifier = modifier,
    )
}

@Composable
private fun SearchTab.label(): String =
    when (this) {
        SearchTab.RESULTS -> stringResource(Res.string.search_tab_results)
        SearchTab.SAVED -> stringResource(Res.string.search_tab_saved)
        SearchTab.HISTORY -> stringResource(Res.string.search_tab_history)
    }
