package com.orbin.ios

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSURLCache
import platform.Foundation.distantPast
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

/** The system's web cache, the one place iOS keeps recently loaded media on disk. */
internal suspend fun emptySystemWebCache() =
    withContext(Dispatchers.Main.immediate) { NSURLCache.sharedURLCache.removeAllCachedResponses() }

internal actual suspend fun clearNativeVideoCache() =
    withContext(Dispatchers.Main.immediate) {
        emptySystemWebCache()
        suspendCancellableCoroutine<Unit> { continuation ->
            mediaDataStore.removeDataOfTypes(WKWebsiteDataStore.allWebsiteDataTypes(), NSDate.distantPast) {
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
    }
