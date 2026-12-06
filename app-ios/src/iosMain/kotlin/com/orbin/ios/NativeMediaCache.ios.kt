package com.orbin.ios

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSURLCache
import platform.Foundation.distantPast
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

internal actual suspend fun clearNativeVideoCache() =
    withContext(Dispatchers.Main.immediate) {
        NSURLCache.sharedURLCache.removeAllCachedResponses()
        suspendCancellableCoroutine<Unit> { continuation ->
            mediaDataStore.removeDataOfTypes(WKWebsiteDataStore.allWebsiteDataTypes(), NSDate.distantPast) {
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
    }
