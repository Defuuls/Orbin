package com.orbin.ios

/** Shared-logic test target only; production Android has its own browser in feature:browser. */
internal actual val supportsInAppBrowser: Boolean = false

internal actual suspend fun clearInAppBrowserData() = Unit
