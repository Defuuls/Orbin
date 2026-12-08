package com.orbin.ui.chrome

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
 * Sideways tab row. Each tab's hit target is at least 48 by 48, with 12 dp of horizontal padding
 * inside that target and the spare space above a 40 visual row, so the underline sits on the
 * hairline. The underline is the label width. Labels stay 16 apart and the first label starts
 * 16 from the edge; the hit padding is taken out of the row inset and the gap. The active label
 * is color.text and its underline is 2 dp of violetIcon with a 2 dp rounded top.
 */
@Composable
fun OrbinTabs(
    tabs: List<OrbinTabSpec>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Column(modifier.testTag(ChromeTags.TABS).fillMaxWidth().background(scheme.ground)) {
        Row(
            Modifier
                .testTag(ChromeTags.TAB_ROW)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = (OrbinMetrics.SCREEN - OrbinMetrics.INSET).dp)
                .selectableGroup(),
            horizontalArrangement =
                Arrangement.spacedBy((OrbinMetrics.SCREEN - OrbinMetrics.INSET * 2).dp),
        ) {
            tabs.forEach { tab ->
                TabCell(
                    tab = tab,
                    selected = tab.id == selectedId,
                    onClick = { onSelect(tab.id) },
                )
            }
        }
        Box(
            Modifier
                .testTag(ChromeTags.TAB_HAIRLINE)
                .fillMaxWidth()
                .height(OrbinMetrics.DIVIDER.dp)
                .background(scheme.hairline),
        )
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
            .widthIn(min = OrbinMetrics.ICON_BUTTON.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(
                start = OrbinMetrics.INSET.dp,
                end = OrbinMetrics.INSET.dp,
                top = OrbinMetrics.TIGHT.dp,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .testTag(ChromeTags.tabVisual(tab.id))
                .width(IntrinsicSize.Max)
                .height(OrbinMetrics.TABS.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
        ) {
            BasicText(
                text = tab.label,
                modifier = Modifier.testTag(ChromeTags.tabLabel(tab.id)),
                style = roles.label.copy(color = if (selected) scheme.text else scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .testTag(ChromeTags.tabUnderline(tab.id))
                    .fillMaxWidth()
                    .height(OrbinMetrics.TAB_INDICATOR.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = OrbinMetrics.TAB_INDICATOR.dp,
                            topEnd = OrbinMetrics.TAB_INDICATOR.dp,
                        ),
                    ).background(if (selected) scheme.accent.mark else Color.Transparent),
            )
        }
    }
}
