package com.orbin.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_home_title
import com.orbin.ui.resources.first_run_nav_boards
import com.orbin.ui.resources.first_run_nav_library
import com.orbin.ui.resources.first_run_nav_search
import com.orbin.ui.resources.first_run_nav_settings
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunFrame(
    title: String,
    insets: WindowInsets,
    showNav: Boolean,
    onBrowse: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = LocalScheme.current
    val density = LocalDensity.current
    val top = with(density) { insets.getTop(density).toDp() }
    val bottom = with(density) { insets.getBottom(density).toDp() }
    Column(modifier.fillMaxSize().background(scheme.ground)) {
        Spacer(Modifier.height(top))
        FirstRunTopBar(title)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (showNav) FirstRunBottomNav(onBrowse)
        Spacer(Modifier.height(bottom))
    }
}

@Composable
internal fun FirstRunTopBar(title: String) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.TOP_BAR.dp)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
    }
}

@Composable
private fun FirstRunBottomNav(onBrowse: () -> Unit) {
    val home = stringResource(Res.string.first_run_home_title)
    val items =
        listOf(
            home to true,
            stringResource(Res.string.first_run_nav_boards) to false,
            stringResource(Res.string.first_run_nav_search) to false,
            stringResource(Res.string.first_run_nav_library) to false,
            stringResource(Res.string.first_run_nav_settings) to false,
        )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.BOTTOM_NAV.dp)
            .background(LocalScheme.current.surface),
    ) {
        items.forEach { (label, selected) ->
            NavItem(label, selected, onBrowse, Modifier.weight(1f))
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    selected: Boolean,
    onBrowse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier
            .heightIn(min = OrbinMetrics.BOTTOM_NAV.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = { if (!selected) onBrowse() })
            .padding(vertical = OrbinMetrics.TIGHT.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(OrbinMetrics.TAB_INDICATOR.dp)
                .background(if (selected) scheme.accent.mark else scheme.surface),
        )
        Spacer(Modifier.height(OrbinMetrics.EDGE.dp))
        BasicText(
            text = label,
            style = roles.caption.copy(color = if (selected) scheme.accentText else scheme.muted),
        )
    }
}
