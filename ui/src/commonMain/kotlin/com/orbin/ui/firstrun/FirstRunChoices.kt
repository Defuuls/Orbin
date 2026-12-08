package com.orbin.ui.firstrun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_history
import com.orbin.ui.resources.first_run_section_privacy
import com.orbin.ui.resources.first_run_section_theme
import com.orbin.ui.resources.first_run_strict_dns
import com.orbin.ui.resources.first_run_strict_dns_summary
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
internal fun FirstRunSheets(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    if (state.sheet == FirstRunSheet.None) return
    val scheme = LocalScheme.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim)
                .clickable { onIntent(FirstRunIntent.CloseSheet) },
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    scheme.raised,
                    RoundedCornerShape(
                        topStart = OrbinMetrics.SHEET_RADIUS.dp,
                        topEnd = OrbinMetrics.SHEET_RADIUS.dp,
                    ),
                ).padding(OrbinMetrics.SCREEN.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        ) {
            when (state.sheet) {
                FirstRunSheet.Theme -> ThemeSheet(state, onIntent)
                FirstRunSheet.Privacy -> PrivacySheet(state, onIntent)
                FirstRunSheet.None -> Unit
            }
        }
    }
}

@Composable
private fun ThemeSheet(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    FirstRunTitle(stringResource(Res.string.first_run_section_theme))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
        ThemeRow(FirstRunTheme.System, stringResource(Res.string.first_run_theme_system), state, onIntent)
        ThemeRow(FirstRunTheme.Light, stringResource(Res.string.first_run_theme_light), state, onIntent)
        ThemeRow(FirstRunTheme.Dark, stringResource(Res.string.first_run_theme_dark), state, onIntent)
        ThemeRow(FirstRunTheme.Amoled, stringResource(Res.string.first_run_theme_amoled), state, onIntent)
    }
}

@Composable
private fun ThemeRow(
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
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onIntent(FirstRunIntent.SetTheme(theme)) },
            ).padding(horizontal = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(text = label, style = roles.label.copy(color = scheme.text))
        if (selected) {
            CheckMark(Modifier.testTag(FirstRunTags.THEME_CHECK))
        }
    }
}

@Composable
private fun CheckMark(modifier: Modifier = Modifier) {
    val color = LocalScheme.current.accent.mark
    Canvas(modifier.size(OrbinMetrics.ICON_DEFAULT.dp)) {
        val width = OrbinMetrics.REPLY_RAIL.dp.toPx()
        val start = Offset(size.width * 0.2f, size.height * 0.52f)
        val mid = Offset(size.width * 0.42f, size.height * 0.74f)
        val end = Offset(size.width * 0.8f, size.height * 0.28f)
        drawLine(color, start, mid, strokeWidth = width, cap = StrokeCap.Round)
        drawLine(color, mid, end, strokeWidth = width, cap = StrokeCap.Round)
    }
}

@Composable
private fun PrivacySheet(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    FirstRunTitle(stringResource(Res.string.first_run_section_privacy))
    SettingsSwitchRow(
        label = stringResource(Res.string.first_run_history),
        checked = state.saveHistory,
        onCheckedChange = { onIntent(FirstRunIntent.SetSaveHistory(it)) },
    )
    SettingsSwitchRow(
        label = stringResource(Res.string.first_run_strict_dns),
        subtitle = stringResource(Res.string.first_run_strict_dns_summary),
        checked = state.strictDns,
        onCheckedChange = { onIntent(FirstRunIntent.SetStrictDns(it)) },
    )
}
