package com.orbin.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.settings.LinkDestination
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.TrailingKind
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.keyboard.trackTextEntry
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.settings_link_external
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

internal const val SETTINGS_SWITCH = "settings-switch"
internal const val SETTINGS_FIELD = "settings-field"
internal const val SETTINGS_FIELD_TEXT = "settings-field-text"
internal const val SETTINGS_VALUE = "settings-value"

/** Centres the field text in the control. The inner box fills the width and only as much height as the text. */
@Composable
internal fun SettingsFieldText(
    placeholder: (@Composable () -> Unit)? = null,
    inner: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth().testTag(SETTINGS_FIELD), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.fillMaxWidth().wrapContentHeight().testTag(SETTINGS_FIELD_TEXT),
            propagateMinConstraints = true,
        ) {
            placeholder?.invoke()
            inner()
        }
    }
}

internal fun Modifier.settingsFieldChrome(fill: Color): Modifier =
    this
        .fillMaxWidth()
        .heightIn(min = OrbinMetrics.ICON_BUTTON.dp)
        .clip(RoundedCornerShape(OrbinMetrics.SHEET_RADIUS.dp))
        .background(fill)
        .padding(OrbinMetrics.SCREEN.dp)

internal const val ROW_TAG = "settings-row"
internal const val SETTINGS_LINK = "settings-link"
internal const val SETTINGS_LINK_CHEVRON = "settings-link-chevron"
internal const val SETTINGS_LINK_EXTERNAL = "settings-link-external"

private const val WORD_VALUE_MAX = 160

/** Label and summary when a switch is off. The switch itself stays at full strength. */
internal const val OFF_SWITCH_COPY_ALPHA = 0.6f

/** Opacity of the copy next to a switch. Disabled is the whole row, and is never the same as off. */
internal fun settingsCopyAlpha(
    enabled: Boolean,
    switchOn: Boolean,
): Float =
    when {
        !enabled -> OrbinMetrics.DISABLED_ROW_ALPHA
        switchOn -> 1f
        else -> OFF_SWITCH_COPY_ALPHA
    }

/** Opacity of the switch graphic. Off does not dim it; disabled does. */
internal fun settingsControlAlpha(enabled: Boolean): Float = if (enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA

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
                ValueRow(row, label, hint, value.options.getOrElse(value.selected) { "" }, value.trailing) {
                    onIntent(SettingsIntent.OpenChoice(row.id))
                }
            is SettingValue.Action ->
                if (row.id == "postFilterRules") {
                    PostFilterNavigationRow(label) { onIntent(SettingsIntent.OpenPostFilters) }
                } else {
                    ValueRow(row, label, hint, value.detail, value.trailing) {
                        onIntent(SettingsIntent.Activate(row.id))
                    }
                }
            is SettingValue.Info -> ValueRow(row, label, hint, value.detail, value.trailing, onClick = null)
            is SettingValue.Text -> TextRow(row, label, value.text, onIntent)
            is SettingValue.Link -> LinkRow(row, label, value.destination) { onIntent(SettingsIntent.OpenLink(row.id)) }
        }
        if (row.id == "saveTheme") {
            DraftField(settingsText(SettingsCopy.THEME_NAME), themeName) { onIntent(SettingsIntent.ThemeName(it)) }
        }
        if (row.id == "importTheme") {
            DraftField(
                settingsText(SettingsCopy.THEME_CODE),
                importText,
                placeholder = settingsText(SettingsCopy.THEME_CODE_HINT),
            ) { onIntent(SettingsIntent.ImportDraft(it)) }
        }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(LocalScheme.current.hairline),
        )
    }
}

/**
 * A row that leaves Settings. In-app destinations use the forward chevron, which mirrors in RTL
 * because [OrbinIcons.Back] does. External links use the open-link mark, which does not mirror.
 */
@Composable
private fun LinkRow(
    row: SettingRow,
    label: String,
    destination: LinkDestination,
    onOpen: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val external = destination == LinkDestination.EXTERNAL
    // The row label is the action. The open-link mark adds that the action leaves the app, so it
    // is named. The in-app chevron only repeats the row, so it stays decorative.
    val externalDescription = stringResource(Res.string.settings_link_external)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .testTag(SETTINGS_LINK + "-" + row.id)
            .clickable(enabled = row.enabled, role = Role.Button, onClick = onOpen)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, modifier = Modifier.weight(1f), style = roles.label.copy(color = scheme.text))
        Image(
            imageVector = if (external) OrbinIcons.OpenExternal else OrbinIcons.Back,
            contentDescription = if (external) externalDescription else null,
            modifier =
                Modifier
                    .size(OrbinMetrics.ICON_SMALL.dp)
                    .testTag(if (external) SETTINGS_LINK_EXTERNAL else SETTINGS_LINK_CHEVRON)
                    .graphicsLayer {
                        if (!external) scaleX = -1f
                    },
            colorFilter = ColorFilter.tint(scheme.muted),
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
    val copyAlpha = if (row.enabled) settingsCopyAlpha(enabled = true, switchOn = checked) else 1f
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .graphicsLayer(alpha = settingsControlAlpha(row.enabled))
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
            Modifier.weight(1f).graphicsLayer(alpha = copyAlpha),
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
    kind: TrailingKind,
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
            if (kind == TrailingKind.MACHINE) {
                MachineValue(trailing, SETTINGS_VALUE + "-" + row.id, roles.meta.copy(color = scheme.muted))
            } else {
                WordValue(trailing, SETTINGS_VALUE + "-" + row.id, roles.meta.copy(color = scheme.muted))
            }
        }
    }
}

/** A size, time, version or count. It stays one left-to-right line and keeps its own width. */
@Composable
private fun MachineValue(
    text: String,
    tag: String,
    style: androidx.compose.ui.text.TextStyle,
) {
    BasicText(
        text = text.isolateLtr(),
        modifier = Modifier.testTag(tag),
        style = style,
        softWrap = false,
        maxLines = 1,
    )
}

/** A phrase. It wraps on spaces, at most two lines, and never wider than 160 dp. The label keeps the rest. */
@Composable
private fun WordValue(
    text: String,
    tag: String,
    style: androidx.compose.ui.text.TextStyle,
) {
    BasicText(
        text = text,
        modifier = Modifier.widthIn(max = WORD_VALUE_MAX.dp).testTag(tag),
        style = style.copy(textAlign = TextAlign.End),
        softWrap = true,
        maxLines = 2,
    )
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
    placeholder: String = label,
    onChange: (String) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val state = rememberSyncedField(text, onChange)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
    ) {
        BasicText(label, style = roles.label.copy(color = scheme.text))
        BasicTextField(
            state = state,
            textStyle = roles.body.userText().copy(color = scheme.text),
            cursorBrush = SolidColor(scheme.text),
            modifier =
                Modifier
                    .padding(top = OrbinMetrics.EDGE.dp)
                    .settingsFieldChrome(scheme.raised)
                    .trackTextEntry(),
            decorator =
                TextFieldDecorator { inner ->
                    SettingsFieldText(
                        placeholder =
                            if (state.text.isEmpty()) {
                                {
                                    BasicText(
                                        placeholder,
                                        modifier = Modifier.fillMaxWidth(),
                                        style = roles.body.copy(color = scheme.muted),
                                    )
                                }
                            } else {
                                null
                            },
                    ) { inner() }
                },
        )
    }
}

/** Keeps a text field on [text] without writing the same value back. */
@Composable
internal fun rememberSyncedField(
    text: String,
    onChange: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(text)
    val latestText by rememberUpdatedState(text)
    val latestOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(text) {
        if (state.text.toString() != text) state.setTextAndPlaceCursorAtEnd(text)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { next ->
            if (next != latestText) latestOnChange(next)
        }
    }
    return state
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
