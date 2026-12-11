package com.orbin.ui.root

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabFlags
import com.orbin.presentation.nav.TabScreen
import com.orbin.presentation.nav.screen
import com.orbin.ui.chrome.LocalRawWindow
import com.orbin.ui.chrome.OrbinBottomNav
import com.orbin.ui.chrome.OrbinSideColumn
import com.orbin.ui.chrome.SideFavorite
import com.orbin.ui.chrome.WindowChrome
import com.orbin.ui.chrome.windowChrome
import com.orbin.ui.keyboard.KeyboardMode
import com.orbin.ui.keyboard.LocalKeyboardMode
import com.orbin.ui.keyboard.LocalSideKeys
import com.orbin.ui.keyboard.SideKeys
import com.orbin.ui.theme.LocalScheme

/**
 * The app's root. A phone window keeps the four-tab bar. From 700 by 600 dp the rail or the
 * labeled sidebar replaces it. A tab whose flag is on draws [redesigned] for it. Every tab whose
 * flag is still off shares one [existing] host, told which of those tabs to show
 * ([RootTabsState.existingTab]); it is created the first time such a tab opens and keeps its own
 * place in each. [flags] must be the ones the state was built with. Tabs load the first time they
 * are opened and stay loaded while they are in [RootTabsState.visited], drawn only while selected.
 *
 * [favorites] are the reader's favourite boards, already in directory order. Choosing one selects
 * that row and leaves Boards unselected. An empty list omits the section. The rail never shows it.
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
    favorites: List<SideFavorite> = emptyList(),
    selectedFavorite: String? = null,
    onSelectFavorite: (SideFavorite) -> Unit = {},
    onClearFavorite: () -> Unit = {},
) {
    val scheme = LocalScheme.current
    val existingTab = state.existingTab
    val selectTab = rememberUpdatedState(onSelect)
    val selectFavorite = rememberUpdatedState(onSelectFavorite)
    val clearFavorite = rememberUpdatedState(onClearFavorite)
    val current = rememberUpdatedState(state)
    val favoriteNow = rememberUpdatedState(selectedFavorite)
    val favoriteRows = rememberUpdatedState(favorites)
    val chromeMode = remember { KeyboardMode() }
    BoxWithConstraints(modifier.fillMaxSize().background(scheme.ground).testTag(RootTags.ROOT)) {
        val chrome = windowChrome(maxWidth, maxHeight)
        val labeled = rememberUpdatedState(chrome != WindowChrome.Rail)
        val keys =
            remember {
                SideKeys { forward ->
                    chromeMode.key()
                    moveSide(
                        forward = forward,
                        labeled = labeled.value,
                        selected = current.value.selected,
                        selectedFavorite = favoriteNow.value,
                        favorites = favoriteRows.value,
                        onSelect = {
                            clearFavorite.value()
                            selectTab.value(it)
                        },
                        onSelectFavorite = { selectFavorite.value(it) },
                    )
                }
            }
        CompositionLocalProvider(
            LocalRawWindow provides DpSize(maxWidth, maxHeight),
            LocalKeyboardMode provides chromeMode,
            LocalSideKeys provides if (chrome == WindowChrome.Phone) null else keys,
        ) {
            val body = @Composable {
                TabBody(state, existingTab, flags, existing, redesigned)
            }
            if (chrome == WindowChrome.Phone) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { body() }
                    OrbinBottomNav(selected = state.selected, onSelect = onSelect, insets = insets)
                }
            } else {
                Row(
                    Modifier.fillMaxSize().pointerInput(chromeMode) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            chromeMode.touch()
                        }
                    },
                ) {
                    OrbinSideColumn(
                        chrome = chrome,
                        selected = state.selected,
                        onSelect = {
                            clearFavorite.value()
                            selectTab.value(it)
                        },
                        favorites = favorites,
                        selectedFavorite = selectedFavorite,
                        onSelectFavorite = { selectFavorite.value(it) },
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
                    ) {
                        body()
                    }
                }
            }
        }
    }
}

@Composable
private fun TabBody(
    state: RootTabsState,
    existingTab: RootTab?,
    flags: TabFlags,
    existing: @Composable (RootTab) -> Unit,
    redesigned: @Composable (RootTab) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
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
}

private fun moveSide(
    forward: Boolean,
    labeled: Boolean,
    selected: RootTab,
    selectedFavorite: String?,
    favorites: List<SideFavorite>,
    onSelect: (RootTab) -> Unit,
    onSelectFavorite: (SideFavorite) -> Unit,
) {
    val rows = if (labeled) favorites else emptyList()
    val ids = RootTab.entries.map { it.name } + rows.map { it.key }
    if (ids.isEmpty()) return
    val current = selectedFavorite ?: selected.name
    val found = ids.indexOf(current)
    val next =
        when {
            found < 0 && forward -> 0
            found < 0 -> ids.lastIndex
            else -> (found + if (forward) 1 else -1).coerceIn(ids.indices)
        }
    if (found >= 0 && next == found) return
    val id = ids[next]
    val favorite = rows.firstOrNull { it.key == id }
    if (favorite != null) onSelectFavorite(favorite) else onSelect(RootTab.valueOf(id))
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
