package com.orbin.feature.settings

import com.orbin.core.common.network.DnsPrivacyMonitor
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.AppSettings
import com.orbin.core.model.FormFactor
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.PlaybackPreferences
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.domain.repository.AppUpdater
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.VideoCacheRepository
import kotlinx.coroutines.flow.first

private const val BYTES_PER_MIB = 1024L * 1024L

internal object SettingsSectionResetter {
    val allSectionIds =
        listOf(
            "appearance",
            "feed",
            "threads",
            "gestures",
            "media",
            "data",
            "filters",
            "navigation",
            "watched",
            "privacy",
            "advanced",
        )

    @Suppress("LongParameterList")
    suspend fun resetSection(
        sectionId: String,
        repository: SettingsRepository,
        videoCacheRepository: VideoCacheRepository,
        dnsPrivacyMonitor: DnsPrivacyMonitor,
        appUpdater: AppUpdater,
    ) {
        val defaults = AppSettings.Default
        val currentReader = repository.settings.first().androidReader
        val defaultReader = AndroidReaderSettings()
        when (sectionId) {
            "appearance" -> resetAppearance(repository, defaults, currentReader, defaultReader)
            "feed" -> resetFeed(repository, defaults, currentReader, defaultReader)
            "threads" -> resetThreads(repository, defaults)
            "gestures" -> resetGestures(repository, currentReader, defaultReader)
            "media" -> resetMedia(repository, defaults)
            "data" -> resetData(repository, videoCacheRepository, defaults, currentReader, defaultReader)
            "filters" -> resetFilters(repository, defaults, currentReader, defaultReader)
            "navigation" -> resetNavigation(repository, defaults, currentReader, defaultReader)
            "watched" -> resetWatched(repository, defaults, currentReader, defaultReader)
            "privacy" -> resetPrivacy(repository, dnsPrivacyMonitor, defaults, currentReader, defaultReader)
            "advanced" -> resetAdvanced(repository, appUpdater, defaults)
        }
    }

    private suspend fun resetAppearance(
        repository: SettingsRepository,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setThemeMode(defaults.themeMode)
        repository.setAmoled(defaults.amoled)
        repository.setSunsetSunriseTheme(defaults.sunsetSunriseTheme)
        repository.setNightSchedule(NightSchedule())
        repository.setAccentTheme(defaults.accentTheme)
        repository.setAccentStrength(defaults.accentStrength)
        repository.setCustomColor(defaults.customColorArgb)
        repository.setSyncDynamicColor(defaults.syncDynamicColor)
        repository.setRoundedCorners(defaults.roundedCorners)
        repository.setDimOverlayLevel(defaults.dimOverlayLevel)
        repository.setTintedMediaBackground(defaults.tintedMediaBackground)
        repository.setReaderFonts(ReaderFonts())
        repository.setReduceMotionOverride(defaults.reduceMotionOverride)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                fontSize = defaultReader.fontSize,
                animateImageTransitions = defaultReader.animateImageTransitions,
                animateHidePosts = defaultReader.animateHidePosts,
            ),
        )
    }

    private suspend fun resetFeed(
        repository: SettingsRepository,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setSnapToCards(defaults.snapToCards)
        repository.setFlingSkipsCards(defaults.flingSkipsCards)
        repository.setSnapAnimationSpeed(defaults.snapAnimationSpeed)
        repository.setCardImageSharePercent(defaults.cardImageSharePercent)
        repository.setCatalogMode(defaults.catalogMode)
        repository.setSyncViewMode(defaults.syncViewMode)
        repository.setStickyThreadsMode(defaults.stickyThreadsMode)
        repository.setShowStickyThreads(defaults.showStickyThreads)
        repository.setFeedColumns(FormFactor.FOLDABLE, defaults.unfoldedFeedColumns)
        repository.setFeedColumns(FormFactor.TABLET, defaults.tabletFeedColumns)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                defaultCatalogSort = defaultReader.defaultCatalogSort,
                showPostAuthor = defaultReader.showPostAuthor,
                showFeedScrollbar = defaultReader.showFeedScrollbar,
                showNewReplyCount = defaultReader.showNewReplyCount,
                showPageDividers = defaultReader.showPageDividers,
                longPressSelectsText = defaultReader.longPressSelectsText,
                cards = defaultReader.cards,
                fullHeightCards = defaultReader.fullHeightCards,
                slides = defaultReader.slides,
                compact = defaultReader.compact,
                smallerCards = defaultReader.smallerCards,
                list = defaultReader.list,
            ),
        )
    }

    private suspend fun resetThreads(
        repository: SettingsRepository,
        defaults: AppSettings,
    ) {
        repository.setThreadLayout(defaults.threadLayout)
        repository.setAutoCollapseDepth(defaults.autoCollapseDepth)
        repository.setAutoScrollToLastSeen(defaults.autoScrollToLastSeen)
        repository.setOpenThreadComments(defaults.openThreadComments)
        repository.setThreadReadingSettings(ThreadReadingSettings.Default)
    }

    private suspend fun resetGestures(
        repository: SettingsRepository,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setSwipeSettings(SwipeSettings.Default)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                swipeToReturn = defaultReader.swipeToReturn,
                swipeToReturnDim = defaultReader.swipeToReturnDim,
                swipeToReturnSensitivity = defaultReader.swipeToReturnSensitivity,
            ),
        )
    }

    private suspend fun resetMedia(
        repository: SettingsRepository,
        defaults: AppSettings,
    ) {
        repository.setCardAutoplay(defaults.cardAutoplay)
        repository.setPeekMediaOnLongPress(defaults.peekMediaOnLongPress)
        repository.setSharpPreviews(defaults.sharpPreviews)
        repository.setFullscreenAutoAdvance(defaults.fullscreenAutoAdvance)
        val currentOverrides =
            repository.settings
                .first()
                .playbackPreferences.overrides
        currentOverrides.forEach { repository.setPlaybackSettings(it.scope, null) }
        repository.setPlaybackSettings(PlaybackScope(), PlaybackPreferences().defaults)
    }

    private suspend fun resetData(
        repository: SettingsRepository,
        videoCacheRepository: VideoCacheRepository,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setMediaPreload(MediaPreload())
        repository.setVideoCacheMegabytes(defaults.videoCacheMegabytes)
        videoCacheRepository.setMaxCacheBytes(defaults.videoCacheMegabytes.toLong() * BYTES_PER_MIB)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                dataSavingMode = defaultReader.dataSavingMode,
                downloadOrganization = defaultReader.downloadOrganization,
            ),
        )
    }

    private suspend fun resetFilters(
        repository: SettingsRepository,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setNsfwMode(defaults.nsfwMode)
        repository.setCoverNsfwMedia(defaults.coverNsfwMedia)
        repository.setCoverViolentMedia(defaults.coverViolentMedia)
        repository.setHiddenThreadPatterns(defaults.hiddenThreadPatterns)
        repository.setPostFilterRules(defaults.postFilterRules)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                showImagePosts = defaultReader.showImagePosts,
                showGifPosts = defaultReader.showGifPosts,
                showAlbumPosts = defaultReader.showAlbumPosts,
                showVideoPosts = defaultReader.showVideoPosts,
                showTextPosts = defaultReader.showTextPosts,
            ),
        )
    }

    private suspend fun resetNavigation(
        repository: SettingsRepository,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setSyncNavigationStyle(defaults.syncNavigationStyle)
        repository.setShowSavedMediaTab(defaults.showSavedMediaTab)
        repository.setCollectionNewestFirst(defaults.collectionNewestFirst)
        repository.setHideBarsOnScroll(defaults.hideBarsOnScroll)
        repository.setBackOpensDrawer(defaults.backOpensDrawer)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                confirmExit = defaultReader.confirmExit,
                expandedToolbar = defaultReader.expandedToolbar,
                toolbarQuickReturn = defaultReader.toolbarQuickReturn,
                transparentStatusBar = defaultReader.transparentStatusBar,
                showBottomNavLabels = defaultReader.showBottomNavLabels,
            ),
        )
    }

    private suspend fun resetWatched(
        repository: SettingsRepository,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setWatchedArchiveDays(defaults.watchedArchiveDays)
        repository.setHistoryRetentionDays(defaults.historyRetentionDays)
        repository.setSaveBrowsingHistory(defaults.saveBrowsingHistory)
        repository.setSaveSearchHistory(defaults.saveSearchHistory)
        repository.setHistorySessionOnly(defaults.historySessionOnly)
        repository.setMarkReadOnScroll(defaults.markReadOnScroll)
        repository.setAndroidReaderSettings(
            currentReader.copy(dimViewedImages = defaultReader.dimViewedImages),
        )
    }

    private suspend fun resetPrivacy(
        repository: SettingsRepository,
        dnsPrivacyMonitor: DnsPrivacyMonitor,
        defaults: AppSettings,
        currentReader: AndroidReaderSettings,
        defaultReader: AndroidReaderSettings,
    ) {
        repository.setBiometricLockEnabled(defaults.biometricLockEnabled)
        repository.setScreenPrivacyEnabled(defaults.screenPrivacyEnabled)
        repository.setDohProvider(defaults.dohProvider)
        dnsPrivacyMonitor.setStrictMode(defaults.strictDohEnabled)
        repository.setStrictDohEnabled(defaults.strictDohEnabled)
        repository.setOpenLinksInApp(defaults.openLinksInApp)
        repository.setPrivateSavedFiles(defaults.privateSavedFiles)
        repository.setAskBeforePhotos(defaults.askBeforePhotos)
        repository.setAndroidReaderSettings(
            currentReader.copy(
                hideNsfwInRecents = defaultReader.hideNsfwInRecents,
                incognitoKeyboard = defaultReader.incognitoKeyboard,
                incognitoCustomTabs = defaultReader.incognitoCustomTabs,
            ),
        )
    }

    private suspend fun resetAdvanced(
        repository: SettingsRepository,
        appUpdater: AppUpdater,
        defaults: AppSettings,
    ) {
        repository.setDeveloperOverlay(defaults.developerOverlay)
        repository.setDeepMediaScan(defaults.deepMediaScan)
        appUpdater.setCheckOnLaunch(true)
    }
}
