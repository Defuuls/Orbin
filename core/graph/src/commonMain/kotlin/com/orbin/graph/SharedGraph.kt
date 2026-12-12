package com.orbin.graph

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.orbin.data.archive.ThreadArchiver
import com.orbin.data.database.OrbinDatabase
import com.orbin.data.provider.ProviderRegistryImpl
import com.orbin.data.repository.BoardRepositoryImpl
import com.orbin.data.repository.BookmarkRepositoryImpl
import com.orbin.data.repository.CatalogRepositoryImpl
import com.orbin.data.repository.HistoryRepositoryImpl
import com.orbin.data.repository.RoomClipRepository
import com.orbin.data.repository.RoomMediaLibraryRepository
import com.orbin.data.repository.RoomThreadMemoryRepository
import com.orbin.data.repository.SavedThreadRepositoryImpl
import com.orbin.data.repository.SearchRepositoryImpl
import com.orbin.data.repository.ThreadRepositoryImpl
import com.orbin.data.repository.UpdateRepositoryImpl
import com.orbin.data.settings.BoardPreferencesStore
import com.orbin.data.settings.SettingsRepositoryImpl
import com.orbin.data.settings.SettingsStore
import com.orbin.data.settings.UserSitesStore
import com.orbin.data.whatsnew.WhatsNewStore
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.CatalogRepository
import com.orbin.domain.repository.ClipRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SessionHistoryRepository
import com.orbin.domain.repository.SessionThreadMemoryRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.domain.repository.UpdateRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.domain.usecase.BuildReplyGraphUseCase
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.EngineSignature
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.InMemoryProviderDiagnostics
import com.orbin.provider.api.ProviderDiagnostics
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.SiteDetector
import com.orbin.provider.api.UserSite
import com.orbin.provider.common.HttpSiteDetector
import com.orbin.provider.lynxchan.LynxChanProvider
import com.orbin.provider.lynxchan.LynxChanSignature
import com.orbin.provider.lynxchan.LynxChanSite
import com.orbin.provider.lynxchan.api.KtorLynxChanApi
import com.orbin.provider.vichan.MediaUrlStyle
import com.orbin.provider.vichan.ThreadPath
import com.orbin.provider.vichan.VichanProvider
import com.orbin.provider.vichan.VichanSignature
import com.orbin.provider.vichan.VichanSite
import com.orbin.provider.vichan.api.KtorVichanApi
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath

/** The lenient parser the providers expect. Android and iOS both read through this one. */
val OrbinJson: Json =
    Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

/**
 * What Android and iOS build the app from, wired once in this class.
 *
 * The constructor takes what only a platform can make: the [HttpClient] (OkHttp engine on Android,
 * Darwin on iOS), the opened [OrbinDatabase] (encrypted on Android), the settings [DataStore] and
 * the dispatcher provider work runs on. Everything else is built here, the same way on both: the
 * sites, the settings stores and the database-backed repositories.
 *
 * A stored binding is created the first time it is read and then reused for this instance.
 * [addSite] is the exception: each read builds a new [AddSiteUseCase]. [settings] and
 * [boardPreferencesRepository] are one [SettingsRepositoryImpl].
 *
 * Create it with [createSharedGraph]. Tests subclass this and override the bindings they need;
 * the class stays abstract so the constructor is not a second entry point.
 */
@Suppress("UnnecessaryAbstractClass")
abstract class SharedGraph(
    private val client: HttpClient,
    private val database: OrbinDatabase,
    private val preferences: DataStore<Preferences>,
    private val dispatcher: CoroutineDispatcher,
    private val offlineDirectory: String? = null,
) {
    private val repositoryLifetime = RepositoryLifetime(dispatcher)
    private val scope: CoroutineScope
        get() = repositoryLifetime.scope

    /** Stop and await this graph's repository jobs before its caller closes the database. */
    suspend fun shutdown() = repositoryLifetime.shutdown()

    open val json: Json
        get() = OrbinJson

    open val settingsStore: SettingsStore by lazy { SettingsStore(preferences) }

    open val boardPreferences: BoardPreferencesStore by lazy { BoardPreferencesStore(preferences) }

    open val bookmarks: BookmarkRepository by lazy { BookmarkRepositoryImpl(database.bookmarkDao()) }

    open val history: HistoryRepository by lazy {
        SessionHistoryRepository(HistoryRepositoryImpl(database.historyDao()), settings.settings, scope)
    }

    open val providers: Set<ImageBoardProvider> by lazy { orbinProviders(client, json, dispatcher).toSet() }

    open val providerDiagnostics: ProviderDiagnostics by lazy { InMemoryProviderDiagnostics() }

    open val boards: BoardRepository by lazy {
        BoardRepositoryImpl(providerRegistry, database.boardDao(), dispatcher)
    }

    open val catalog: CatalogRepository by lazy { CatalogRepositoryImpl(providerRegistry) }

    open val threads: ThreadRepository by lazy {
        ThreadRepositoryImpl(providerRegistry, BuildReplyGraphUseCase(), dispatcher, savedThreads)
    }

    open val threadMemory: ThreadMemoryRepository by lazy {
        SessionThreadMemoryRepository(RoomThreadMemoryRepository(database.threadMemoryDao()), settings.settings)
    }

    open val mediaLibrary: MediaLibraryRepository by lazy { RoomMediaLibraryRepository(database.mediaLibraryDao()) }

    open val savedThreads: SavedThreadRepository by lazy { savedThreadRepository() }

    open val search: SearchRepository by lazy {
        SearchRepositoryImpl(providerRegistry, database.recentSearchDao(), database.savedSearchDao(), dispatcher)
    }

    open val clips: ClipRepository by lazy { RoomClipRepository(database.clipDao(), dispatcher) }

    private val settingsRepositoryImpl: SettingsRepositoryImpl by lazy {
        SettingsRepositoryImpl(settingsStore, boardPreferences)
    }

    open val settings: SettingsRepository
        get() = settingsRepositoryImpl

    open val boardPreferencesRepository: BoardPreferencesRepository
        get() = settingsRepositoryImpl

    open val providerRegistry: ProviderRegistry by lazy {
        ProviderRegistryImpl(providers, providerDiagnostics, userSites.sites, scope) { site ->
            userSiteProvider(site, client, json, dispatcher)
        }
    }

    open val userSites: UserSiteRepository by lazy { UserSitesStore(preferences) }

    /** Detection asks with its own redirect rules (see [HttpSiteDetector]), on the shared client. */
    private val siteDetector: SiteDetector by lazy {
        HttpSiteDetector(HttpSiteDetector.withoutRedirects(client), userSiteSignatures)
    }

    open val addSite: AddSiteUseCase
        get() = AddSiteUseCase(providerRegistry, userSites, siteDetector)

    open val updates: UpdateRepository by lazy { UpdateRepositoryImpl(client, dispatcher) }

    open val whatsNew: WhatsNewStore by lazy { WhatsNewStore(preferences) }

    // Whole threads saved as a page with their files, for keeps.
    open val threadArchive: ThreadArchiver by lazy { ThreadArchiver(client, dispatcher) }

    @Suppress("TooGenericExceptionCaught") // Optional cache pruning tolerates platform database failures.
    private fun savedThreadRepository(): SavedThreadRepository {
        val repository =
            SavedThreadRepositoryImpl(
                database.savedThreadDao(),
                dispatcher,
                offlineDirectory?.toPath(),
                automaticCopyDao = database.offlineThreadCopyDao(),
                canRetainAutomaticCopy = { key ->
                    bookmarks.getBookmark(key) != null ||
                        (!settings.settings.first().historySessionOnly && history.getEntry(key) != null)
                },
            )
        run {
            scope.launch {
                combine(
                    bookmarks.observeBookmarks(),
                    history.observeVisitedKeys(),
                    settings.settings,
                ) { saved, visited, options ->
                    saved.mapTo(mutableSetOf()) { it.key }.apply {
                        if (!options.historySessionOnly) addAll(visited)
                    }
                }.distinctUntilChanged().collect { retained ->
                    try {
                        repository.pruneAutomaticCopies(retained)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // The next collection update retries cleanup; foreground repositories remain available.
                    }
                }
            }
        }
        return repository
    }
}

/**
 * The sites the app reads, in display order. To add a site, add it here; Android and iOS both
 * pick it up. Usable without the graph (tests build providers over a mock engine).
 */
fun orbinProviders(
    client: HttpClient,
    json: Json = OrbinJson,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): List<ImageBoardProvider> {
    val vichan = VichanSite.Example
    val lynxChan = LynxChanSite.BbwChan
    return listOf(
        VichanProvider(vichan, KtorVichanApi(client, vichan.apiBaseUrl, json, vichan.threadPath), dispatcher),
        LynxChanProvider(lynxChan, KtorLynxChanApi(client, lynxChan.apiBaseUrl, json), dispatcher),
    )
}

/**
 * How detection recognises each engine a reader-added site can use. Keep it in step with
 * [userSiteProvider]: an engine listed here must be one it can build.
 */
val userSiteSignatures: List<EngineSignature> = listOf(VichanSignature, LynxChanSignature)

/**
 * The provider for a site the reader added, or null for an engine this build cannot read. Every
 * URL is the site's own root: the engines serve their JSON and files from the site itself.
 */
fun userSiteProvider(
    site: UserSite,
    client: HttpClient,
    json: Json = OrbinJson,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): ImageBoardProvider? =
    when (site.engine) {
        EngineKind.VICHAN -> {
            val vichan =
                VichanSite(
                    providerId = site.id,
                    displayName = site.displayName,
                    siteUrl = site.address.url,
                    apiBaseUrl = site.address.url + "/",
                    mediaBaseUrl = site.address.url,
                    thumbBaseUrl = site.address.url,
                    mediaUrlStyle = MediaUrlStyle.VICHAN,
                    threadPath = ThreadPath.RES,
                )
            VichanProvider(vichan, KtorVichanApi(client, vichan.apiBaseUrl, json, vichan.threadPath), dispatcher)
        }
        EngineKind.LYNXCHAN -> {
            val lynxChan = LynxChanSite(site.id, site.displayName, site.address.url)
            LynxChanProvider(lynxChan, KtorLynxChanApi(client, lynxChan.apiBaseUrl, json), dispatcher)
        }
        EngineKind.GENERIC, EngineKind.TINYIB, EngineKind.FOURCHAN, EngineKind.WAKABA -> null
    }

/** Makes the graph. Android and iOS each call this once per process. */
fun createSharedGraph(
    client: HttpClient,
    database: OrbinDatabase,
    preferences: DataStore<Preferences>,
    dispatcher: CoroutineDispatcher,
    offlineDirectory: String? = null,
): SharedGraph = SharedGraphInstance(client, database, preferences, dispatcher, offlineDirectory)

private class SharedGraphInstance(
    client: HttpClient,
    database: OrbinDatabase,
    preferences: DataStore<Preferences>,
    dispatcher: CoroutineDispatcher,
    offlineDirectory: String?,
) : SharedGraph(client, database, preferences, dispatcher, offlineDirectory)
