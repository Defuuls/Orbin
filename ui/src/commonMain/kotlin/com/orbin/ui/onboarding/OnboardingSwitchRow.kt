package com.orbin.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.settings.SettingsSwitch
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/**
 * A settings row for first run. The switch is the shared control. The summary is not part of it.
 */
@Composable
fun OnboardingSwitchRow(
    label: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            BasicText(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                style = roles.label.copy(color = scheme.text),
            )
            BasicText(
                text = summary,
                modifier = Modifier.fillMaxWidth(),
                style = roles.meta.copy(color = scheme.muted),
            )
        }
        SettingsSwitch(checked)
    }
}
