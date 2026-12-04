package com.orbin.domain.repository

import com.orbin.core.model.AccentStrength
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FormFactor
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.StickyThreadsMode
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SyncFabAction
import com.orbin.core.model.SyncNavigationStyle
import com.orbin.core.model.SyncViewMode
import com.orbin.core.model.ThreadLayout
import kotlinx.coroutines.flow.Flow

/** Reads and updates persisted [AppSettings]. Implemented in :data over DataStore. */
@Suppress("TooManyFunctions")
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setAccentTheme(value: AccentTheme)

    suspend fun setThreadLayout(value: ThreadLayout)

    suspend fun setAutoScrollToLastSeen(value: Boolean)

    suspend fun setCollectionNewestFirst(value: Boolean)

    suspend fun setShowStickyThreads(value: Boolean)

    suspend fun setCoverNsfwMedia(value: Boolean)

    suspend fun setHistorySessionOnly(value: Boolean)

    suspend fun setPrivateSavedFiles(value: Boolean)

    suspend fun setAskBeforePhotos(value: Boolean)

    suspend fun setShowSavedMediaTab(value: Boolean)

    suspend fun setFullscreenAutoAdvance(value: Boolean)

    suspend fun setHiddenThreadPatterns(value: List<String>)

    suspend fun setPostFilterRules(value: List<PostFilterRule>)

    /** Saves a scoped playback snapshot, or removes its override to resume inheritance. */
    suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    )

    suspend fun setCoverViolentMedia(enabled: Boolean)

    suspend fun setDeepMediaScan(enabled: Boolean)

    suspend fun setOpenThreadComments(enabled: Boolean)

    suspend fun setThemeMode(mode: AppThemeMode)

    suspend fun setAmoled(enabled: Boolean)

    suspend fun setBiometricLockEnabled(enabled: Boolean)

    suspend fun setScreenPrivacyEnabled(enabled: Boolean)

    suspend fun setOpenLinksInApp(enabled: Boolean)

    suspend fun setDohProvider(provider: DohProvider)

    suspend fun setStrictDohEnabled(enabled: Boolean)

    suspend fun setSaveSearchHistory(enabled: Boolean)

    suspend fun setSaveBrowsingHistory(enabled: Boolean)

    suspend fun setOnboardingCompleted(completed: Boolean)

    suspend fun setActiveProviderId(id: ProviderId)

    /** Saves the feed's column count for [formFactor]'s wide screen. A phone has no choice. */
    suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    )

    /** Saves the device-wide board catalog presentation. */
    suspend fun setCatalogMode(mode: CatalogMode)

    /** Saves whether card and grid views may load full-size still images. */
    suspend fun setSharpPreviews(mode: SharpPreviewsMode)

    /** Saves the on-disk video cache limit in megabytes. */
    suspend fun setVideoCacheMegabytes(megabytes: Int)

    suspend fun setSyncViewMode(mode: SyncViewMode) {}

    suspend fun setSyncNavigationStyle(style: SyncNavigationStyle) {}

    suspend fun setSyncFabAction(action: SyncFabAction) {}

    suspend fun setSyncDynamicColor(enabled: Boolean) {}

    suspend fun setHideBarsOnScroll(enabled: Boolean) {}

    suspend fun setBackOpensDrawer(enabled: Boolean) {}

    suspend fun setDimScreen(enabled: Boolean) {}

    /** Saves the Android thread and reply reading options. */
    suspend fun setThreadReadingSettings(settings: com.orbin.core.model.ThreadReadingSettings) {}

    suspend fun setTintedMediaBackground(enabled: Boolean) {}

    suspend fun setMediaPreload(preload: com.orbin.core.model.MediaPreload) {}

    suspend fun setMarkReadOnScroll(enabled: Boolean) {}

    suspend fun setPeekMediaOnLongPress(enabled: Boolean) {}

    suspend fun setCardAutoplay(mode: CardAutoplayMode) {}

    suspend fun setNightSchedule(schedule: com.orbin.core.model.NightSchedule) {}

    /** Saves a picked color (0xAARRGGBB), or null to go back to the accent theme. */
    suspend fun setCustomColor(argb: Long?) {}

    suspend fun setReaderFonts(fonts: com.orbin.core.model.ReaderFonts) {}

    /** Saves the reader's saved themes, each as its shareable JSON text. */
    suspend fun setSavedThemes(themes: List<String>) {}

    suspend fun setApolloSwipeConfig(config: ApolloSwipeConfig) {}

    /** Saves the shared post and reply swipe sets used by both platform UIs. */
    suspend fun setSwipeSettings(settings: SwipeSettings) {}

    /** Saves the Android reader preferences (general, feed layout, posts, filters and the rest). */
    suspend fun setAndroidReaderSettings(settings: AndroidReaderSettings) {}

    /** iOS native reader: see [com.orbin.core.model.AppSettings.nativeLaunchBoard]. */
    suspend fun setNativeLaunchBoard(value: String) {}

    /** iOS native reader: see [com.orbin.core.model.AppSettings.swipeAnywhereToGoBack]. */
    suspend fun setSwipeAnywhereToGoBack(enabled: Boolean) {}

    /** iOS native reader: saves compact posts, large cards, comment theme, and text size. */
    suspend fun setIosDisplayPreferences(
        compactPosts: Boolean,
        largeCards: Boolean,
        commentTheme: String,
        textSize: String,
    ) {}

    suspend fun setSnapToCards(enabled: Boolean) {}

    suspend fun setFlingSkipsCards(enabled: Boolean) {}

    suspend fun setSnapAnimationSpeed(speed: Float) {}

    suspend fun setSunsetSunriseTheme(enabled: Boolean) {}

    suspend fun setAccentStrength(strength: AccentStrength) {}

    suspend fun setCardImageSharePercent(percent: Int) {}

    suspend fun setRoundedCorners(enabled: Boolean) {}

    suspend fun setReduceMotionOverride(enabled: Boolean?) {}

    suspend fun setDimOverlayLevel(level: Float) {}

    suspend fun setStickyThreadsMode(mode: StickyThreadsMode) {}

    suspend fun setNsfwMode(mode: NsfwMode) {}

    suspend fun setAutoCollapseDepth(depth: Int) {}

    suspend fun setWatchedArchiveDays(days: Int) {}

    suspend fun setHistoryRetentionDays(days: Int) {}

    suspend fun setDeveloperOverlay(enabled: Boolean) {}
}
