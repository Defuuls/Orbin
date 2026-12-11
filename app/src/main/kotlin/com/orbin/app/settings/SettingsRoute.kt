package com.orbin.app.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.app.BuildConfig
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsStores
import com.orbin.presentation.settings.SettingsViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.settings.SettingsRequests
import com.orbin.ui.settings.SettingsScreen
import com.orbin.ui.theme.OrbinTheme

@Composable
fun SettingsRoute(
    graph: SettingsGraph,
    onBack: (() -> Unit)? = null,
    onHistory: () -> Unit = {},
    onExternal: (String) -> Unit = {},
    onInAppBrowser: (String) -> Unit = onExternal,
    redesign: Boolean = ScreenFlags.SETTINGS,
) {
    val model =
        viewModel {
            SettingsViewModel(
                graph.registry,
                graph.stores,
                graph.services,
                SettingPlatform.ANDROID,
                BuildConfig.VERSION_NAME,
                redesign = redesign,
            )
        }
    SettingsRoute(model, onBack, onHistory, onExternal, onInAppBrowser)
}

/** The same screen, with a model the caller already built. Tests pass [redesign] on that model. */
@Composable
fun SettingsRoute(
    model: SettingsViewModel,
    onBack: (() -> Unit)? = null,
    onHistory: () -> Unit = {},
    onExternal: (String) -> Unit = {},
    onInAppBrowser: (String) -> Unit = onExternal,
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.onIntent(SettingsIntent.Appeared) }
    val request = (state as? ScreenState.Content)?.data?.request
    SettingsRequests(request, model::onIntent, onHistory, onExternal, onInAppBrowser)
    OrbinTheme {
        SettingsScreen(state, model::onIntent, onBack)
    }
}

/** Dependencies the settings screen needs, gathered by the host. */
class SettingsGraph(
    val registry: com.orbin.provider.api.ProviderRegistry,
    val stores: SettingsStores,
    val services: AndroidSettingsServices,
)
