package com.orbin.feature.settings

import com.orbin.core.model.AccentStrength
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.BoardId
import com.orbin.core.model.BoardOverrideSettings
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FormFactor
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.StickyThreadsMode
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SyncFabAction
import com.orbin.core.model.SyncNavigationStyle
import com.orbin.core.model.SyncViewMode
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.core.testing.repository.FakeBoardPreferencesRepository
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal class PowerUserFakeBoardPreferencesRepository(
    private val delegate: FakeBoardPreferencesRepository = FakeBoardPreferencesRepository(),
) : BoardPreferencesRepository by delegate {
    private val overrides = MutableStateFlow<Map<Pair<ProviderId, BoardId>, BoardOverrideSettings>>(emptyMap())

    override fun observeBoardOverride(
        provider: ProviderId,
        board: BoardId,
    ): Flow<BoardOverrideSettings?> = overrides.map { it[provider to board] }

    override fun observeAllBoardOverrides(): Flow<Map<Pair<ProviderId, BoardId>, BoardOverrideSettings>> = overrides

    override suspend fun setBoardOverride(
        provider: ProviderId,
        board: BoardId,
        settings: BoardOverrideSettings?,
    ) {
        overrides.update { current ->
            if (settings == null) current - (provider to board) else current + ((provider to board) to settings)
        }
    }

    override suspend fun useGlobal(
        provider: ProviderId,
        board: BoardId,
    ) = setBoardOverride(provider, board, null)
}

@Suppress("TooManyFunctions")
internal class PowerUserFakeSettingsRepository(
    initial: AppSettings = AppSettings.Default,
) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state
    val current: AppSettings get() = state.value

    override suspend fun setAccentTheme(value: AccentTheme) = state.update { it.copy(accentTheme = value) }

    override suspend fun setThreadLayout(value: ThreadLayout) = state.update { it.copy(threadLayout = value) }

    override suspend fun setAutoScrollToLastSeen(value: Boolean) =
        state.update { it.copy(autoScrollToLastSeen = value) }

    override suspend fun setCollectionNewestFirst(value: Boolean) =
        state.update { it.copy(collectionNewestFirst = value) }

    override suspend fun setShowStickyThreads(value: Boolean) = state.update { it.copy(showStickyThreads = value) }

    override suspend fun setCoverNsfwMedia(value: Boolean) = state.update { it.copy(coverNsfwMedia = value) }

    override suspend fun setHistorySessionOnly(value: Boolean) = state.update { it.copy(historySessionOnly = value) }

    override suspend fun setPrivateSavedFiles(value: Boolean) = state.update { it.copy(privateSavedFiles = value) }

    override suspend fun setAskBeforePhotos(value: Boolean) = state.update { it.copy(askBeforePhotos = value) }

    override suspend fun setShowSavedMediaTab(value: Boolean) = state.update { it.copy(showSavedMediaTab = value) }

    override suspend fun setFullscreenAutoAdvance(value: Boolean) =
        state.update { it.copy(fullscreenAutoAdvance = value) }

    override suspend fun setHiddenThreadPatterns(value: List<String>) =
        state.update { it.copy(hiddenThreadPatterns = value) }

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) =
        state.update { it.copy(postFilterRules = value) }

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) = state.update { it.copy(playbackPreferences = it.playbackPreferences.withSettings(scope, settings)) }

    override suspend fun setCoverViolentMedia(enabled: Boolean) = state.update { it.copy(coverViolentMedia = enabled) }

    override suspend fun setDeepMediaScan(enabled: Boolean) = state.update { it.copy(deepMediaScan = enabled) }

    override suspend fun setOpenThreadComments(enabled: Boolean) =
        state.update { it.copy(openThreadComments = enabled) }

    override suspend fun setThemeMode(mode: AppThemeMode) = state.update { it.copy(themeMode = mode) }

    override suspend fun setAmoled(enabled: Boolean) = state.update { it.copy(amoled = enabled) }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) =
        state.update { it.copy(biometricLockEnabled = enabled) }

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) =
        state.update { it.copy(screenPrivacyEnabled = enabled) }

    override suspend fun setOpenLinksInApp(enabled: Boolean) = state.update { it.copy(openLinksInApp = enabled) }

    override suspend fun setDohProvider(provider: DohProvider) = state.update { it.copy(dohProvider = provider) }

    override suspend fun setStrictDohEnabled(enabled: Boolean) = state.update { it.copy(strictDohEnabled = enabled) }

    override suspend fun setSaveSearchHistory(enabled: Boolean) = state.update { it.copy(saveSearchHistory = enabled) }

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) =
        state.update { it.copy(saveBrowsingHistory = enabled) }

    override suspend fun setOnboardingCompleted(completed: Boolean) =
        state.update { it.copy(onboardingCompleted = completed) }

    override suspend fun setActiveProviderId(id: ProviderId) = state.update { it.copy(activeProviderId = id.value) }

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) = state.update {
        when (formFactor) {
            FormFactor.FOLDABLE -> it.copy(unfoldedFeedColumns = columns)
            FormFactor.TABLET -> it.copy(tabletFeedColumns = columns)
            FormFactor.PHONE -> it
        }
    }

    override suspend fun setCatalogMode(mode: CatalogMode) = state.update { it.copy(catalogMode = mode) }

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) = state.update { it.copy(sharpPreviews = mode) }

    override suspend fun setVideoCacheMegabytes(megabytes: Int) =
        state.update { it.copy(videoCacheMegabytes = megabytes) }

    override suspend fun setSyncViewMode(mode: SyncViewMode) = state.update { it.copy(syncViewMode = mode) }

    override suspend fun setSyncNavigationStyle(style: SyncNavigationStyle) =
        state.update { it.copy(syncNavigationStyle = style) }

    override suspend fun setSyncFabAction(action: SyncFabAction) = state.update { it.copy(syncFabAction = action) }

    override suspend fun setSyncDynamicColor(enabled: Boolean) = state.update { it.copy(syncDynamicColor = enabled) }

    override suspend fun setHideBarsOnScroll(enabled: Boolean) = state.update { it.copy(hideBarsOnScroll = enabled) }

    override suspend fun setBackOpensDrawer(enabled: Boolean) = state.update { it.copy(backOpensDrawer = enabled) }

    override suspend fun setDimScreen(enabled: Boolean) = state.update { it.copy(dimScreen = enabled) }

    override suspend fun setThreadReadingSettings(settings: ThreadReadingSettings) =
        state.update { it.copy(threadReading = settings) }

    override suspend fun setTintedMediaBackground(enabled: Boolean) =
        state.update { it.copy(tintedMediaBackground = enabled) }

    override suspend fun setMediaPreload(preload: MediaPreload) = state.update { it.copy(mediaPreload = preload) }

    override suspend fun setMarkReadOnScroll(enabled: Boolean) = state.update { it.copy(markReadOnScroll = enabled) }

    override suspend fun setPeekMediaOnLongPress(enabled: Boolean) =
        state.update { it.copy(peekMediaOnLongPress = enabled) }

    override suspend fun setCardAutoplay(mode: CardAutoplayMode) = state.update { it.copy(cardAutoplay = mode) }

    override suspend fun setNightSchedule(schedule: NightSchedule) = state.update { it.copy(nightSchedule = schedule) }

    override suspend fun setCustomColor(argb: Long?) = state.update { it.copy(customColorArgb = argb) }

    override suspend fun setReaderFonts(fonts: ReaderFonts) = state.update { it.copy(readerFonts = fonts) }

    override suspend fun setSavedThemes(themes: List<String>) = state.update { it.copy(savedThemes = themes) }

    override suspend fun setApolloSwipeConfig(config: ApolloSwipeConfig) =
        state.update { it.copy(apolloSwipeConfig = config) }

    override suspend fun setSwipeSettings(settings: SwipeSettings) = state.update { it.copy(swipeSettings = settings) }

    override suspend fun setAndroidReaderSettings(settings: AndroidReaderSettings) =
        state.update { it.copy(androidReader = settings) }

    override suspend fun setSnapToCards(enabled: Boolean) = state.update { it.copy(snapToCards = enabled) }

    override suspend fun setFlingSkipsCards(enabled: Boolean) = state.update { it.copy(flingSkipsCards = enabled) }

    override suspend fun setSnapAnimationSpeed(speed: Float) = state.update { it.copy(snapAnimationSpeed = speed) }

    override suspend fun setSunsetSunriseTheme(enabled: Boolean) =
        state.update { it.copy(sunsetSunriseTheme = enabled) }

    override suspend fun setAccentStrength(strength: AccentStrength) =
        state.update { it.copy(accentStrength = strength) }

    override suspend fun setCardImageSharePercent(percent: Int) =
        state.update { it.copy(cardImageSharePercent = percent) }

    override suspend fun setRoundedCorners(enabled: Boolean) = state.update { it.copy(roundedCorners = enabled) }

    override suspend fun setReduceMotionOverride(enabled: Boolean?) =
        state.update { it.copy(reduceMotionOverride = enabled) }

    override suspend fun setDimOverlayLevel(level: Float) = state.update { it.copy(dimOverlayLevel = level) }

    override suspend fun setStickyThreadsMode(mode: StickyThreadsMode) =
        state.update { it.copy(stickyThreadsMode = mode) }

    override suspend fun setNsfwMode(mode: NsfwMode) = state.update { it.copy(nsfwMode = mode) }

    override suspend fun setAutoCollapseDepth(depth: Int) = state.update { it.copy(autoCollapseDepth = depth) }

    override suspend fun setWatchedArchiveDays(days: Int) = state.update { it.copy(watchedArchiveDays = days) }

    override suspend fun setHistoryRetentionDays(days: Int) = state.update { it.copy(historyRetentionDays = days) }

    override suspend fun setDeveloperOverlay(enabled: Boolean) = state.update { it.copy(developerOverlay = enabled) }
}
