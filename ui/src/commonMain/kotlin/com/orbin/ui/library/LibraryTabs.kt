package com.orbin.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.library.LibraryTab
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_downloads
import com.orbin.ui.resources.library_history
import com.orbin.ui.resources.library_saved
import com.orbin.ui.resources.library_tabs
import com.orbin.ui.resources.library_watched
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

internal object LibraryTags {
    const val SCREEN = "library-screen"
    const val TABS = "library-tabs"
    const val INDICATOR = "library-tab-indicator"
    const val TITLE = "library-title"
    const val MENU = "library-menu"
    const val TIME = "library-time"
    const val SHEET = "library-sheet"
    const val CONFIRM = "library-confirm"
    const val DISMISS = "library-dismiss"

    fun tab(tab: LibraryTab): String = "library-tab-${tab.name}"

    fun thread(id: String): String = "library-thread-$id"

    fun retry(id: Long): String = "library-retry-$id"

    fun file(id: String): String = "library-file-$id"
}

/**
 * One scrolling row of tabs. The gap is 16 dp. The underline is as wide as the label, flat
 * violet, and a hairline sits under the row. This stays here until the shared tabs land.
 */
@Composable
internal fun LibraryTabStrip(
    selected: LibraryTab,
    watchedUnread: Int,
    onSelect: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val tabsLabel = stringResource(Res.string.library_tabs)
    Column(
        modifier
            .testTag(LibraryTags.TABS)
            .fillMaxWidth()
            .semantics { contentDescription = tabsLabel },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = OrbinMetrics.SCREEN.dp),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
        ) {
            LibraryTab.entries.forEach { tab ->
                LibraryTabCell(
                    tab = tab,
                    selected = tab == selected,
                    badge = if (tab == LibraryTab.WATCHED) watchedUnread else 0,
                    onSelect = { onSelect(tab) },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
}

@Composable
private fun LibraryTabCell(
    tab: LibraryTab,
    selected: Boolean,
    badge: Int,
    onSelect: () -> Unit,
) {
    val scheme = LocalScheme.current
    val label = libraryTabLabel(tab)
    val spoken = if (badge > 0) "$label, $badge" else label
    Column(
        Modifier
            .testTag(LibraryTags.tab(tab))
            .width(IntrinsicSize.Max)
            .height(OrbinMetrics.ICON_BUTTON.dp)
            .clickable(role = Role.Tab, onClick = onSelect)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = spoken
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        BasicText(
            text = label,
            style = LocalTextRoles.current.label.copy(color = if (selected) scheme.text else scheme.muted),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(OrbinMetrics.TAB_INDICATOR.dp)
                .then(if (selected) Modifier.testTag(LibraryTags.INDICATOR) else Modifier)
                .background(if (selected) scheme.accent.mark else Color.Transparent),
        )
    }
}

@Composable
internal fun libraryTabLabel(tab: LibraryTab): String =
    when (tab) {
        LibraryTab.WATCHED -> stringResource(Res.string.library_watched)
        LibraryTab.SAVED -> stringResource(Res.string.library_saved)
        LibraryTab.HISTORY -> stringResource(Res.string.library_history)
        LibraryTab.DOWNLOADS -> stringResource(Res.string.library_downloads)
    }
