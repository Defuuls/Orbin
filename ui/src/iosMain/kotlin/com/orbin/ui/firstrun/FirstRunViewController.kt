package com.orbin.ui.firstrun

import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/** The shared first run, hosted by the iOS app when the onboarding flag is on. */
fun makeFirstRunController(
    registry: ProviderRegistry,
    boards: BoardRepository,
    preferences: BoardPreferencesRepository,
    settings: SettingsRepository,
    onLeave: () -> Unit,
): UIViewController =
    ComposeUIViewController {
        OrbinTheme {
            FirstRunBound(
                registry = registry,
                boards = boards,
                preferences = preferences,
                settings = settings,
                onLeave = onLeave,
            )
        }
    }
