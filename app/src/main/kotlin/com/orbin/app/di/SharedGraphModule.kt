package com.orbin.app.di

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import com.orbin.core.common.dispatchers.Dispatcher
import com.orbin.core.common.dispatchers.OrbinDispatcher
import com.orbin.data.database.OrbinDatabase
import com.orbin.data.deletedarchive.ArchiveTransport
import com.orbin.data.deletedarchive.DeletedThreadArchiveLookup
import com.orbin.data.deletedarchive.ShippedDeletedThreadArchiveRegistry
import com.orbin.data.settings.BoardPreferencesStore
import com.orbin.data.settings.SettingsStore
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.CatalogRepository
import com.orbin.domain.repository.ClipRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadArchiveRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.domain.repository.UpdateRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.repository.WhatsNewRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.graph.SharedGraph
import com.orbin.graph.createSharedGraph
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.archive.ArchiveLookup
import com.orbin.presentation.thread.ThreadHostBindings
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderDiagnostics
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.require
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.ElementsIntoSet
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import javax.inject.Inject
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

/** Repositories the shared Thread screen reads. The screen itself does not mention this bridge. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ThreadHostEntryPoint {
    fun threads(): ThreadRepository

    fun bookmarks(): BookmarkRepository

    fun history(): HistoryRepository

    fun threadMemory(): ThreadMemoryRepository

    fun savedThreads(): SavedThreadRepository

    fun settings(): SettingsRepository

    fun providerRegistry(): ProviderRegistry
}

@Composable
internal fun rememberThreadHostBindings(): ThreadHostBindings {
    val context = LocalContext.current.applicationContext
    return remember {
        val entry = EntryPointAccessors.fromApplication(context, ThreadHostEntryPoint::class.java)
        ThreadHostBindings(
            sites = entry.providerRegistry(),
            ports =
                ThreadReaderPorts(
                    threads = entry.threads(),
                    bookmarks = entry.bookmarks(),
                    memory = entry.threadMemory(),
                    history = entry.history(),
                    savedThreads = entry.savedThreads(),
                    settings = entry.settings().settings,
                ),
            archives = shippedArchiveAccess(),
        )
    }
}

/** 4plebs, still off. Building this does not open a connection. */
private fun shippedArchiveAccess(): ArchiveAccess {
    val registry =
        ShippedDeletedThreadArchiveRegistry(
            ArchiveTransport { error("Deleted-thread archives are off") },
        )
    val lookup = DeletedThreadArchiveLookup(registry)
    return ArchiveAccess(
        hostName = registry.all().first().displayName,
        lookup = ArchiveLookup { board, number -> lookup.lookup(board, number) },
    )
}

/** Repositories the Library model reads. The Android host builds the model; the model does not. */
@HiltViewModel
class LibraryBindings
    @Inject
    constructor(
        val bookmarks: BookmarkRepository,
        val history: HistoryRepository,
        val settings: SettingsRepository,
        val memory: ThreadMemoryRepository,
        val boards: BoardRepository,
        val sites: ProviderRegistry,
        val media: MediaLibraryRepository,
        val downloads: DownloadRepository,
        val statuses: BookmarkStatusRefresher,
    ) : ViewModel()

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface ScreenGraphPoint {
    fun sharedGraph(): SharedGraph
}
