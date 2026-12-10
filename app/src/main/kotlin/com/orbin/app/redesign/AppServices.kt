package com.orbin.app.redesign

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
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
 * exist only on Android. It is built once, by the app's dependency module, and provided once at
 * the activity root through [LocalAppServices]. The screens read it there and never look anything
 * up themselves, so the new stack needs no injection framework; Phase 4 replaces only the module
 * that builds this object.
 *
 * Every builder below reads the one [graph], so a screen and the old stack share the same stores.
 */
class AppServices(
    val graph: SharedGraph,
    val android: AndroidServices,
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
                ),
            archives = null,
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
)

/**
 * The one [AppServices], provided by `MainActivity`. Static because it never changes: reading it
 * costs no recomposition tracking. Read it once at the top of a route and pass what the screen
 * needs down as parameters.
 */
val LocalAppServices = staticCompositionLocalOf<AppServices> { missingAppServices() }

/** What reading [LocalAppServices] without a provider does: fail with the reason, never build a graph. */
internal fun missingAppServices(): Nothing = error(MISSING_APP_SERVICES)

internal const val MISSING_APP_SERVICES =
    "AppServices was not provided. MainActivity provides it once at the root of its content; " +
        "a test that renders a redesigned route must provide LocalAppServices itself."
