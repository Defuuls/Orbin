package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/** One sideways tab. [id] is stable; [label] is the one-line title. */
data class OrbinTabSpec(
    val id: String,
    val label: String,
)

/**
 * Sideways tab row. Each tab's hit target is 48 tall. The 4 dp padding sits inside that
 * target, leaving a 40 visual row and a 2 dp underline. The row does not use a 40 height
 * with a touch-target minimum wrapped around it.
 */
@Composable
fun OrbinTabs(
    tabs: List<OrbinTabSpec>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Row(
        modifier
            .testTag(ChromeTags.TABS)
            .fillMaxWidth()
            .background(scheme.ground)
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
    ) {
        tabs.forEach { tab ->
            TabCell(
                tab = tab,
                selected = tab.id == selectedId,
                onClick = { onSelect(tab.id) },
            )
        }
    }
}

@Composable
private fun TabCell(
    tab: OrbinTabSpec,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(
        Modifier
            .testTag(ChromeTags.tab(tab.id))
            .height(OrbinMetrics.ICON_BUTTON.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = OrbinMetrics.INSET.dp, vertical = OrbinMetrics.EDGE.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.height(OrbinMetrics.TABS.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = tab.label,
                modifier = Modifier.weight(1f),
                style = roles.label.copy(color = if (selected) scheme.accentText else scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(OrbinMetrics.TAB_INDICATOR.dp)
                    .background(if (selected) scheme.accent.mark else scheme.ground),
            )
        }
    }
}
