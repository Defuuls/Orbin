package com.orbin.ui.settings

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.theme.redesignedAccent
import kotlinx.coroutines.flow.StateFlow
import platform.UIKit.UIViewController

/** The settings screen hosted in the iOS app. The host keeps the view model alive. */
fun settingsViewController(
    state: StateFlow<ScreenState<SettingsPage>>,
    onIntent: (SettingsIntent) -> Unit,
    onBack: (() -> Unit)? = null,
): UIViewController =
    ComposeUIViewController {
        val current by state.collectAsState()
        val settings = (current as? ScreenState.Content)?.data?.snapshot?.settings
        OrbinTheme(
            accent =
                redesignedAccent(
                    dynamicColor = settings?.syncDynamicColor == true,
                    savedAccent = settings?.accentTheme?.name.orEmpty(),
                    customColor = settings?.customColorArgb,
                ),
        ) {
            SettingsScreen(current, onIntent, onBack)
        }
    }
