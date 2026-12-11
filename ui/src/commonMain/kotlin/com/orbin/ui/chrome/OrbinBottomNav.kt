package com.orbin.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.nav.RootTab
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_nav_boards
import com.orbin.ui.resources.ui_nav_home
import com.orbin.ui.resources.ui_nav_library
import com.orbin.ui.resources.ui_nav_settings
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * 56 dp of content on color.ground, then the bottom inset. A hairline sits on the top edge.
 * Inside the 56, each item centres a 28 dp pill, a 2 dp gap and a 14 dp label. The active pill
 * is color.raised with a 1 dp accent.mark border, so the selection stays visible on the light
 * ground. The active icon is violetText and the active label is color.text. Unselected items are
 * muted and have no border. The whole cell is the tap target. Each label is one centred line,
 * clipped to the item with an ellipsis.
 */
@Composable
fun OrbinBottomNav(
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.navigationBars,
) {
    OrbinBottomNav(selected, onSelect, modifier, insets) { it.label() }
}

/**
 * [labelOf] is each tab's caption. The public entry reads the string resources. A test can pass a
 * long translation here without changing those resources.
 */
@Composable
internal fun OrbinBottomNav(
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.navigationBars,
    labelOf: @Composable (RootTab) -> String,
) {
    val scheme = LocalScheme.current
    Column(modifier.fillMaxWidth().background(scheme.ground).testTag(ChromeTags.BOTTOM_NAV)) {
        Box(Modifier.testTag(ChromeTags.NAV_BAR).fillMaxWidth()) {
            Box(
                Modifier
                    .testTag(ChromeTags.NAV_HAIRLINE)
                    .fillMaxWidth()
                    .height(OrbinMetrics.DIVIDER.dp)
                    .background(scheme.hairline),
            )
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                RootTab.entries.forEach { tab ->
                    NavItem(
                        tab = tab,
                        label = labelOf(tab),
                        selected = tab == selected,
                        onClick = { onSelect(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(insets))
    }
}

@Composable
private fun NavItem(
    tab: RootTab,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier
            .testTag(ChromeTags.navItem(tab.name))
            .heightIn(min = OrbinMetrics.BOTTOM_NAV.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val pill = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
        Box(
            Modifier.size(width = OrbinMetrics.NAV_PILL_WIDTH.dp, height = OrbinMetrics.NAV_PILL_HEIGHT.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    Modifier
                        .testTag(ChromeTags.NAV_PILL)
                        .matchParentSize()
                        .clip(pill)
                        .background(scheme.raised)
                        .border(1.dp, scheme.accent.mark, pill),
                )
            }
            Image(
                imageVector = tab.icon(),
                contentDescription = null,
                modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
                colorFilter = ColorFilter.tint(if (selected) scheme.accentText else scheme.muted),
            )
        }
        Spacer(Modifier.height(OrbinMetrics.NAV_LABEL_GAP.dp))
        BasicText(
            text = label,
            modifier =
                Modifier
                    .testTag(ChromeTags.navLabel(tab.name))
                    .fillMaxWidth()
                    .padding(bottom = OrbinMetrics.NAV_LABEL_GAP.dp),
            style =
                roles.caption.copy(
                    fontWeight = FontWeight(OrbinMetrics.label.weight),
                    color = if (selected) scheme.text else scheme.muted,
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RootTab.label(): String =
    when (this) {
        RootTab.Home -> stringResource(Res.string.ui_nav_home)
        RootTab.Boards -> stringResource(Res.string.ui_nav_boards)
        RootTab.Library -> stringResource(Res.string.ui_nav_library)
        RootTab.Settings -> stringResource(Res.string.ui_nav_settings)
    }

private fun RootTab.icon(): ImageVector =
    when (this) {
        RootTab.Home -> OrbinIcons.Home
        RootTab.Boards -> OrbinIcons.Boards
        RootTab.Library -> OrbinIcons.Library
        RootTab.Settings -> OrbinIcons.Settings
    }
