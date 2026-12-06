package com.orbin.ios

import platform.UIKit.UIDevice
import platform.WebKit.WKWebView
import platform.WebKit.WKWebsiteDataStore

internal actual val supportsWebM: Boolean
    get() {
        val parts =
            UIDevice.currentDevice.systemVersion
                .split('.')
                .mapNotNull(String::toIntOrNull)
        return (parts.firstOrNull() ?: 0) > 17 ||
            ((parts.firstOrNull() ?: 0) == 17 && (parts.getOrNull(1) ?: 0) >= 4)
    }

/**
 * Lets go of everything a video page holds. Blanking the page alone is not enough: WebKit keeps
 * the previous page, media player and decoder included, in its back-forward cache, and the view
 * itself lives until Kotlin's collector frees the wrapper. Unload the element first, then the page.
 */
internal fun WKWebView.tearDownMedia() {
    evaluateJavaScript(
        "document.querySelectorAll('video').forEach(function(v){v.pause();v.removeAttribute('src');v.load()})",
        null,
    )
    stopLoading()
    loadHTMLString("", baseURL = null)
}

/** One in-memory store for every video page, so they share a WebContent process. */
internal val mediaDataStore: WKWebsiteDataStore by lazy { WKWebsiteDataStore.nonPersistentDataStore() }

internal fun String.escapeHtmlAttribute(): String =
    replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
