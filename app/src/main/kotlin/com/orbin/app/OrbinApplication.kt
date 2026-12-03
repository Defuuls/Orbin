package com.orbin.app

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import co.touchlab.kermit.Logger
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.orbin.core.common.link.InAppBrowser
import com.orbin.data.diagnostics.DiagnosticsRepositoryImpl
import com.orbin.data.repository.AndroidDownloadQueue
import com.orbin.data.settings.LegacySyncCleanup
import com.orbin.data.settings.LegacyThemeMigration
import com.orbin.data.worker.WatchScheduler
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Application entry point. `@HiltAndroidApp` triggers Hilt code generation and creates the
 * application-level dependency container. Implementing [SingletonImageLoader.Factory] hands Coil
 * the DI-built [ImageLoader], and [Configuration.Provider] supplies WorkManager a Hilt-aware
 * worker factory so the background thread-watch worker can be constructor-injected.
 */
@HiltAndroidApp
class OrbinApplication :
    Application(),
    SingletonImageLoader.Factory,
    Configuration.Provider {
    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    @Inject
    lateinit var workerFactory: Lazy<HiltWorkerFactory>

    @Inject
    lateinit var watchScheduler: Lazy<WatchScheduler>

    @Inject
    lateinit var diagnosticsRepository: Lazy<DiagnosticsRepositoryImpl>

    @Inject
    lateinit var downloadQueue: Lazy<AndroidDownloadQueue>

    @Inject
    lateinit var preferences: Lazy<DataStore<Preferences>>

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory.get())
                .build()

    override fun onCreate() {
        if (!BuildConfig.DEBUG) {
            Logger.setLogWriters(emptyList())
        }
        // The in-app browser's process (see InAppBrowser) gets its own WebView data directory and
        // nothing else: no workers, no download queue, no settings store, and above all not the
        // startup wipe below, which would delete the reader's live search data from under it.
        // Every injected field is Lazy, so this process constructs none of them.
        if (InAppBrowser.isBrowserProcess(getProcessName(), packageName)) {
            InAppBrowser.useBrowserDataDirectory()
            super.onCreate()
            return
        }
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Logger.d(tag = "OrbinApplication") { "Debug build initialized" }
        }

        // Before anything else that could throw: an uncaught exception during startup is exactly
        // the case this records, and a handler installed later would miss it.
        diagnosticsRepository.get().install()
        val crashLooping = diagnosticsRepository.get().isCrashLooping()
        // Schedule watched thread updates on a background dispatcher to avoid blocking startup.
        if (!crashLooping) {
            CoroutineScope(Dispatchers.Default).launch {
                watchScheduler.get().ensureScheduled()
            }
        }
        // Sync was removed; its saved login and pairing data must not linger on the device.
        CoroutineScope(Dispatchers.IO).launch {
            retireLegacyBrowsingCaches(this@OrbinApplication)
            removeLeftoverWebViewData(this@OrbinApplication)
            if (!crashLooping) {
                downloadQueue.get().prepare()
                LegacySyncCleanup.clear(preferences.get())
                LegacyThemeMigration.clear(preferences.get())
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader.get()
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object OrbinApplicationModule {
    @dagger.Provides
    @javax.inject.Singleton
    fun provideWorkManager(
        @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    ): androidx.work.WorkManager = androidx.work.WorkManager.getInstance(context)

    @dagger.Provides
    @javax.inject.Singleton
    fun provideOkHttpClient(
        @com.orbin.network.di.BaseOkHttp client: okhttp3.OkHttpClient,
    ): okhttp3.OkHttpClient = client
}
