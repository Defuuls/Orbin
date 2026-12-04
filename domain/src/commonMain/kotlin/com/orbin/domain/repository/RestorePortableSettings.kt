package com.orbin.domain.repository

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BackupBoardOverride
import com.orbin.core.model.BoardId
import com.orbin.core.model.FormFactor
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.ProviderId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

/** Portable data cannot change local privacy, DNS security, the app lock, private storage or setup. */
@Suppress("LongMethod")
suspend fun SettingsRepository.restorePortableSettings(
    restored: AppSettings,
    beforeEach: suspend () -> Unit = { currentCoroutineContext().ensureActive() },
    preserveLocalPrivacy: Boolean = false,
) {
    val oldOverrides = settings.first().playbackPreferences.overrides
    for (entry in oldOverrides) {
        beforeEach()
        setPlaybackSettings(entry.scope, null)
    }
    beforeEach()
    setPlaybackSettings(PlaybackScope(), restored.playbackPreferences.defaults)
    for (entry in restored.playbackPreferences.overrides) {
        beforeEach()
        setPlaybackSettings(entry.scope, entry.settings)
    }
    beforeEach()
    setAccentTheme(restored.accentTheme)
    beforeEach()
    setThreadLayout(restored.threadLayout)
    beforeEach()
    setAutoScrollToLastSeen(restored.autoScrollToLastSeen)
    beforeEach()
    setShowStickyThreads(restored.showStickyThreads)
    beforeEach()
    setCollectionNewestFirst(restored.collectionNewestFirst)
    beforeEach()
    setShowSavedMediaTab(restored.showSavedMediaTab)
    beforeEach()
    setFullscreenAutoAdvance(restored.fullscreenAutoAdvance)
    beforeEach()
    setHiddenThreadPatterns(restored.hiddenThreadPatterns)
    beforeEach()
    setPostFilterRules(restored.postFilterRules)
    beforeEach()
    setSwipeSettings(restored.swipeSettings)
    beforeEach()
    setThreadReadingSettings(restored.threadReading)
    if (!preserveLocalPrivacy) {
        beforeEach()
        setCoverNsfwMedia(restored.coverNsfwMedia)
        beforeEach()
        setCoverViolentMedia(restored.coverViolentMedia)
        beforeEach()
        setDeepMediaScan(restored.deepMediaScan)
        beforeEach()
        setNsfwMode(restored.nsfwMode)
    }
    beforeEach()
    setOpenThreadComments(restored.openThreadComments)
    beforeEach()
    setThemeMode(restored.themeMode)
    beforeEach()
    setAmoled(restored.amoled)
    beforeEach()
    setCatalogMode(restored.catalogMode)
    beforeEach()
    setSharpPreviews(restored.sharpPreviews)
    beforeEach()
    setVideoCacheMegabytes(restored.videoCacheMegabytes)
    beforeEach()
    setFeedColumns(FormFactor.FOLDABLE, restored.unfoldedFeedColumns)
    beforeEach()
    setFeedColumns(FormFactor.TABLET, restored.tabletFeedColumns)
    if (restored.activeProviderId.isNotBlank()) {
        beforeEach()
        setActiveProviderId(ProviderId(restored.activeProviderId))
    }
    beforeEach()
    setSyncViewMode(restored.syncViewMode)
    beforeEach()
    setSyncNavigationStyle(restored.syncNavigationStyle)
    beforeEach()
    setSyncFabAction(restored.syncFabAction)
    beforeEach()
    setSyncDynamicColor(restored.syncDynamicColor)
    beforeEach()
    setHideBarsOnScroll(restored.hideBarsOnScroll)
    beforeEach()
    setBackOpensDrawer(restored.backOpensDrawer)
    beforeEach()
    setMarkReadOnScroll(restored.markReadOnScroll)
    beforeEach()
    setPeekMediaOnLongPress(restored.peekMediaOnLongPress)
    beforeEach()
    setCardAutoplay(restored.cardAutoplay)
    beforeEach()
    setDimScreen(restored.dimScreen)
    beforeEach()
    setTintedMediaBackground(restored.tintedMediaBackground)
    beforeEach()
    setMediaPreload(restored.mediaPreload)
    beforeEach()
    setNightSchedule(restored.nightSchedule)
    beforeEach()
    setCustomColor(restored.customColorArgb)
    beforeEach()
    setReaderFonts(restored.readerFonts)
    beforeEach()
    setSavedThemes(restored.savedThemes)
    beforeEach()
    setAndroidReaderSettings(restored.androidReader)
    beforeEach()
    setNativeLaunchBoard(restored.nativeLaunchBoard)
    beforeEach()
    setSwipeAnywhereToGoBack(restored.swipeAnywhereToGoBack)
    beforeEach()
    setIosDisplayPreferences(
        compactPosts = restored.iosCompactPosts,
        largeCards = restored.iosLargeCards,
        commentTheme = restored.iosCommentTheme,
        textSize = restored.iosTextSize,
    )
    beforeEach()
    setSnapToCards(restored.snapToCards)
    beforeEach()
    setFlingSkipsCards(restored.flingSkipsCards)
    beforeEach()
    setSnapAnimationSpeed(restored.snapAnimationSpeed)
    beforeEach()
    setSunsetSunriseTheme(restored.sunsetSunriseTheme)
    beforeEach()
    setAccentStrength(restored.accentStrength)
    beforeEach()
    setCardImageSharePercent(restored.cardImageSharePercent)
    beforeEach()
    setRoundedCorners(restored.roundedCorners)
    beforeEach()
    setReduceMotionOverride(restored.reduceMotionOverride)
    beforeEach()
    setDimOverlayLevel(restored.dimOverlayLevel)
    beforeEach()
    setStickyThreadsMode(restored.stickyThreadsMode)
    beforeEach()
    setAutoCollapseDepth(restored.autoCollapseDepth)
    beforeEach()
    setWatchedArchiveDays(restored.watchedArchiveDays)
    beforeEach()
    setHistoryRetentionDays(restored.historyRetentionDays)
    beforeEach()
    setDeveloperOverlay(restored.developerOverlay)
}

/** Replaces all per-board overrides with those from a portable backup. */
suspend fun BoardPreferencesRepository.restoreBoardOverrides(
    overrides: List<BackupBoardOverride>,
    beforeEach: suspend () -> Unit = { currentCoroutineContext().ensureActive() },
) {
    val existing = observeAllBoardOverrides().first()
    for ((provider, board) in existing.keys) {
        beforeEach()
        useGlobal(provider, board)
    }
    for (entry in overrides) {
        beforeEach()
        setBoardOverride(ProviderId(entry.providerId), BoardId(entry.boardId), entry.settings)
    }
}
