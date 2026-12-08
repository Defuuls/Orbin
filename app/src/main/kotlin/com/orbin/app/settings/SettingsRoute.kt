package com.orbin.app.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.app.BuildConfig
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsStores
import com.orbin.presentation.settings.SettingsViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.settings.SettingsScreen
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.theme.redesignedAccent

@Composable
fun SettingsRoute(
    graph: SettingsGraph,
    onBack: (() -> Unit)? = null,
) {
    val model =
        viewModel {
            SettingsViewModel(
                graph.registry,
                graph.stores,
                graph.services,
                SettingPlatform.ANDROID,
                BuildConfig.VERSION_NAME,
            )
        }
    val state by model.state.collectAsStateWithLifecycle()
    val settings = (state as? ScreenState.Content)?.data?.snapshot?.settings
    OrbinTheme(
        accent =
            redesignedAccent(
                dynamicColor = settings?.syncDynamicColor == true,
                savedAccent = settings?.accentTheme?.name.orEmpty(),
                customColor = settings?.customColorArgb,
            ),
    ) {
        SettingsScreen(state, model::onIntent, onBack)
    }
}

/** Dependencies the settings screen needs, gathered by the host. */
class SettingsGraph(
    val registry: com.orbin.provider.api.ProviderRegistry,
    val stores: SettingsStores,
    val services: AndroidSettingsServices,
)
