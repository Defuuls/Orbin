package com.orbin.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.orbin.app.navigation.DisplayedFileSaver
import com.orbin.app.navigation.RepositoryDownloadsList
import com.orbin.app.redesign.AndroidServices
import com.orbin.app.redesign.AppServices
import com.orbin.app.redesign.threadArchiveAccess
import com.orbin.core.common.dispatchers.Dispatcher
import com.orbin.core.common.dispatchers.OrbinDispatcher
import com.orbin.core.common.network.DnsPrivacyMonitor
import com.orbin.core.model.PermanentContentFilter
import com.orbin.data.database.OrbinDatabase
import com.orbin.data.settings.BoardPreferencesStore
import com.orbin.data.settings.SettingsStore
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.AppUpdater
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.CatalogRepository
import com.orbin.domain.repository.ClipRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.ImageCacheRepository
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadArchiveRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.domain.repository.UpdateRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.repository.VideoCacheRepository
import com.orbin.domain.repository.WebSearchDataRepository
import com.orbin.domain.repository.WhatsNewRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.feature.settings.BackupService
import com.orbin.graph.SharedGraph
import com.orbin.graph.createSharedGraph
import com.orbin.media.share.MediaFileShare
import com.orbin.network.di.BaseOkHttp
import com.orbin.platform.AndroidClipboard
import com.orbin.platform.AndroidLibraryStore
import com.orbin.platform.AndroidShareSheet
import com.orbin.platform.SaveToLibrary
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderDiagnostics
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.require
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.ElementsIntoSet
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import javax.inject.Singleton

/**
 * Bridges the shared kotlin-inject graph (`:core:graph`, which iOS builds too) into Hilt.
 *
 * Hilt supplies the Android-only inputs — the OkHttp-backed client, the SQLCipher database, the
 * encrypted DataStore and the IO dispatcher — and re-exports what the graph builds from them, so
 * the sites, stores and repositories are constructed in one place for both platforms.
 */
@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions") // One provider per shared binding, with no platform behavior here.
object SharedGraphModule {
    @Provides
    @Singleton
    fun providesSharedGraph(
        @ApplicationContext context: Context,
        client: HttpClient,
        database: OrbinDatabase,
        preferences: DataStore<Preferences>,
        @Dispatcher(OrbinDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ): SharedGraph =
        createSharedGraph(
            client,
            database,
            preferences,
            ioDispatcher,
            offlineDirectory = context.filesDir.absolutePath,
        )

    @Provides
    fun providesJson(graph: SharedGraph): Json = graph.json

    @Provides
    fun providesSettingsStore(graph: SharedGraph): SettingsStore = graph.settingsStore

    @Provides
    fun providesBoardPreferencesStore(graph: SharedGraph): BoardPreferencesStore = graph.boardPreferences

    @Provides
    fun providesBookmarkRepository(graph: SharedGraph): BookmarkRepository = graph.bookmarks

    @Provides
    fun providesHistoryRepository(graph: SharedGraph): HistoryRepository = graph.history

    @Provides
    @Singleton
    fun providesBookmarkStatusRefresher(
        bookmarks: BookmarkRepository,
        providers: ProviderRegistry,
    ): BookmarkStatusRefresher =
        BookmarkStatusRefresher(bookmarks, fetch = { key ->
            // A removed site's bookmark is kept as it is: UnknownSite never marks it deleted.
            providers.require(key.provider).getThread(key.board, key.thread)
        })

    @Provides
    fun providesThreadMemoryRepository(graph: SharedGraph): ThreadMemoryRepository = graph.threadMemory

    @Provides
    fun providesMediaLibraryRepository(graph: SharedGraph): MediaLibraryRepository = graph.mediaLibrary

    @Provides
    fun providesBoardRepository(graph: SharedGraph): BoardRepository = graph.boards

    @Provides
    fun providesCatalogRepository(graph: SharedGraph): CatalogRepository = graph.catalog

    @Provides
    fun providesThreadRepository(graph: SharedGraph): ThreadRepository = graph.threads

    @Provides
    fun providesSavedThreadRepository(graph: SharedGraph): SavedThreadRepository = graph.savedThreads

    @Provides
    fun providesSearchRepository(graph: SharedGraph): SearchRepository = graph.search

    @Provides
    fun providesClipRepository(graph: SharedGraph): ClipRepository = graph.clips

    @Provides
    fun providesSettingsRepository(graph: SharedGraph): SettingsRepository = graph.settings

    @Provides
    fun providesBoardPreferencesRepository(graph: SharedGraph): BoardPreferencesRepository =
        graph.boardPreferencesRepository

    @Provides
    fun providesProviderRegistry(graph: SharedGraph): ProviderRegistry = graph.providerRegistry

    @Provides
    fun providesUserSiteRepository(graph: SharedGraph): UserSiteRepository = graph.userSites

    @Provides
    fun providesAddSiteUseCase(graph: SharedGraph): AddSiteUseCase = graph.addSite

    @Provides
    fun provideProviderDiagnostics(graph: SharedGraph): ProviderDiagnostics = graph.providerDiagnostics

    @Provides
    fun providesUpdateRepository(graph: SharedGraph): UpdateRepository = graph.updates

    @Provides
    fun providesThreadArchiveRepository(graph: SharedGraph): ThreadArchiveRepository = graph.threadArchive

    @Provides
    fun providesWhatsNewRepository(graph: SharedGraph): WhatsNewRepository = graph.whatsNew

    @Provides
    @ElementsIntoSet
    fun providesImageBoardProviders(graph: SharedGraph): Set<ImageBoardProvider> = graph.providers
}

/**
 * The one [AppServices] the redesigned screens read, built from the same [SharedGraph] and the
 * same Android-only singletons the old screens use. Hilt only assembles it; the screens receive it
 * through `LocalAppServices` and never touch Hilt.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppServicesModule {
    @Provides
    @Singleton
    @Suppress("LongParameterList") // One parameter per Android-only service the screens read.
    fun providesAppServices(
        graph: SharedGraph,
        downloads: DownloadRepository,
        bookmarkStatuses: BookmarkStatusRefresher,
        imageCache: ImageCacheRepository,
        videoCache: VideoCacheRepository,
        webSearch: WebSearchDataRepository,
        dns: DnsPrivacyMonitor,
        updater: AppUpdater,
        backup: BackupService,
        mediaFileShare: MediaFileShare,
        @ApplicationContext context: Context,
        @BaseOkHttp http: OkHttpClient,
    ): AppServices =
        AppServices(
            graph,
            AndroidServices(
                downloads,
                bookmarkStatuses,
                imageCache,
                videoCache,
                webSearch,
                dns,
                updater,
                backup,
                shareSheet = AndroidShareSheet(context),
                clipboard = AndroidClipboard(context),
                fileSaver =
                    DisplayedFileSaver(
                        library =
                            SaveToLibrary(
                                AndroidLibraryStore(context),
                                RepositoryDownloadsList(downloads),
                            ) { file -> !PermanentContentFilter.matches(file.fileName) },
                        stage = mediaFileShare::stageForLibrary,
                        enqueue = { url, name, privateTarget ->
                            downloads.enqueue(url, name, privateTarget = privateTarget)
                        },
                    ),
            ),
            archives =
                threadArchiveAccess(http) {
                    val reading =
                        graph.settings.settings
                            .first()
                            .threadReading
                    if (reading.deletedThreadArchive) setOf("4plebs") else emptySet()
                },
        )
}
