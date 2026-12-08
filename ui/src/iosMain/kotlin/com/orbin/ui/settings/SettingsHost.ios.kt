package com.orbin.ui.settings

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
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
        OrbinTheme {
            SettingsScreen(current, onIntent, onBack)
        }
    }
