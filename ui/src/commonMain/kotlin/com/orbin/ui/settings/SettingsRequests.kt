package com.orbin.ui.settings

import androidx.compose.runtime.Composable
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsRequest
import com.orbin.ui.state.HandleRequests

/**
 * Turns one settings request into a host callback, then consumes it. The screen never navigates
 * itself. External links are opened by the host, which applies the link policy and Strict DNS.
 */
@Composable
fun SettingsRequests(
    request: SettingsRequest?,
    onIntent: (SettingsIntent) -> Unit,
    onHistory: () -> Unit,
    onExternal: (String) -> Unit,
    onInAppBrowser: (String) -> Unit,
) {
    HandleRequests(request, consume = { onIntent(SettingsIntent.ConsumeRequest) }) { current ->
        when (current) {
            SettingsRequest.OpenHistory -> onHistory()
            is SettingsRequest.OpenExternal ->
                if (current.inAppBrowser) onInAppBrowser(current.url) else onExternal(current.url)
        }
    }
}
