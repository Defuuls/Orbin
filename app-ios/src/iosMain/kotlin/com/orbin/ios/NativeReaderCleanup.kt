package com.orbin.ios

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSUserDefaults

/** The SwiftUI reader's image caches listen for this and empty themselves. */
private const val CLEAR_NATIVE_CACHES = "OrbinClearNativeCaches"

/** Forgets the reader's hidden and selected threads and the threads it has loaded. Main thread. */
internal fun forgetNativeReaderState() {
    NSUserDefaults.standardUserDefaults.removeObjectForKey("orbin.native.hiddenThreads")
    NSUserDefaults.standardUserDefaults.removeObjectForKey("orbin.native.selectedThreadId")
    NativeUiThreads.clear()
}

/** Asks the reader's image caches to empty. Main thread. */
internal fun emptyNativeImageCaches() {
    NSNotificationCenter.defaultCenter.postNotificationName(CLEAR_NATIVE_CACHES, `object` = null)
}

/** [ReaderCleanup] for the running app: each step hops to the main thread the reader lives on. */
internal object NativeReaderCleanup : ReaderCleanup {
    override suspend fun clearImageCaches() = withContext(Dispatchers.Main.immediate) { emptyNativeImageCaches() }

    override suspend fun clearVideoCache() = clearNativeVideoCache()

    override suspend fun clearReaderState() {
        // The shared copy is removed first. The marker stays, so the file is not copied back.
        AppGraph.clearCopiedIosHiddenThreads()
        withContext(Dispatchers.Main.immediate) { forgetNativeReaderState() }
    }
}
