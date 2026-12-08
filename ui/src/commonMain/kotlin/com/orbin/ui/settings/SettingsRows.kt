package com.orbin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

internal const val SETTINGS_SWITCH = "settings-switch"
internal const val ROW_TAG = "settings-row"

@Composable
internal fun SettingsSectionTitle(title: String) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    BasicText(
        text = title.uppercase(),
        modifier =
            Modifier
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                .semantics { heading() },
        style =
            roles.caption.copy(
                color = scheme.muted,
                letterSpacing = OrbinMetrics.SECTION_TRACKING.sp,
            ),
    )
}

@Composable
internal fun SettingsRows(
    row: SettingRow,
    label: String,
    hint: String?,
    onIntent: (SettingsIntent) -> Unit,
    themeName: String,
    importText: String,
) {
    Column(Modifier.testTag(ROW_TAG + "-" + row.id).fillMaxWidth()) {
        when (val value = row.value) {
            is SettingValue.Switch ->
                SwitchRow(row, label, hint, value.on, onIntent)
            is SettingValue.Choice ->
                ValueRow(row, label, hint, value.options.getOrElse(value.selected) { "" }) {
                    onIntent(SettingsIntent.OpenChoice(row.id))
                }
            is SettingValue.Action ->
                ValueRow(row, label, hint, value.detail) { onIntent(SettingsIntent.Activate(row.id)) }
            is SettingValue.Info -> ValueRow(row, label, hint, value.detail, onClick = null)
            is SettingValue.Text -> TextRow(row, label, value.text, onIntent)
        }
        if (row.id == "saveTheme") {
            DraftField(settingsText(SettingsCopy.THEME_NAME), themeName) { onIntent(SettingsIntent.ThemeName(it)) }
        }
        if (row.id == "importTheme") {
            DraftField(settingsText(SettingsCopy.IMPORT_THEME), importText) { onIntent(SettingsIntent.ImportDraft(it)) }
        }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(LocalScheme.current.hairline),
        )
    }
}

@Composable
private fun SwitchRow(
    row: SettingRow,
    label: String,
    hint: String?,
    checked: Boolean,
    onIntent: (SettingsIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .alpha(if (row.enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA)
            .toggleable(
                value = checked,
                enabled = row.enabled,
                role = Role.Switch,
                onValueChange = { onIntent(SettingsIntent.Toggle(row.id)) },
            ).padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        LabelBlock(
            label,
            hint,
            Modifier.weight(1f),
            roles.label.copy(color = scheme.text),
            roles.meta.copy(color = scheme.muted),
        )
        SettingsSwitch(checked)
    }
}

@Composable
private fun ValueRow(
    row: SettingRow,
    label: String,
    hint: String?,
    trailing: String,
    onClick: (() -> Unit)?,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val description = if (trailing.isBlank()) label else "$label, $trailing"
    val clickable =
        if (onClick == null) {
            Modifier
        } else {
            Modifier.clickable(enabled = row.enabled, role = Role.Button, onClick = onClick)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .alpha(if (row.enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA)
            .semantics { contentDescription = description }
            .then(clickable)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        LabelBlock(
            label,
            hint,
            Modifier.weight(1f),
            roles.label.copy(color = scheme.text),
            roles.meta.copy(color = scheme.muted),
        )
        if (trailing.isNotBlank()) {
            BasicText(trailing, style = roles.meta.copy(color = scheme.muted))
        }
    }
}

@Composable
private fun TextRow(
    row: SettingRow,
    label: String,
    text: String,
    onIntent: (SettingsIntent) -> Unit,
) {
    DraftField(label, text) { onIntent(SettingsIntent.EditText(row.id, it)) }
}

@Composable
internal fun DraftField(
    label: String,
    text: String,
    onChange: (String) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    var draft by remember(text) { mutableStateOf(text) }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
    ) {
        BasicText(label, style = roles.label.copy(color = scheme.text))
        BasicTextField(
            value = draft,
            onValueChange = { next ->
                draft = next
                onChange(next)
            },
            textStyle = roles.body.copy(color = scheme.text),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = OrbinMetrics.SETTINGS_SEARCH.dp)
                    .padding(top = OrbinMetrics.EDGE.dp),
        )
    }
}

@Composable
private fun LabelBlock(
    label: String,
    hint: String?,
    modifier: Modifier,
    labelStyle: androidx.compose.ui.text.TextStyle,
    hintStyle: androidx.compose.ui.text.TextStyle,
) {
    Column(modifier) {
        BasicText(label, style = labelStyle)
        if (!hint.isNullOrBlank()) BasicText(hint, style = hintStyle)
    }
}
