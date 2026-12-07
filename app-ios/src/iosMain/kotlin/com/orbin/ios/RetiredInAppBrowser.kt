package com.orbin.ios

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults
import platform.Foundation.distantPast
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

private const val RETIRED_BROWSER_DATA_KEY = "orbin.retiredInAppBrowserData"

/**
 * The in-app browser was removed. Earlier versions kept its sites' cookies, storage and cache in
 * the system's persistent web store, which nothing else in Orbin uses (search and the video
 * players have their own throwaway stores). This empties that store once after the update; the
 * flag stops it waking WebKit on every launch afterwards.
 */
internal suspend fun retireInAppBrowserData() {
    val defaults = NSUserDefaults.standardUserDefaults
    retireOnce(
        isDone = { defaults.boolForKey(RETIRED_BROWSER_DATA_KEY) },
        markDone = { defaults.setBool(true, forKey = RETIRED_BROWSER_DATA_KEY) },
        clear = {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { continuation ->
                    WKWebsiteDataStore
                        .defaultDataStore()
                        .removeDataOfTypes(WKWebsiteDataStore.allWebsiteDataTypes(), NSDate.distantPast) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                }
            }
        },
    )
}
