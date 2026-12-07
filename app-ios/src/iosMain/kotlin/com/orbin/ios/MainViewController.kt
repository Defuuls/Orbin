package com.orbin.ios

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UserNotifications.UNUserNotificationCenter

private val sharedLock: AppLock by lazy { createAppLock() }
private val sharedManagedMedia: IosManagedMediaFiles by lazy { IosManagedMediaFiles() }
private val sharedDownloads: MediaDownloads by lazy {
    val graph = AppGraph
    ensureStagedStreamingFetch()
    MediaDownloads(
        graph.downloadDao,
        DeviceMediaStore(sharedManagedMedia),
        ktorMediaFetch(graph.client),
        graph.scope,
        durableFetch = IosBackgroundMediaFetch,
        mediaLibrary = graph.mediaLibrary,
        managedMediaFiles = sharedManagedMedia,
        mediaSettings = graph.settingsStore.settings,
    )
}
private val sharedBackupLazy = lazy { createDeviceBackup(AppGraph, sharedLock, sharedManagedMedia) }
private val sharedBackup: IosBackup by sharedBackupLazy
private val sharedCloudSyncLazy =
    lazy { createDeviceCloudSync(AppGraph, sharedLock, sharedBackup, sharedManagedMedia) }
private val sharedCloudSync: CloudSyncController by sharedCloudSyncLazy

private val appLockListenersLock = NSLock()
private val appLockListeners = mutableListOf<(LockState) -> Unit>()
private var appLockCollector: Job? = null

/**
 * Reports the app lock's state to the native SwiftUI reader, which has to cover itself when locked
 * or obscured. It starts the lock, which also installs the lifecycle observers that lock it, hide
 * it in the app switcher and end the private session.
 */
@Suppress("unused") // Called from Swift as MainViewControllerKt.observeAppLock(listener:).
fun observeAppLock(listener: (LockState) -> Unit): () -> Unit {
    val lock = sharedLock
    appLockListenersLock.lock()
    try {
        appLockListeners += listener
    } finally {
        appLockListenersLock.unlock()
    }
    if (appLockCollector == null) {
        appLockCollector =
            AppGraph.scope.launch {
                lock.state.collect { state ->
                    notifyAppLockListeners(state)
                }
            }
    }
    listener(lock.state.value)
    return {
        appLockListenersLock.lock()
        try {
            appLockListeners.remove(listener)
        } finally {
            appLockListenersLock.unlock()
        }
    }
}

private fun notifyAppLockListeners(state: LockState) {
    val snapshot =
        appLockListenersLock.let { l ->
            l.lock()
            try {
                appLockListeners.toList()
            } finally {
                l.unlock()
            }
        }
    snapshot.forEach { it(state) }
}

/**
 * Starts the shared app for the native reader: the downloads, the staged-playback fetch and the
 * lock's lifecycle observers all live in it.
 */
internal fun ensureNativeUiAppStarted() {
    sharedLock
    ensureStagedStreamingFetch()
}

/** The app's downloads, which the native reader saves through. */
internal fun nativeUiDownloads(): MediaDownloads = sharedDownloads

/** The app's JSON backup controller, shared with the native Settings tab. */
internal fun nativeUiBackup(): IosBackup = sharedBackup

/** The app's iCloud sync controller, shared with the native Settings tab. */
internal fun nativeUiCloudSync(): CloudSyncController = sharedCloudSync

/** Asks the owner to unlock, for the native reader's lock screen. */
@Suppress("unused") // Called from Swift as MainViewControllerKt.requestAppUnlock().
fun requestAppUnlock() {
    sharedLock.unlock()
}

private fun ensureStagedStreamingFetch() {
    // Strict encrypted DNS plays video from a copy fetched through this same client.
    if (StagedStreaming.fetch == null) {
        StagedStreaming.fetch = ktorMediaFetch(AppGraph.client)
    }
}

private fun backupIfInitialized(): IosBackup? = if (sharedBackupLazy.isInitialized()) sharedBackup else null

private fun cloudSyncIfInitialized(): CloudSyncController? =
    if (sharedCloudSyncLazy.isInitialized()) sharedCloudSync else null

private fun createAppLock(): AppLock {
    val graph = AppGraph
    val lockedExit = LockedExitCleanup(graph.scope, ::emptySystemWebCache)
    val lock =
        AppLock(
            graph.settingsStore.settings,
            graph.settingsStore::setBiometricLockEnabled,
            DeviceOwnerAuthenticator(),
            graph.scope,
        )
    // The app lives as long as this controller, so the observers are never removed.
    observe(UIApplicationDidBecomeActiveNotification) {
        lock.onForeground()
        notifyAppLockListeners(lock.state.value)
        if (!lock.state.value.locked && !lock.state.value.obscured) {
            cloudSyncIfInitialized()?.onForeground()
        }
        UNUserNotificationCenter.currentNotificationCenter().setBadgeCount(0, withCompletionHandler = null)
    }
    observe(UIApplicationWillResignActiveNotification) {
        lock.onResignActive()
        notifyAppLockListeners(lock.state.value)
        cloudSyncIfInitialized()?.onLocked()
    }
    observe(UIApplicationDidEnterBackgroundNotification) {
        com.orbin.domain.privacy.PrivacySession
            .forgetSession()
        lock.onBackground()
        notifyAppLockListeners(lock.state.value)
        if (lock.state.value.locked) backupIfInitialized()?.cancelPending()
        lockedExit.onLeavingApp(lockEnabled = lock.state.value.locked)
        // Leaving the app is when a background refresh is worth asking for.
        scheduleBackgroundRefresh()
    }
    return lock
}

private fun observe(
    name: String?,
    action: () -> Unit,
) {
    NSNotificationCenter.defaultCenter.addObserverForName(
        name,
        `object` = null,
        queue = null,
    ) { _ ->
        action()
    }
}

/** Also run for background launches, before any lazy image loader is requested. */
@OptIn(ExperimentalForeignApi::class)
internal fun retireLegacyIosImageCache() {
    val cacheDirectory =
        NSFileManager
            .defaultManager
            .URLForDirectory(
                directory = NSCachesDirectory,
                inDomain = NSUserDomainMask,
                appropriateForURL = null,
                create = true,
                error = null,
            )?.path ?: ""
    if (cacheDirectory.isNotBlank()) {
        val legacyCache = "$cacheDirectory/image_cache"
        val manager = NSFileManager.defaultManager
        check(!manager.fileExistsAtPath(legacyCache) || manager.removeItemAtPath(legacyCache, error = null)) {
            "Could not retire legacy image cache"
        }
    }
}
