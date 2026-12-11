package com.orbin.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.keyboard.LocalShortcutSlot
import com.orbin.ui.keyboard.withShortcutCommands
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.flow.StateFlow
import platform.UIKit.UIViewController

/** The settings screen hosted in the iOS app. The host keeps the view model alive. */
fun settingsViewController(
    state: StateFlow<ScreenState<SettingsPage>>,
    onIntent: (SettingsIntent) -> Unit,
    onBack: (() -> Unit)? = null,
    onHistory: () -> Unit = {},
    onExternal: (String) -> Unit = {},
    onInAppBrowser: (String) -> Unit = {},
): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            val current by state.collectAsState()
            val request = (current as? ScreenState.Content)?.data?.request
            SettingsRequests(request, onIntent, onHistory, onExternal, onInAppBrowser)
            OrbinTheme {
                CompositionLocalProvider(LocalShortcutSlot provides slot) {
                    SettingsScreen(current, onIntent, onBack)
                }
            }
        }
    return compose.withShortcutCommands(slot)
}
