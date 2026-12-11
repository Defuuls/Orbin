package com.orbin.presentation.settings

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.FormFactor
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SavedSearch
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.UpdateStatus
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.UpdateRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class MemorySettings(
    initial: AppSettings = AppSettings.Default,
) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state

    private fun edit(block: (AppSettings) -> AppSettings) {
        state.value = block(state.value)
    }

    override suspend fun setAccentTheme(value: AccentTheme) = edit { it.copy(accentTheme = value) }

    override suspend fun setThreadLayout(value: ThreadLayout) = edit { it.copy(threadLayout = value) }

    override suspend fun setAutoScrollToLastSeen(value: Boolean) = edit { it.copy(autoScrollToLastSeen = value) }

    override suspend fun setCollectionNewestFirst(value: Boolean) = edit { it.copy(collectionNewestFirst = value) }

    override suspend fun setShowStickyThreads(value: Boolean) = edit { it.copy(showStickyThreads = value) }

    override suspend fun setHistorySessionOnly(value: Boolean) = edit { it.copy(historySessionOnly = value) }

    override suspend fun setPrivateSavedFiles(value: Boolean) = edit { it.copy(privateSavedFiles = value) }

    override suspend fun setAskBeforePhotos(value: Boolean) = edit { it.copy(askBeforePhotos = value) }

    override suspend fun setShowSavedMediaTab(value: Boolean) = edit { it.copy(showSavedMediaTab = value) }

    override suspend fun setFullscreenAutoAdvance(value: Boolean) = edit { it.copy(fullscreenAutoAdvance = value) }

    override suspend fun setHiddenThreadPatterns(value: List<String>) = edit { it.copy(hiddenThreadPatterns = value) }

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) = edit { it.copy(postFilterRules = value) }

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) = edit { it.copy(playbackPreferences = it.playbackPreferences.withSettings(scope, settings)) }

    override suspend fun setDeepMediaScan(enabled: Boolean) = edit { it.copy(deepMediaScan = enabled) }

    override suspend fun setOpenThreadComments(enabled: Boolean) = edit { it.copy(openThreadComments = enabled) }

    override suspend fun setThemeMode(mode: AppThemeMode) = edit { it.copy(themeMode = mode) }

    override suspend fun setAmoled(enabled: Boolean) = edit { it.copy(amoled = enabled) }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) = edit { it.copy(biometricLockEnabled = enabled) }

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) = edit { it.copy(screenPrivacyEnabled = enabled) }

    override suspend fun setDohProvider(provider: DohProvider) = edit { it.copy(dohProvider = provider) }

    override suspend fun setStrictDohEnabled(enabled: Boolean) = edit { it.copy(strictDohEnabled = enabled) }

    override suspend fun setSaveSearchHistory(enabled: Boolean) = edit { it.copy(saveSearchHistory = enabled) }

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) = edit { it.copy(saveBrowsingHistory = enabled) }

    override suspend fun setOnboardingCompleted(completed: Boolean) = edit { it.copy(onboardingCompleted = completed) }

    override suspend fun setActiveProviderId(id: ProviderId) = edit { it.copy(activeProviderId = id.value) }

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) = edit {
        when (formFactor) {
            FormFactor.FOLDABLE -> it.copy(unfoldedFeedColumns = columns)
            FormFactor.TABLET -> it.copy(tabletFeedColumns = columns)
            FormFactor.PHONE -> it
        }
    }

    override suspend fun setCatalogMode(mode: CatalogMode) = edit { it.copy(catalogMode = mode) }

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) = edit { it.copy(sharpPreviews = mode) }

    override suspend fun setVideoCacheMegabytes(megabytes: Int) = edit { it.copy(videoCacheMegabytes = megabytes) }

    override suspend fun setSyncViewMode(mode: com.orbin.core.model.SyncViewMode) =
        edit { it.copy(syncViewMode = mode) }

    override suspend fun setSyncNavigationStyle(style: com.orbin.core.model.SyncNavigationStyle) =
        edit { it.copy(syncNavigationStyle = style) }

    override suspend fun setSyncFabAction(action: com.orbin.core.model.SyncFabAction) =
        edit {
            it.copy(syncFabAction = action)
        }

    override suspend fun setSyncDynamicColor(enabled: Boolean) = edit { it.copy(syncDynamicColor = enabled) }

    override suspend fun setHideBarsOnScroll(enabled: Boolean) = edit { it.copy(hideBarsOnScroll = enabled) }

    override suspend fun setBackOpensDrawer(enabled: Boolean) = edit { it.copy(backOpensDrawer = enabled) }

    override suspend fun setDimScreen(enabled: Boolean) = edit { it.copy(dimScreen = enabled) }

    override suspend fun setThreadReadingSettings(settings: com.orbin.core.model.ThreadReadingSettings) =
        edit { it.copy(threadReading = settings) }

    override suspend fun setTintedMediaBackground(enabled: Boolean) = edit { it.copy(tintedMediaBackground = enabled) }

    override suspend fun setMediaPreload(preload: MediaPreload) = edit { it.copy(mediaPreload = preload) }

    override suspend fun setMarkReadOnScroll(enabled: Boolean) = edit { it.copy(markReadOnScroll = enabled) }

    override suspend fun setPeekMediaOnLongPress(enabled: Boolean) = edit { it.copy(peekMediaOnLongPress = enabled) }

    override suspend fun setCardAutoplay(mode: CardAutoplayMode) = edit { it.copy(cardAutoplay = mode) }

    override suspend fun setNightSchedule(schedule: NightSchedule) = edit { it.copy(nightSchedule = schedule) }

    override suspend fun setCustomColor(argb: Long?) = edit { it.copy(customColorArgb = argb) }

    override suspend fun setReaderFonts(fonts: ReaderFonts) = edit { it.copy(readerFonts = fonts) }

    override suspend fun setSavedThemes(themes: List<String>) = edit { it.copy(savedThemes = themes) }

    override suspend fun setApolloSwipeConfig(config: ApolloSwipeConfig) = edit { it.copy(apolloSwipeConfig = config) }

    override suspend fun setSwipeSettings(settings: SwipeSettings) = edit { it.copy(swipeSettings = settings) }

    override suspend fun setAndroidReaderSettings(settings: AndroidReaderSettings) =
        edit {
            it.copy(androidReader = settings)
        }

    override suspend fun setNativeLaunchBoard(value: String) = edit { it.copy(nativeLaunchBoard = value) }

    override suspend fun setSwipeAnywhereToGoBack(enabled: Boolean) = edit { it.copy(swipeAnywhereToGoBack = enabled) }

    override suspend fun setIosDisplayPreferences(
        compactPosts: Boolean,
        largeCards: Boolean,
        commentTheme: String,
        textSize: String,
    ) = edit {
        it.copy(
            iosCompactPosts = compactPosts,
            iosLargeCards = largeCards,
            iosCommentTheme = commentTheme,
            iosTextSize = textSize,
        )
    }
}

internal class MemoryHistory : HistoryRepository {
    val entries = MutableStateFlow<List<com.orbin.core.model.HistoryEntry>>(emptyList())

    override fun observeHistory() = entries

    override fun observeVisitedKeys(): Flow<Set<ThreadKey>> = entries.map { list -> list.map { it.key }.toSet() }

    override suspend fun getEntry(key: ThreadKey) = entries.value.firstOrNull { it.key == key }

    override suspend fun record(entry: com.orbin.core.model.HistoryEntry) {
        entries.value = entries.value + entry
    }

    override suspend fun updateScrollPosition(
        key: ThreadKey,
        postId: com.orbin.core.model.PostId,
        offsetPx: Int,
    ) = Unit

    override suspend fun clear() {
        entries.value = emptyList()
    }
}

internal class MemorySearch : SearchRepository {
    var queries = listOf("cats")

    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> = OrbinResult.Success(emptyList())

    override fun observeRecentQueries() = MutableStateFlow(queries)

    override suspend fun recordQuery(text: String) = Unit

    override suspend fun clearRecentQueries() {
        queries = emptyList()
    }

    override fun observeSavedSearches() = MutableStateFlow<List<SavedSearch>>(emptyList())

    override suspend fun saveSearch(search: SavedSearch) = 0L

    override suspend fun deleteSearch(id: Long) = Unit
}

internal class MemoryDownloads : DownloadRepository {
    var historyCleared = false

    override fun observeDownloads() = MutableStateFlow<List<DownloadRecord>>(emptyList())

    override suspend fun enqueue(
        url: String,
        fileName: String,
        boardId: String?,
        threadId: Long?,
        threadTitle: String?,
        mediaContext: com.orbin.core.model.DownloadMediaContext?,
        privateTarget: Boolean,
    ) = 0L

    override suspend fun refreshStatuses() = Unit

    override suspend fun clearHistory() {
        historyCleared = true
    }

    override suspend fun retry(id: Long) = 0L

    override suspend fun writeTextFile(
        fileName: String,
        content: String,
    ) = true
}

internal class MemoryBookmarks : BookmarkRepository {
    override fun observeBookmarks() = MutableStateFlow<List<com.orbin.core.model.Bookmark>>(emptyList())

    override fun observeBookmark(key: ThreadKey) = MutableStateFlow(null)

    override suspend fun getBookmark(key: ThreadKey) = null

    override suspend fun addBookmark(bookmark: com.orbin.core.model.Bookmark) = Unit

    override suspend fun removeBookmark(key: ThreadKey) = Unit

    override suspend fun setWatched(
        key: ThreadKey,
        watched: Boolean,
    ) = Unit

    override suspend fun markRead(key: ThreadKey) = Unit

    override suspend fun watchedBookmarks() = emptyList<com.orbin.core.model.Bookmark>()

    override suspend fun updateLatest(
        key: ThreadKey,
        latestReplyCount: Int,
        isThreadDead: Boolean,
    ) = Unit
}

internal class MemoryUserSites : UserSiteRepository {
    override val sites = MutableStateFlow<List<UserSite>>(emptyList())
    var fail = false

    override suspend fun add(site: UserSite): Boolean {
        if (fail) error("disk full")
        if (sites.value.any { it.id == site.id }) return false
        sites.value = sites.value + site
        return true
    }

    override suspend fun remove(id: ProviderId) {
        if (fail) error("disk full")
        sites.value = sites.value.filterNot { it.id == id }
    }
}

internal class MemoryUpdates : UpdateRepository {
    var next: OrbinResult<UpdateStatus> = OrbinResult.Success(UpdateStatus.UpToDate)

    override suspend fun checkForUpdate(currentVersionName: String) = next
}

/** Fake services. [calls] names every service function the screen reached, in order. */
internal class MemoryServices : SettingsServices {
    val fallback = MutableStateFlow(false)
    val launch = MutableStateFlow(true)
    val sync = MutableStateFlow(DeviceSyncState(available = true))
    val calls = mutableListOf<String>()
    var imageClears = 0
    var videoClears = 0
    var deviceClears = 0
    var imageBytes = 12L
    var videoBytes = 34L
    var imageFails = false
    var exported = false
    var exportFails = false
    var offered: String? = null
    override val dnsFallback = fallback
    override val checkOnLaunch = launch
    override val deviceSync = sync

    override fun setStrictMode(enabled: Boolean) {
        calls += "setStrictMode"
    }

    override fun setCheckOnLaunch(enabled: Boolean) {
        calls += "setCheckOnLaunch"
        launch.value = enabled
    }

    override fun setDeviceSyncEnabled(enabled: Boolean) {
        calls += "setDeviceSyncEnabled"
        sync.value = sync.value.copy(enabled = enabled)
    }

    override fun syncDeviceNow() {
        calls += "syncDeviceNow"
    }

    override fun deleteDeviceSync() {
        calls += "deleteDeviceSync"
    }

    override suspend fun imageCacheBytes(): Long {
        calls += "imageCacheBytes"
        return imageBytes
    }

    override suspend fun videoCacheBytes(): Long {
        calls += "videoCacheBytes"
        return videoBytes
    }

    override suspend fun clearImageCache() {
        calls += "clearImageCache"
        imageClears += 1
        if (imageFails) error("image cache unavailable")
    }

    override suspend fun clearVideoCache() {
        calls += "clearVideoCache"
        videoClears += 1
    }

    override suspend fun clearWebSearchData() {
        calls += "clearWebSearchData"
    }

    override suspend fun clearDeviceActivity() {
        calls += "clearDeviceActivity"
        deviceClears += 1
    }

    override suspend fun exportBackup(versionName: String) {
        calls += "exportBackup"
        if (exportFails) error("disk")
        exported = true
    }

    override suspend fun importBackup(text: String): BackupImportCounts {
        calls += "importBackup"
        if (text.isBlank()) error("empty")
        return BackupImportCounts(boards = 2, bookmarks = 3, searches = 1)
    }

    override fun offerAvailable(status: UpdateStatus.Available) {
        calls += "offerAvailable"
        offered = status.name
    }
}

internal class BoardSite(
    id: String,
    private val boards: List<String> = emptyList(),
    private val fail: Boolean = false,
    private val onBoards: () -> Unit = {},
) : com.orbin.provider.api.ImageBoardProvider {
    override val metadata =
        com.orbin.provider.api.ProviderMetadata(
            com.orbin.core.model
                .ProviderId(id),
            id,
            "https://$id",
        )
    override val capabilities =
        com.orbin.provider.api
            .ProviderCapabilities()

    override suspend fun getBoards(): List<com.orbin.core.model.Board> {
        onBoards()
        if (fail) error("offline")
        return boards.map {
            com.orbin.core.model
                .Board(
                    com.orbin.core.model
                        .BoardId(it),
                    it,
                )
        }
    }

    override suspend fun getCatalog(request: com.orbin.core.model.CatalogRequest) =
        emptyList<com.orbin.core.model.CatalogThread>()

    override suspend fun getThread(
        board: com.orbin.core.model.BoardId,
        thread: com.orbin.core.model.ThreadId,
    ): com.orbin.core.model.Thread = error("unused")
}
