package com.orbin.app

import android.content.Context
import androidx.compose.ui.platform.UriHandler
import com.orbin.core.common.link.SafeExternalLinks
import com.orbin.core.model.AppSettings
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.link.LinkPolicy

/**
 * Every link in the app opens through this one handler, installed as Compose's `LocalUriHandler`:
 * comment links, file sources, "Open in browser" and Settings links. A link that passes
 * [LinkPolicy] opens in the system browser (Custom Tabs); an unsafe link opens nothing, and under
 * strict encrypted DNS nothing opens at all, since the browser resolves names with the device's
 * DNS. [settings] is read at tap time, so a changed setting applies at once.
 */
internal class OrbinUriHandler(
    private val context: Context,
    private val settings: () -> AppSettings,
    private val openExternal: (
        String,
    ) -> Boolean = { url -> SafeExternalLinks.open(context, url, settings().androidReader.incognitoCustomTabs) },
) : UriHandler {
    override fun openUri(uri: String) {
        if (!settings().allowsSystemNetworkFeatures) return
        LinkPolicy.sanitize(uri)?.let(openExternal)
    }
}
