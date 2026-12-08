package com.orbin.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunSaveError
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.ui.chrome.OrbinSheet
import com.orbin.ui.chrome.OrbinSheetRow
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
import com.orbin.ui.resources.ui_close
import com.orbin.ui.settings.SettingsSwitchRow
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunSheets(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
    insets: WindowInsets,
) {
    if (state.sheet == FirstRunSheet.None) return
    val close = stringResource(Res.string.ui_close)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(LocalScheme.current.scrim)
                .clickable { onIntent(FirstRunIntent.CloseSheet) }
                .semantics { contentDescription = close },
        )
        OrbinSheet(
            onDismiss = { onIntent(FirstRunIntent.CloseSheet) },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom)),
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
    if (state.saveError == FirstRunSaveError.Theme) {
        SaveFailureRow(
            message = saveFailureMessage(FirstRunSaveError.Theme),
            onRetry = { onIntent(FirstRunIntent.RetrySave) },
            onDismiss = null,
            modifier = Modifier.padding(bottom = OrbinMetrics.TIGHT.dp),
        )
    }
    FirstRunTitle(
        stringResource(Res.string.first_run_section_theme),
        Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
    )
    ThemeRow(FirstRunTheme.System, stringResource(Res.string.first_run_theme_system), state, onIntent)
    ThemeRow(FirstRunTheme.Light, stringResource(Res.string.first_run_theme_light), state, onIntent)
    ThemeRow(FirstRunTheme.Dark, stringResource(Res.string.first_run_theme_dark), state, onIntent)
    ThemeRow(FirstRunTheme.Amoled, stringResource(Res.string.first_run_theme_amoled), state, onIntent)
}

@Composable
private fun ThemeRow(
    theme: FirstRunTheme,
    label: String,
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    OrbinSheetRow(
        label = label,
        selected = state.theme == theme,
        onClick = { onIntent(FirstRunIntent.SetTheme(theme)) },
    )
}

@Composable
private fun PrivacySheet(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    if (state.saveError == FirstRunSaveError.Privacy) {
        SaveFailureRow(
            message = saveFailureMessage(FirstRunSaveError.Privacy),
            onRetry = { onIntent(FirstRunIntent.RetrySave) },
            onDismiss = null,
            modifier = Modifier.padding(bottom = OrbinMetrics.TIGHT.dp),
        )
    }
    FirstRunTitle(
        stringResource(Res.string.first_run_section_privacy),
        Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
    )
    SettingsSwitchRow(
        label = stringResource(Res.string.first_run_history),
        checked = state.saveHistory,
        onCheckedChange = { onIntent(FirstRunIntent.SetSaveHistory(it)) },
    )
    OnboardingSwitchRow(
        label = stringResource(Res.string.first_run_strict_dns),
        summary = stringResource(Res.string.first_run_strict_dns_summary),
        checked = state.strictDns,
        onCheckedChange = { onIntent(FirstRunIntent.SetStrictDns(it)) },
    )
}
