package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_nav_boards
import com.orbin.ui.resources.ui_nav_home
import com.orbin.ui.resources.ui_nav_library
import com.orbin.ui.resources.ui_nav_settings
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** The four destinations. Search is a top-bar action, not a tab. */
enum class OrbinTab {
    Home,
    Boards,
    Library,
    Settings,
}

/**
 * Ground bar with a hairline on top. The active item has a raised pill behind its 24 icon
 * and a violet label. Labels are 11/14 at weight 600 and stay on one line. The bar may grow
 * with the font; the icon and the 48 target do not.
 */
@Composable
fun OrbinBottomNav(
    selected: OrbinTab,
    onSelect: (OrbinTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Column(modifier.fillMaxWidth().background(scheme.ground).testTag(ChromeTags.BOTTOM_NAV)) {
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
        Row(Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.BOTTOM_NAV.dp).selectableGroup()) {
            OrbinTab.entries.forEach { tab ->
                NavItem(
                    tab = tab,
                    label = tab.label(),
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun NavItem(
    tab: OrbinTab,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val labelStyle =
        roles.caption.copy(
            fontWeight = FontWeight(OrbinMetrics.label.weight),
            color = if (selected) scheme.accentText else scheme.muted,
        )
    Column(
        modifier.padding(vertical = OrbinMetrics.EDGE.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OrbinIconButton(
            icon = tab.icon(),
            label = label,
            onClick = onClick,
            tint = if (selected) scheme.accentText else scheme.muted,
            pill = selected,
        )
        BasicText(
            text = label,
            modifier = Modifier.testTag(ChromeTags.navLabel(tab.name)),
            style = labelStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OrbinTab.label(): String =
    when (this) {
        OrbinTab.Home -> stringResource(Res.string.ui_nav_home)
        OrbinTab.Boards -> stringResource(Res.string.ui_nav_boards)
        OrbinTab.Library -> stringResource(Res.string.ui_nav_library)
        OrbinTab.Settings -> stringResource(Res.string.ui_nav_settings)
    }

private fun OrbinTab.icon(): ImageVector =
    when (this) {
        OrbinTab.Home -> OrbinIcons.Home
        OrbinTab.Boards -> OrbinIcons.Boards
        OrbinTab.Library -> OrbinIcons.Library
        OrbinTab.Settings -> OrbinIcons.Settings
    }
