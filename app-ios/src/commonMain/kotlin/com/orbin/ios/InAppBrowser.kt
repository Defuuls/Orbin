package com.orbin.ios

import com.orbin.domain.link.LinkPolicy
import com.orbin.domain.link.LinkRoute

/** Opens a validated external URL in the platform's default browser. */
internal fun interface UriOpener {
    fun openUri(uri: String)
}

/**
 * Every link in the iOS app opens through this one handler: comment links, file sources, "Open in
 * browser" and Settings links. [LinkPolicy] decides where; an unsafe link opens nothing.
 * [openLinksInApp] is read at tap time, so a changed setting applies at once, and [external] is
 * the system's own handler, which opens the default browser.
 */
internal class ReaderUriHandler(
    private val openLinksInApp: () -> Boolean,
    private val inAppAvailable: Boolean,
    private val openInApp: (String) -> Unit,
    private val external: UriOpener,
    private val allowsSystemNetworkFeatures: () -> Boolean = { true },
) : UriOpener {
    override fun openUri(uri: String) {
        if (!allowsSystemNetworkFeatures()) return
        when (val route = LinkPolicy.route(uri, openLinksInApp(), inAppAvailable)) {
            is LinkRoute.InApp -> openInApp(route.url)
            is LinkRoute.External -> external.openUri(route.url)
            LinkRoute.Rejected -> Unit
        }
    }
}

/**
 * Whether the in-app browser may load [url]. The page itself follows the one link rule
 * ([LinkPolicy.allowsInAppPage]), so a page cannot lead to cleartext http, a local file, or a
 * scheme that opens another app. Frames inside the page may also be blank documents, which many
 * sites build widgets in; anything else is refused there too.
 */
internal fun allowsInAppBrowserNavigation(
    url: String?,
    mainFrame: Boolean,
): Boolean {
    if (url != null && LinkPolicy.allowsInAppPage(url)) return true
    if (mainFrame) return false
    val lower = url?.trim()?.lowercase() ?: return false
    return lower == "about:blank" || lower == "about:srcdoc"
}

/** Whether this platform build has the in-app browser; where it does not, links open externally. */
internal expect val supportsInAppBrowser: Boolean

/** Deletes the in-app browser's cookies, site storage and cache: sites' logins included. */
internal expect suspend fun clearInAppBrowserData()
