package com.orbin.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_choices_body
import com.orbin.ui.resources.first_run_choices_title
import com.orbin.ui.resources.first_run_continue
import com.orbin.ui.resources.first_run_history
import com.orbin.ui.resources.first_run_not_now
import com.orbin.ui.resources.first_run_privacy_body
import com.orbin.ui.resources.first_run_section_privacy
import com.orbin.ui.resources.first_run_section_theme
import com.orbin.ui.resources.first_run_strict_dns
import com.orbin.ui.resources.first_run_theme_amoled
import com.orbin.ui.resources.first_run_theme_dark
import com.orbin.ui.resources.first_run_theme_light
import com.orbin.ui.resources.first_run_theme_system
import com.orbin.ui.settings.SettingsSwitchRow
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunChoices(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Column(
        modifier
            .testTag(FirstRunTags.CHOICES)
            .fillMaxSize()
            .background(scheme.ground)
            .verticalScroll(rememberScrollState())
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        FirstRunTitle(stringResource(Res.string.first_run_choices_title))
        FirstRunBody(stringResource(Res.string.first_run_choices_body))
        FirstRunSection(stringResource(Res.string.first_run_section_theme))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
            ThemeChoice(FirstRunTheme.System, stringResource(Res.string.first_run_theme_system), state, onIntent)
            ThemeChoice(FirstRunTheme.Light, stringResource(Res.string.first_run_theme_light), state, onIntent)
            ThemeChoice(FirstRunTheme.Dark, stringResource(Res.string.first_run_theme_dark), state, onIntent)
            ThemeChoice(FirstRunTheme.Amoled, stringResource(Res.string.first_run_theme_amoled), state, onIntent)
        }
        FirstRunSection(stringResource(Res.string.first_run_section_privacy))
        FirstRunBody(stringResource(Res.string.first_run_privacy_body))
        SettingsSwitchRow(
            label = stringResource(Res.string.first_run_history),
            checked = state.saveHistory,
            onCheckedChange = { onIntent(FirstRunIntent.SetSaveHistory(it)) },
        )
        SettingsSwitchRow(
            label = stringResource(Res.string.first_run_strict_dns),
            checked = state.strictDns,
            onCheckedChange = { onIntent(FirstRunIntent.SetStrictDns(it)) },
        )
        FirstRunButton(
            label = stringResource(Res.string.first_run_continue),
            onClick = { onIntent(FirstRunIntent.DismissChoices) },
            filled = true,
            modifier = Modifier.fillMaxWidth().testTag(FirstRunTags.CONTINUE),
        )
        FirstRunButton(
            label = stringResource(Res.string.first_run_not_now),
            onClick = { onIntent(FirstRunIntent.DismissChoices) },
            filled = false,
            modifier = Modifier.fillMaxWidth().testTag(FirstRunTags.NOT_NOW),
        )
    }
}

@Composable
private fun ThemeChoice(
    theme: FirstRunTheme,
    label: String,
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val selected = state.theme == theme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .background(scheme.surface)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onIntent(FirstRunIntent.SetTheme(theme)) },
            ).padding(horizontal = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = roles.label.copy(color = if (selected) scheme.accentText else scheme.text),
        )
    }
}
