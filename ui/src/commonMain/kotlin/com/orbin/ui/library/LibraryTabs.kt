package com.orbin.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import com.orbin.ui.theme.platformTouchTarget
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.accentGradient
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max

object LibraryTags {
    const val SCREEN = "library-screen"
    const val TABS = "library-tabs"
    const val INDICATOR = "library-tab-indicator"
    const val TITLE = "library-title"
    const val CLEAR = "library-clear"
    const val CONFIRM = "library-confirm"
    const val DISMISS = "library-dismiss"
    const val REFRESH = "library-refresh"
    const val ORDER = "library-order"
    const val MARK_ALL = "library-mark-all"
    const val REMOVE_DELETED = "library-remove-deleted"

    fun tab(tab: LibraryTab): String = "library-tab-${tab.name}"

    fun thread(id: String): String = "library-thread-$id"

    fun retry(id: Long): String = "library-retry-$id"

    fun file(id: String): String = "library-file-$id"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryTabStrip(
    selected: LibraryTab,
    watchedUnread: Int,
    onSelect: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabsLabel = stringResource(Res.string.library_tabs)
    val height = max(OrbinMetrics.TABS, platformTouchTarget)
    FlowRow(
        modifier
            .testTag(LibraryTags.TABS)
            .fillMaxWidth()
            .semantics { contentDescription = tabsLabel },
    ) {
        LibraryTab.entries.forEach { tab ->
            LibraryTabCell(
                tab = tab,
                selected = tab == selected,
                badge = if (tab == LibraryTab.WATCHED) watchedUnread else 0,
                height = height,
                onSelect = { onSelect(tab) },
            )
        }
    }
}

@Composable
private fun LibraryTabCell(
    tab: LibraryTab,
    selected: Boolean,
    badge: Int,
    height: Int,
    onSelect: () -> Unit,
) {
    val scheme = LocalScheme.current
    val label = libraryTabLabel(tab)
    val spoken = if (badge > 0) "$label, $badge" else label
    Column(
        Modifier
            .testTag(LibraryTags.tab(tab))
            .width(IntrinsicSize.Max)
            .widthIn(min = platformTouchTarget.dp)
            .height(height.dp)
            .clickable(role = Role.Tab, onClick = onSelect)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = spoken
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = OrbinMetrics.INSET.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                style = LocalTextRoles.current.label.copy(color = if (selected) scheme.text else scheme.muted),
            )
        }
        val underline =
            if (selected) {
                Modifier.background(accentGradient(scheme))
            } else {
                Modifier.background(Color.Transparent)
            }
        Box(
            Modifier
                .fillMaxWidth()
                .height(OrbinMetrics.TAB_INDICATOR.dp)
                .then(if (selected) Modifier.testTag(LibraryTags.INDICATOR) else Modifier)
                .then(underline),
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
