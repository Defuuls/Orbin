package com.orbin.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.orbin.core.model.FormFactor
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UIKit.UIViewController
import platform.UserNotifications.UNUserNotificationCenter

/**
 * The app's root view controller, which the Swift side hosts full screen, built over [AppGraph]:
 * one HTTP client for the providers, image loading and saves, and one database for what the reader
 * keeps, shared with the background refresh.
 */
@OptIn(ExperimentalForeignApi::class)
@Suppress("FunctionName", "unused") // Called from Swift as MainViewControllerKt.MainViewController().
fun MainViewController(): UIViewController {
    IosStartupCrashes.install()
    // Decided before anything reads local state: a crash loop most likely comes from that state,
    // so safe mode must not depend on it, as on Android.
    val crashLooping = IosStartupCrashes.crashes.isCrashLooping
    val appearance = StatusBarAppearance()
    val content =
        ComposeUIViewController {
            var safeMode by remember { mutableStateOf(crashLooping) }
            if (safeMode) {
                IosSafeMode(
                    report = IosStartupCrashes.crashes::report,
                    onReset = {
                        IosStartupCrashes.resetLocalData()
                        safeMode = false
                    },
                    onContinue = { safeMode = false },
                )
            } else {
                val app = remember { sharedStartedApp }
                // A launch that stays up this long got going: it no longer counts towards safe mode.
                LaunchedEffect(Unit) {
                    delay(StartupCrashes.STARTUP_WINDOW_MILLIS)
                    IosStartupCrashes.crashes.launchSucceeded()
                }
                OrbinApp(
                    app.browser,
                    app.lock,
                    app.downloads,
                    app.backup,
                    formFactor(),
                    AppVersion(app.graph.appVersion, app.graph.appBuild),
                    app.graph.whatsNew,
                    app.graph.pages,
                    onStatusBarAppearance = appearance::setLightIcons,
                    cloudSync = app.cloudSync,
                )
            }
        }
    val controller = StatusBarRootController(content, appearance)
    attachPencil(content.view)
    return controller
}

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
        resolveSavedBoard = { provider, board ->
            composeBrowserIfInitialized()
                ?.boardDirectory
                ?.value
                ?.boards
                ?.firstOrNull {
                    it.provider.value == provider && it.board.id.value == board
                }?.board
        },
    )
}
private val sharedBackupLazy = lazy { createDeviceBackup(AppGraph, sharedLock, sharedManagedMedia) }
private val sharedBackup: IosBackup by sharedBackupLazy
private val sharedCloudSyncLazy =
    lazy { createDeviceCloudSync(AppGraph, sharedLock, sharedBackup, sharedManagedMedia) }
private val sharedCloudSync: CloudSyncController by sharedCloudSyncLazy
private val sharedBrowserLazy =
    lazy {
        val graph = AppGraph
        SingletonImageLoader.setSafe { context -> imageLoader(context, graph) }
        val browser =
            Browser(
                providers = graph.providers,
                bookmarks = graph.bookmarks,
                history = graph.history,
                boardPreferences = graph.boardPreferences,
                settings = graph.settingsStore,
                scope = graph.scope,
                notifier = graph.notifier,
                downloadDao = graph.downloadDao,
                onWatch = graph.notifier::requestPermission,
                threadMemory = graph.threadMemory,
                threadCopies = graph.savedThreads,
                networkMonitor = IosNetworkMonitor(),
                clipsRepository = graph.clips,
            )
        var pendingNotificationJob: Job? = null
        graph.notifier.attachNavigation { key ->
            pendingNotificationJob?.cancel()
            pendingNotificationJob =
                graph.scope.launch {
                    sharedLock.state.first { !it.locked && !it.obscured }
                    browser.openWatchedThread(key)
                }
        }
        observe(UIApplicationDidBecomeActiveNotification) {
            browser.watched.refresh()
        }
        browser
    }
private val sharedStartedApp: StartedApp by lazy { startApp() }

private val appLockListenersLock = platform.Foundation.NSLock()
private val appLockListeners = mutableListOf<(LockState) -> Unit>()
private var appLockCollector: Job? = null

/**
 * Reports the app lock's state to a root that is not [MainViewController], the native SwiftUI reader,
 * which has to cover itself the way [OrbinApp] does. It starts the lock, which also installs the
 * lifecycle observers that lock it, hide it in the app switcher and end the private session, so
 * the lock holds whichever root is on screen.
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
            }
    } else {
        listener(lock.state.value)
    }
    return {
        appLockListenersLock.lock()
        try {
            appLockListeners.remove(listener)
        } finally {
            appLockListenersLock.unlock()
        }
    }
}

/**
 * Starts the shared app for the native reader: the downloads, the staged-playback fetch and the
 * lock's lifecycle observers all live in it, whichever root is on screen.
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

/** What the app runs on, made once safe mode is out of the way. */
private class StartedApp(
    val graph: AppGraph,
    val browser: Browser,
    val lock: AppLock,
    val downloads: MediaDownloads,
    val backup: IosBackup,
    val cloudSync: CloudSyncController,
)

private fun ensureStagedStreamingFetch() {
    // Strict encrypted DNS plays video from a copy fetched through this same client.
    if (StagedStreaming.fetch == null) {
        StagedStreaming.fetch = ktorMediaFetch(AppGraph.client)
    }
}

private fun backupIfInitialized(): IosBackup? = if (sharedBackupLazy.isInitialized()) sharedBackup else null

private fun cloudSyncIfInitialized(): CloudSyncController? =
    if (sharedCloudSyncLazy.isInitialized()) sharedCloudSync else null

private fun composeBrowserIfInitialized(): Browser? =
    if (sharedBrowserLazy.isInitialized()) sharedBrowserLazy.value else null

private fun createAppLock(): AppLock {
    val graph = AppGraph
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
        if (!lock.state.value.locked && !lock.state.value.obscured) {
            cloudSyncIfInitialized()?.onForeground()
        }
        UNUserNotificationCenter.currentNotificationCenter().setBadgeCount(0, withCompletionHandler = null)
    }
    observe(UIApplicationWillResignActiveNotification) {
        lock.onResignActive()
        cloudSyncIfInitialized()?.onLocked()
    }
    observe(UIApplicationDidEnterBackgroundNotification) {
        com.orbin.domain.privacy.PrivacySession
            .forgetSession()
        lock.onBackground()
        if (lock.state.value.locked) backupIfInitialized()?.cancelPending()
        // Leaving the app is when a background refresh is worth asking for.
        scheduleBackgroundRefresh()
    }
    return lock
}

/**
 * Builds the Compose app over [AppGraph]: one HTTP client for the providers, image loading and saves,
 * and one database for what the reader keeps, shared with the background refresh.
 */
private fun startApp(): StartedApp {
    ensureNativeUiAppStarted()
    return StartedApp(
        AppGraph,
        sharedBrowserLazy.value,
        sharedLock,
        sharedDownloads,
        sharedBackup,
        sharedCloudSync,
    )
}

/** Coil over the app's Ktor client, with memory-only caching. */
@OptIn(ExperimentalForeignApi::class)
private fun imageLoader(
    context: PlatformContext,
    graph: AppGraph,
): ImageLoader =
    ImageLoader
        .Builder(context)
        .components { add(KtorNetworkFetcherFactory(httpClient = { graph.client })) }
        .diskCache(null)
        .crossfade(false)
        .build()

private fun observe(
    name: String?,
    action: () -> Unit,
) {
    NSNotificationCenter.defaultCenter.addObserverForName(
        name,
        `object` = null,
        queue = NSOperationQueue.mainQueue,
    ) { _ ->
        action()
    }
}

/** An iPad is a tablet, with Android's tablet column choice; everything else is a phone. */
private fun formFactor(): FormFactor =
    if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) FormFactor.TABLET else FormFactor.PHONE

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
