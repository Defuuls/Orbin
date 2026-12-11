package com.orbin.app.redesign

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.orbin.app.navigation.DisplayedFileSaver
import com.orbin.app.search.SearchBindings
import com.orbin.app.settings.AndroidSettingsServices
import com.orbin.app.settings.SettingsGraph
import com.orbin.core.common.network.DnsPrivacyMonitor
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.AppUpdater
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.ImageCacheRepository
import com.orbin.domain.repository.VideoCacheRepository
import com.orbin.domain.repository.WebSearchDataRepository
import com.orbin.feature.settings.BackupService
import com.orbin.graph.SharedGraph
import com.orbin.platform.Clipboard
import com.orbin.platform.ShareSheet
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.feed.FeedReader
import com.orbin.presentation.feed.RepositoryFeedReader
import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryViewModel
import com.orbin.presentation.settings.SettingsStores
import com.orbin.presentation.thread.ThreadHostBindings
import com.orbin.presentation.thread.ThreadReaderPorts

/**
 * Everything the redesigned Android screens read: the shared graph, plus the few services that
 * exist only on Android. The app's dependency module builds it, and `MainActivity` holds that
 * binding lazily: the video client, DNS monitor, updater, backup and downloads are created the
 * first time a flagged route calls [LocalAppServices], not when the activity is created. The
 * screens read it there and never look anything up themselves, so the new stack needs no injection
 * framework; Phase 4 replaces only the module that builds this object.
 *
 * Every builder below reads the one [graph], so a screen and the old stack share the same stores.
 */
class AppServices(
    val graph: SharedGraph,
    val android: AndroidServices,
    private val archives: ArchiveAccess? = null,
) {
    fun searchBindings(): SearchBindings =
        SearchBindings(
            search = graph.search,
            boards = graph.boards,
            preferences = graph.boardPreferencesRepository,
            settings = graph.settings,
            sites = graph.providerRegistry,
        )

    fun feedReader(): FeedReader =
        RepositoryFeedReader(
            preferences = graph.boardPreferencesRepository,
            bookmarkRepository = graph.bookmarks,
            savedThreads = graph.savedThreads,
            settingsRepository = graph.settings,
            historyRepository = graph.history,
        )

    fun threadHostBindings(): ThreadHostBindings =
        ThreadHostBindings(
            sites = graph.providerRegistry,
            ports =
                ThreadReaderPorts(
                    threads = graph.threads,
                    bookmarks = graph.bookmarks,
                    memory = graph.threadMemory,
                    history = graph.history,
                    savedThreads = graph.savedThreads,
                    settings = graph.settings.settings,
                    boards = graph.boardPreferencesRepository,
                    savePage = { thread -> saveThreadPage(graph.threadArchive, android.downloads, thread) },
                ),
            archives = archives,
        )

    fun firstRunViewModel(): FirstRunViewModel =
        FirstRunViewModel(
            graph.providerRegistry,
            graph.boards,
            graph.boardPreferencesRepository,
            graph.settings,
        )

    fun libraryViewModel(tab: LibraryTab): LibraryViewModel =
        LibraryViewModel(
            sites = graph.providerRegistry,
            bookmarks = graph.bookmarks,
            history = graph.history,
            settings = graph.settings,
            memory = graph.threadMemory,
            boards = graph.boards,
            media = graph.mediaLibrary,
            downloads = android.downloads,
            statuses = android.bookmarkStatuses,
            initialTab = tab,
        )

    fun settingsGraph(context: Context): SettingsGraph =
        SettingsGraph(
            graph.providerRegistry,
            SettingsStores(
                graph.settings,
                graph.history,
                graph.search,
                android.downloads,
                graph.threadMemory,
                graph.bookmarks,
                graph.userSites,
                graph.addSite,
                graph.updates,
            ),
            AndroidSettingsServices(
                android.imageCache,
                android.videoCache,
                android.webSearch,
                android.dns,
                android.updater,
                android.backup,
                context.applicationContext,
            ),
        )
}

/** The services only Android has. Each is the app's single instance, never a copy. */
@Suppress("LongParameterList") // One property per Android-only service the screens read.
class AndroidServices(
    val downloads: DownloadRepository,
    val bookmarkStatuses: BookmarkStatusRefresher,
    val imageCache: ImageCacheRepository,
    val videoCache: VideoCacheRepository,
    val webSearch: WebSearchDataRepository,
    val dns: DnsPrivacyMonitor,
    val updater: AppUpdater,
    val backup: BackupService,
    val shareSheet: ShareSheet,
    val clipboard: Clipboard,
    val fileSaver: DisplayedFileSaver,
)

/**
 * Supplies [AppServices] on first use. `MainActivity` provides one that calls through to its lazy
 * binding, so reading the local does not build the services. A flagged route calls [get].
 */
fun interface AppServicesSource {
    fun get(): AppServices
}

/**
 * The one [AppServices], provided by `MainActivity`. Static because the supplier never changes:
 * reading it costs no recomposition tracking. Call [AppServicesSource.get] inside a flagged route
 * and pass what the screen needs down as parameters. With no provider, [get] fails with
 * [MISSING_APP_SERVICES] and never builds a graph; merely reading the local does not.
 */
val LocalAppServices = staticCompositionLocalOf<AppServicesSource> { AppServicesSource { missingAppServices() } }

/** What [AppServicesSource.get] does without a provider: fail with the reason, never build a graph. */
internal fun missingAppServices(): Nothing = error(MISSING_APP_SERVICES)

internal const val MISSING_APP_SERVICES =
    "AppServices was not provided. MainActivity provides it once at the root of its content; " +
        "a test that renders a redesigned route must provide LocalAppServices itself."
