@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.orbin.ios

import com.orbin.data.settings.FixedNetworkConfigProvider
import com.orbin.data.settings.IosNativePersistenceMigration
import com.orbin.data.settings.LegacySyncCleanup
import com.orbin.data.settings.LegacyThemeMigration
import com.orbin.graph.createSharedGraph
import com.orbin.network.NetworkConfig
import com.orbin.provider.api.ImageBoardProvider
import io.ktor.client.engine.darwin.Darwin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPCookieStorage
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLCache
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSUserDomainMask
import platform.Foundation.distantPast

/**
 * Everything the app is built from, made once per process: the screens (`MainViewController`) and
 * the background refresh share it, so there is one database, one DataStore per file and one client
 * however the system launched the app. The background task can run with no screen made at all.
 */
internal object AppGraph {
    private val exceptionHandler =
        kotlinx.coroutines.CoroutineExceptionHandler { _, error ->
            platform.Foundation.NSLog(
                "AppGraph: Unhandled coroutine failure (%@)",
                error::class.simpleName ?: "Throwable",
            )
        }

    val scope =
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate + exceptionHandler,
        )

    /**
     * Live HTTPS and DNS-over-HTTPS settings. The HTTP client is built from this before the
     * DataStore is available, so it starts at Cloudflare with fallback allowed — the same default
     * Android ships — and [updateDoh] is called once settings load and whenever they change.
     */
    val networkConfig =
        FixedNetworkConfigProvider(
            NetworkConfig(userAgent = ORBIN_USER_AGENT),
        )

    /**
     * One HTTP client for the providers, image loading and saves, so every request looks the same.
     * Catalogs, threads and board lists always come from the site: iOS's URL cache otherwise served
     * them for up to a minute, so pulling to refresh showed the same page again. Sensitive response
     * and media bodies are no longer persisted in the system URL cache.
     *
     * Cookies sites set live in memory for the life of the process, as on Android: an ephemeral
     * session's cookie store is never written to disk, unlike the shared one.
     */
    val client =
        iosHttpClient(
            Darwin.create {
                configureSession {
                    setHTTPCookieStorage(NSURLSessionConfiguration.ephemeralSessionConfiguration.HTTPCookieStorage)
                    setURLCache(null)
                    setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
                }
                configureRequest { setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData) }
            },
            networkConfig,
        )

    private val database = openDatabase()

    /**
     * The sites, stores and repositories, built by the same shared graph Android uses. One
     * DataStore file holds both settings and board preferences, as on Android.
     */
    private val preferences = openMigratedPreferences()
    private val shared =
        createSharedGraph(
            client,
            database,
            preferences,
            Dispatchers.Default,
            offlineDirectory =
                (
                    NSSearchPathForDirectoriesInDomains(
                        NSApplicationSupportDirectory,
                        NSUserDomainMask,
                        true,
                    ).first() as String
                ) +
                    "/Orbin",
        )

    init {
        // Shared screens that are handed no image loader use Coil's singleton: make it this client's.
        installSharedImages()
        scope.launch(Dispatchers.IO) {
            retireLegacyIosImageCache()
            NSURLCache.sharedURLCache.removeAllCachedResponses()
            // Cookies earlier versions kept on disk, and any the system players set since.
            NSHTTPCookieStorage.sharedHTTPCookieStorage.removeCookiesSinceDate(NSDate.distantPast)
        }
        // The removed in-app browser's logins and site data; once, then never again.
        scope.launch { retireInAppBrowserData() }
        // Sync was removed; its saved login and pairing data must not linger on the device.
        scope.launch(Dispatchers.Default) {
            deleteLegacySyncKeychainItems()
            LegacySyncCleanup.clear(preferences)
            LegacyThemeMigration.clear(preferences)
        }
        // Apply the saved resolver as soon as settings are available, and again if the user
        // changes it. EncryptedDns updates the process-wide PrivacyContext that Swift registered
        // at launch, always requiring encryption; networkConfig updates the Ktor HTTPS policy;
        // SystemMediaPolicy decides whether the system's own players may stream at all.
        scope.launch(Dispatchers.Default) {
            shared.settingsStore.settings.collect { settings ->
                networkConfig.updateDoh(settings.dohProvider, settings.strictDohEnabled)
                EncryptedDns.apply(settings.dohProvider)
                SystemMediaPolicy.apply(settings)
            }
        }
    }

    val settingsStore = shared.settingsStore
    val settings = shared.settings
    val boardPreferences = shared.boardPreferences
    val boardRepository = shared.boards
    val bookmarks = shared.bookmarks
    val history = shared.history
    val threads = shared.threads
    val readerSettings = shared.settings
    val sites = shared.providerRegistry
    val userSites = shared.userSites
    val addSite = shared.addSite
    val providerRegistry = shared.providerRegistry
    val search = shared.search
    val updates = shared.updates
    val boardPreferencesRepository = shared.boardPreferencesRepository
    val boardsRepository = shared.boards
    val boardMembership = shared.boardPreferencesRepository
    val bookmarksRepository = shared.bookmarks
    val historyRepository = shared.history
    val threadRepository = shared.threads
    val threadMemory = shared.threadMemory
    val mediaLibrary = shared.mediaLibrary
    val savedThreads = shared.savedThreads
    val clips = shared.clips

    val whatsNew = shared.whatsNew

    // Whole threads saved as pages go beside saved files, in Orbin's folder in the Files app.
    val pages: ThreadPages by lazy {
        val threadsDir =
            (NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String) +
                "/Orbin/Threads"
        val manager = NSFileManager.defaultManager
        val protection =
            mapOf<Any?, Any?>(
                platform.Foundation.NSFileProtectionKey to
                    platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication,
            )
        val url = NSURL.fileURLWithPath(threadsDir, isDirectory = true)
        manager.createDirectoryAtURL(url, withIntermediateDirectories = true, attributes = protection, error = null)
        url.setResourceValue(true, forKey = platform.Foundation.NSURLIsExcludedFromBackupKey, error = null)
        ThreadPages(
            shared.threadArchive,
            threadsDir,
            threadUrl = { thread -> threadRepository.threadWebUrl(thread.key) },
        )
    }
    val downloadDao = database.downloadDao()
    val boards = shared.boards

    /**
     * The sites right now, read from the shared registry on each use so a site the reader adds or
     * removes shows up at once, and so every request passes the registry's built-in content filter.
     * Under the native UI tests' launch flag they answer from the bundled fixture instead.
     */
    val providers: List<ImageBoardProvider>
        get() = boardSources(shared.providerRegistry.all(), bundledDirectoryLaunch)

    /** Posts new replies on watched threads, and asks to once the reader first watches one. */
    val notifier = IosThreadNotifier()

    /**
     * The Android release this build was cut from, "158-Yuzu", which TestFlight's numbers-only
     * version cannot hold; the build writes it into Info.plist as OrbinVersionName. A build made in
     * Xcode without it falls back to the numeric version, "158".
     */
    val appVersion: String =
        infoString("OrbinVersionName")?.takeUnless { it.isBlank() }
            ?: infoString("CFBundleShortVersionString")
            ?: "ios"

    /** TestFlight's build number, "176.202609262351": the version code and the upload time. */
    val appBuild: String = infoString("CFBundleVersion").orEmpty()

    private fun infoString(key: String): String? = NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String

    /**
     * The shared store has to contain the previous reader's saved choices before anything reads
     * it. The copy is one small preferences file and, when present, the hidden-thread list.
     */
    private fun openMigratedPreferences() =
        openPreferences().also { opened ->
            runCatching {
                runBlocking(Dispatchers.IO) { migrateInstalledIosNativePersistence(opened) }
            }.onFailure { error ->
                platform.Foundation.NSLog(
                    "AppGraph: iOS persistence migration failed (%@)",
                    error::class.simpleName ?: "Throwable",
                )
            }
        }

    /** Drops the copied hidden-thread list. The reader's own file is cleared separately. */
    internal suspend fun clearCopiedIosHiddenThreads() {
        IosNativePersistenceMigration.clearHiddenThreads(preferences)
    }
}
