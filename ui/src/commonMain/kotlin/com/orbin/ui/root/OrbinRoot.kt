package com.orbin.ui.root

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabFlags
import com.orbin.presentation.nav.TabScreen
import com.orbin.presentation.nav.screen
import com.orbin.ui.chrome.OrbinBottomNav
import com.orbin.ui.theme.LocalScheme

/**
 * The app's root: the selected tab above the four-tab bar.
 *
 * A tab whose flag is on draws [redesigned] for it. Every tab whose flag is still off shares one
 * [existing] host, told which of those tabs to show ([RootTabsState.existingTab]); it is created
 * the first time such a tab opens and keeps its own place in each. [flags] must be the ones the
 * state was built with. Tabs load the first time they are opened and stay
 * loaded while they are in [RootTabsState.visited], drawn only while selected.
 */
@Composable
fun OrbinRoot(
    state: RootTabsState,
    onSelect: (RootTab) -> Unit,
    existing: @Composable (RootTab) -> Unit,
    redesigned: @Composable (RootTab) -> Unit,
    modifier: Modifier = Modifier,
    flags: TabFlags = TabFlags.current,
    insets: WindowInsets = WindowInsets.navigationBars,
) {
    val scheme = LocalScheme.current
    val existingTab = state.existingTab
    Column(modifier.fillMaxSize().background(scheme.ground).testTag(RootTags.ROOT)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (existingTab != null) {
                ShownWhen(state.selected.screen(flags) == TabScreen.Existing, RootTags.EXISTING) {
                    existing(existingTab)
                }
            }
            RootTab.entries
                .filter { it in state.visited && it.screen(flags) == TabScreen.Redesigned }
                .forEach { tab ->
                    key(tab) {
                        ShownWhen(tab == state.selected, RootTags.redesigned(tab)) { redesigned(tab) }
                    }
                }
        }
        OrbinBottomNav(selected = state.selected, onSelect = onSelect, insets = insets)
    }
}

/** Keeps [content] composed, but only places (and so draws, hit-tests and exposes) it when [shown]. */
@Composable
private fun ShownWhen(
    shown: Boolean,
    tag: String,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { if (shown) placeable.place(0, 0) }
            }.testTag(tag),
    ) {
        content()
    }
}

object RootTags {
    const val ROOT = "orbin-root"
    const val EXISTING = "orbin-root-existing"

    fun redesigned(tab: RootTab): String = "orbin-root-redesigned-${tab.name}"
}
