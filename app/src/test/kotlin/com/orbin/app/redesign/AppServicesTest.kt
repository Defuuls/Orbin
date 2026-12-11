package com.orbin.app.redesign

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.common.truth.Truth.assertThat
import com.orbin.app.navigation.DisplayedFileSaver
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedThreadSummary
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.testing.repository.FakeAppUpdater
import com.orbin.core.testing.repository.FakeBoardPreferencesRepository
import com.orbin.core.testing.repository.FakeBoardRepository
import com.orbin.core.testing.repository.FakeBookmarkRepository
import com.orbin.core.testing.repository.FakeDnsPrivacyMonitor
import com.orbin.core.testing.repository.FakeDownloadRepository
import com.orbin.core.testing.repository.FakeHistoryRepository
import com.orbin.core.testing.repository.FakeProviderRegistry
import com.orbin.core.testing.repository.FakeSearchRepository
import com.orbin.core.testing.repository.FakeSettingsRepository
import com.orbin.core.testing.repository.FakeUpdateRepository
import com.orbin.data.archive.ThreadArchiver
import com.orbin.data.database.OrbinDatabase
import com.orbin.data.settings.BoardPreferencesStore
import com.orbin.data.settings.SettingsStore
import com.orbin.data.whatsnew.WhatsNewStore
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.CatalogRepository
import com.orbin.domain.repository.ClipRepository
import com.orbin.domain.repository.ImageCacheRepository
import com.orbin.domain.repository.InMemoryMediaLibraryRepository
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.repository.VideoCacheRepository
import com.orbin.domain.repository.WebSearchDataRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.feature.settings.BackupService
import com.orbin.feature.settings.BackupSummary
import com.orbin.graph.SharedGraph
import com.orbin.platform.Clipboard
import com.orbin.platform.LibraryStore
import com.orbin.platform.PhotosConsent
import com.orbin.platform.SaveToLibrary
import com.orbin.platform.ShareSheet
import com.orbin.platform.StoreExport
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderDiagnostics
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import io.ktor.client.HttpClient
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.Assert.assertThrows
import org.junit.Test

class AppServicesTest {
    /** A route rendered without the activity root must fail loudly, never build a second graph. */
    @Test
    fun aMissingProviderFailsWithItsReason() {
        val failure = assertThrows(IllegalStateException::class.java) { missingAppServices() }
        assertThat(failure).hasMessageThat().isEqualTo(MISSING_APP_SERVICES)
    }

    @Test
    fun theReasonNamesWhoProvidesIt() {
        assertThat(MISSING_APP_SERVICES).contains("MainActivity")
        assertThat(MISSING_APP_SERVICES).contains("LocalAppServices")
    }

    @Test
    fun searchBindingsUseTheGraphRepositories() {
        val harness = Harness()
        val bindings = harness.services.searchBindings()
        assertThat(bindings.search).isSameInstanceAs(harness.search)
        assertThat(bindings.boards).isSameInstanceAs(harness.boards)
        assertThat(bindings.preferences).isSameInstanceAs(harness.preferences)
        assertThat(bindings.settings).isSameInstanceAs(harness.settings)
        assertThat(bindings.sites).isSameInstanceAs(harness.sites)
    }

    @Test
    fun feedReaderUsesTheGraphRepositories() =
        runTest {
            val harness = Harness()
            val reader = harness.services.feedReader()
            val provider = ProviderId("fourchan")
            assertThat(reader.subscribed(provider))
                .isSameInstanceAs(harness.preferences.observeSubscribedBoards(provider))
            assertThat(reader.starred(provider)).isSameInstanceAs(harness.preferences.observeFavoriteBoards(provider))
            harness.preferences.setFeedThreadLimit(provider, BoardId("diy"), FeedThreadLimit.SIX)
            assertThat(reader.limits(provider, setOf(BoardId("diy"))).first())
                .containsEntry(BoardId("diy"), FeedThreadLimit.SIX)
            assertThat(reader.bookmarks.first().map { it.title }).containsExactly("watched one")
            assertThat(reader.savedKeys.first()).containsExactly(harness.savedKey)
            assertThat(reader.readKeys.first()).containsExactly(harness.historyKey)
            assertThat(reader.catalogLayout.first()).isEqualTo(FeedLayout.Card)
            assertThat(reader.hidePatterns.first()).containsExactly("spam")
            assertThat(reader.layoutOverrides.first()).containsEntry("home", FeedLayout.Compact)
        }

    @Test
    fun threadBindingsUseTheGraphAndNoArchive() {
        val harness = Harness()
        val thread = harness.services.threadHostBindings()
        assertThat(thread.sites).isSameInstanceAs(harness.sites)
        assertThat(thread.archives).isNull()
        assertThat(thread.ports.threads).isSameInstanceAs(harness.threads)
        assertThat(thread.ports.bookmarks).isSameInstanceAs(harness.bookmarks)
        assertThat(thread.ports.memory).isSameInstanceAs(harness.memory)
        assertThat(thread.ports.history).isSameInstanceAs(harness.history)
        assertThat(thread.ports.savedThreads).isSameInstanceAs(harness.savedThreads)
        assertThat(thread.ports.settings).isSameInstanceAs(harness.settings.settings)
    }

    @Test
    fun firstRunViewModelUsesTheGraph() {
        val harness = Harness()
        onMain {
            val model = harness.services.firstRunViewModel()
            try {
                assertThat(model.field("registry")).isSameInstanceAs(harness.sites)
                assertThat(model.field("sites")).isSameInstanceAs(harness.sites)
                assertThat(model.field("boardRepository")).isSameInstanceAs(harness.boards)
                assertThat(model.field("preferences")).isSameInstanceAs(harness.preferences)
                assertThat(model.field("settingsRepository")).isSameInstanceAs(harness.settings)
            } finally {
                model.cancelChildren()
            }
        }
    }

    @Test
    fun libraryViewModelUsesTheGraphAndAndroidServices() {
        val harness = Harness()
        onMain {
            val model = harness.services.libraryViewModel(LibraryTab.HISTORY)
            try {
                val page = (model.state.value as ScreenState.Content<LibraryPage>).data
                assertThat(page.tab).isEqualTo(LibraryTab.HISTORY)
                assertThat(model.field("sites")).isSameInstanceAs(harness.sites)
                assertThat(model.field("bookmarks")).isSameInstanceAs(harness.bookmarks)
                assertThat(model.field("history")).isSameInstanceAs(harness.history)
                assertThat(model.field("settings")).isSameInstanceAs(harness.settings)
                assertThat(model.field("memory")).isSameInstanceAs(harness.memory)
                assertThat(model.field("boards")).isSameInstanceAs(harness.boards)
                assertThat(model.field("media")).isSameInstanceAs(harness.media)
                assertThat(model.field("downloads")).isSameInstanceAs(harness.downloads)
                assertThat(model.field("statuses")).isSameInstanceAs(harness.statuses)
            } finally {
                model.cancelChildren()
            }
        }
    }

    @Test
    fun settingsGraphUsesTheGraphAndAndroidServices() =
        runTest {
            val harness = Harness()
            val graph = harness.services.settingsGraph(harness.context)
            assertThat(graph.registry).isSameInstanceAs(harness.sites)
            assertThat(graph.stores.repository).isSameInstanceAs(harness.settings)
            assertThat(graph.stores.history).isSameInstanceAs(harness.history)
            assertThat(graph.stores.search).isSameInstanceAs(harness.search)
            assertThat(graph.stores.downloads).isSameInstanceAs(harness.downloads)
            assertThat(graph.stores.memory).isSameInstanceAs(harness.memory)
            assertThat(graph.stores.bookmarks).isSameInstanceAs(harness.bookmarks)
            assertThat(graph.stores.userSites).isSameInstanceAs(harness.userSites)
            assertThat(graph.stores.addSite).isSameInstanceAs(harness.addSite)
            assertThat(graph.stores.updates).isSameInstanceAs(harness.updates)
            assertThat(graph.services.field("context")).isSameInstanceAs(harness.context)
            assertThat(graph.services.dnsFallback).isSameInstanceAs(harness.dns.usingSystemFallback)
            assertThat(graph.services.strictMonitor).isSameInstanceAs(harness.dns.strictMode)
            assertThat(graph.services.checkOnLaunch).isSameInstanceAs(harness.updater.checkOnLaunch)
            assertThat(graph.services.imageCacheBytes()).isEqualTo(11L)
            assertThat(graph.services.videoCacheBytes()).isEqualTo(22L)
            graph.services.clearImageCache()
            graph.services.clearVideoCache()
            graph.services.clearWebSearchData()
            assertThat(harness.images.cleared).isTrue()
            assertThat(harness.videos.cleared).isTrue()
            assertThat(harness.webSearch.cleared).isTrue()
            graph.services.setStrictMode(true)
            assertThat(harness.dns.strictMode.first()).isTrue()
            graph.services.setCheckOnLaunch(false)
            assertThat(harness.updater.checkOnLaunch.value).isFalse()
            val imported = graph.services.importBackup("payload")
            assertThat(imported.boards).isEqualTo(3)
            assertThat(imported.bookmarks).isEqualTo(4)
            assertThat(imported.searches).isEqualTo(5)
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun onMain(block: () -> Unit) {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    try {
        block()
    } finally {
        Dispatchers.resetMain()
    }
}

private fun Any.field(name: String): Any? {
    var type: Class<*>? = javaClass
    while (type != null) {
        val found = type.declaredFields.firstOrNull { it.name == name }
        if (found != null) {
            found.isAccessible = true
            return found.get(this)
        }
        type = type.superclass
    }
    error("$javaClass has no field $name; fields are ${javaClass.declaredFields.joinToString { it.name }}")
}

private fun ViewModel.cancelChildren() {
    val job = viewModelScope.coroutineContext.job
    job.cancel()
    // Join before the caller drops Dispatchers.Main. A child on Default otherwise resumes the
    // parent after resetMain and the next runTest reports that as its own failure.
    runBlocking { job.join() }
}

private class Harness {
    val watchedKey = key(1)
    val historyKey = key(2)
    val savedKey = key(3)
    val search = FakeSearchRepository()
    val boards = FakeBoardRepository()
    val preferences =
        FakeBoardPreferencesRepository(
            subscribed = setOf(BoardId("diy")),
            favorites = setOf(BoardId("wg")),
        )
    val settings =
        FakeSettingsRepository(
            AppSettings(
                catalogMode = CatalogMode.CARD,
                hiddenThreadPatterns = listOf("spam"),
                feedLayoutBySurface = mapOf("home" to CatalogMode.LIST),
            ),
        )
    val sites = FakeProviderRegistry()
    val bookmarks =
        FakeBookmarkRepository(
            listOf(Bookmark(watchedKey, title = "watched one", createdAtMillis = 1L, isWatched = true)),
        )
    val history = FakeHistoryRepository(listOf(HistoryEntry(historyKey, title = "read", lastVisitedMillis = 2L)))
    val memory = InMemoryThreadMemoryRepository()
    val media = InMemoryMediaLibraryRepository()
    val threads = mockk<ThreadRepository>()
    val savedThreads =
        mockk<SavedThreadRepository> {
            every { observeSaved() } returns MutableStateFlow(listOf(SavedThreadSummary(savedKey, "kept", 3L, 4)))
        }
    val userSites = mockk<UserSiteRepository>()
    val addSite = AddSiteUseCase(sites, userSites, SiteDetector { SiteDetection.Unreachable })
    val updates = FakeUpdateRepository()
    val downloads = FakeDownloadRepository()
    val statuses = BookmarkStatusRefresher(bookmarks, fetch = { error("library wiring does not fetch") })
    val images = FixedImageCache()
    val videos = FixedVideoCache()
    val webSearch = FixedWebSearch()
    val dns = FakeDnsPrivacyMonitor()
    val updater = FakeAppUpdater()
    val backup =
        mockk<BackupService> {
            coEvery { importFromJson(any(), any()) } returns
                Result.success(
                    BackupSummary(
                        exportedAt = "t",
                        subscribedBoards = 2,
                        favoriteBoards = 1,
                        bookmarks = 4,
                        savedSearches = 5,
                    ),
                )
        }
    val context =
        mockk<Context> {
            every { applicationContext } returns this@mockk
        }
    val services =
        AppServices(
            WiringGraph(this),
            AndroidServices(
                downloads,
                statuses,
                images,
                videos,
                webSearch,
                dns,
                updater,
                backup,
                shareSheet = mockk<ShareSheet>(),
                clipboard = mockk<Clipboard>(),
                fileSaver =
                    DisplayedFileSaver(
                        library =
                            SaveToLibrary(
                                object : LibraryStore {
                                    override suspend fun copyPrivate(
                                        sourcePath: String,
                                        fileName: String,
                                    ): String? = null

                                    override suspend fun exportToPhotos(
                                        sourcePath: String,
                                        fileName: String,
                                        mimeType: String?,
                                        consent: PhotosConsent,
                                    ): StoreExport = StoreExport.Denied
                                },
                                downloads = { _ -> true },
                                permit = { _ -> true },
                            ),
                        stage = { _, _ -> null },
                        enqueue = { _, _, _ -> -1L },
                    ),
            ),
        )
}

private class FixedImageCache : ImageCacheRepository {
    var cleared = false

    override suspend fun usageBytes(): Long = 11L

    override suspend fun clear() {
        cleared = true
    }
}

private class FixedVideoCache : VideoCacheRepository {
    var cleared = false

    override suspend fun usageBytes(): Long = 22L

    override suspend fun clear() {
        cleared = true
    }

    override suspend fun clearExceptOpenVideos() = Unit

    override suspend fun setMaxCacheBytes(bytes: Long) = Unit
}

private class FixedWebSearch : WebSearchDataRepository {
    var cleared = false

    override suspend fun clear() {
        cleared = true
    }
}

private fun key(thread: Long) = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(thread))

/**
 * A [SharedGraph] whose stores are the test doubles [AppServices] should pass through.
 * The platform constructor arguments are never read: every builder uses the overrides below.
 */
private class WiringGraph(
    private val harness: Harness,
) : SharedGraph(
        client = mockk<HttpClient>(relaxed = true),
        database = mockk<OrbinDatabase>(relaxed = true),
        preferences = mockk<DataStore<Preferences>>(relaxed = true),
        dispatcher = Dispatchers.Unconfined,
    ) {
    override val search get() = harness.search
    override val boards get() = harness.boards
    override val boardPreferencesRepository get() = harness.preferences
    override val settings get() = harness.settings
    override val providerRegistry get() = harness.sites
    override val bookmarks get() = harness.bookmarks
    override val history get() = harness.history
    override val threadMemory get() = harness.memory
    override val mediaLibrary get() = harness.media
    override val threads get() = harness.threads
    override val savedThreads get() = harness.savedThreads
    override val userSites get() = harness.userSites
    override val addSite get() = harness.addSite
    override val updates get() = harness.updates

    override val json: Json get() = unused()
    override val settingsStore: SettingsStore get() = unused()
    override val boardPreferences: BoardPreferencesStore get() = unused()
    override val providers: Set<ImageBoardProvider> get() = unused()
    override val providerDiagnostics: ProviderDiagnostics get() = unused()
    override val catalog: CatalogRepository get() = unused()
    override val clips: ClipRepository get() = unused()
    override val whatsNew: WhatsNewStore get() = unused()
    override val threadArchive: ThreadArchiver get() = unused()

    private fun unused(): Nothing = error("AppServices does not read this binding")
}
