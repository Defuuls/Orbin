package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbin.core.model.AccentStrength
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DEFAULT_CARD_IMAGE_SHARE_PERCENT
import com.orbin.core.model.DEFAULT_HISTORY_RETENTION_DAYS
import com.orbin.core.model.DEFAULT_VIDEO_CACHE_MEGABYTES
import com.orbin.core.model.DEFAULT_WATCHED_ARCHIVE_DAYS
import com.orbin.core.model.DEFAULT_WIDE_FEED_COLUMNS
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FormFactor
import com.orbin.core.model.MAX_CARD_IMAGE_SHARE_PERCENT
import com.orbin.core.model.MAX_DIM_OVERLAY_LEVEL
import com.orbin.core.model.MIN_CARD_IMAGE_SHARE_PERCENT
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.PlaybackPreferences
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
import com.orbin.core.model.migrateSwipeSettings
import com.orbin.core.model.toEdgeSwipeSet
import com.orbin.core.model.toLegacySwipeConfig
import com.orbin.core.model.withPostEdges
import com.orbin.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * [SettingsRepository] over a Preferences [DataStore], under the keys Android has always used.
 * Android's `SettingsRepositoryImpl` delegates to it over its encrypted settings store; iOS keeps
 * its own DataStore file, the same one `BoardPreferencesStore` writes.
 */
@Suppress("TooManyFunctions")
class SettingsStore(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    override val settings: Flow<AppSettings> =
        flow {
            // The first emission used by NextTheme must already have the leftover skin key gone.
            initializePrivacyDefaults()
            LegacyThemeMigration.clear(dataStore)
            emitAll(dataStore.data.map { it.toAppSettings() })
        }

    override suspend fun setAccentTheme(value: AccentTheme) {
        edit { it[Keys.accentTheme] = value.name }
    }

    override suspend fun setThreadLayout(value: ThreadLayout) {
        edit { it[Keys.threadLayout] = value.name }
    }

    override suspend fun setAutoScrollToLastSeen(value: Boolean) {
        edit { it[Keys.autoScrollToLastSeen] = value }
    }

    override suspend fun setCollectionNewestFirst(value: Boolean) {
        edit { it[Keys.collectionNewestFirst] = value }
    }

    override suspend fun setShowStickyThreads(value: Boolean) {
        edit { it[Keys.showStickyThreads] = value }
    }

    override suspend fun setCoverNsfwMedia(value: Boolean) {
        edit { it[Keys.coverNsfwMedia] = value }
    }

    override suspend fun setHistorySessionOnly(value: Boolean) {
        edit { it[Keys.historySessionOnly] = value }
    }

    override suspend fun setPrivateSavedFiles(value: Boolean) {
        edit { it[Keys.privateSavedFiles] = value }
    }

    override suspend fun setAskBeforePhotos(value: Boolean) {
        edit { it[Keys.askBeforePhotos] = value }
    }

    override suspend fun setShowSavedMediaTab(value: Boolean) {
        edit { it[Keys.showSavedMediaTab] = value }
    }

    override suspend fun setFullscreenAutoAdvance(value: Boolean) {
        edit { it[Keys.fullscreenAutoAdvance] = value }
    }

    override suspend fun setHiddenThreadPatterns(value: List<String>) {
        edit { it[Keys.hiddenThreadPatterns] = playbackJson.encodeToString(value.distinct()) }
    }

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) {
        edit { it[Keys.postFilterRules] = playbackJson.encodeToString(value.distinct()) }
    }

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) {
        edit { preferences ->
            val updated = preferences.playbackPreferences().withSettings(scope, settings)
            preferences[Keys.playback] = playbackJson.encodeToString(updated)
        }
    }

    override suspend fun setCoverViolentMedia(enabled: Boolean) {
        edit { it[Keys.coverViolentMedia] = enabled }
    }

    override suspend fun setDeepMediaScan(enabled: Boolean) {
        edit { it[Keys.deepMediaScan] = enabled }
    }

    override suspend fun setOpenThreadComments(enabled: Boolean) {
        edit { it[Keys.openThreadComments] = enabled }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        edit { it[Keys.themeMode] = mode.name }
    }

    override suspend fun setAmoled(enabled: Boolean) {
        edit { it[Keys.amoled] = enabled }
    }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) {
        edit { it[Keys.biometricLock] = enabled }
    }

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) {
        edit { it[Keys.screenPrivacy] = enabled }
    }

    override suspend fun setOpenLinksInApp(enabled: Boolean) {
        edit { it[Keys.openLinksInApp] = enabled }
    }

    override suspend fun setDohProvider(provider: DohProvider) {
        edit { it[Keys.dohProvider] = provider.name }
    }

    override suspend fun setStrictDohEnabled(enabled: Boolean) {
        edit { it[Keys.strictDoh] = enabled }
    }

    override suspend fun setSaveSearchHistory(enabled: Boolean) {
        edit { it[Keys.saveSearchHistory] = enabled }
    }

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) {
        edit { it[Keys.saveBrowsingHistory] = enabled }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        edit { it[Keys.onboardingCompleted] = completed }
    }

    override suspend fun setActiveProviderId(id: ProviderId) {
        edit { it[Keys.activeProviderId] = id.value }
    }

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) {
        val key =
            when (formFactor) {
                FormFactor.PHONE -> return
                FormFactor.FOLDABLE -> Keys.unfoldedFeedColumns
                FormFactor.TABLET -> Keys.tabletFeedColumns
            }
        edit { it[key] = columns.coerceIn(1, formFactor.maxFeedColumns) }
    }

    override suspend fun setCatalogMode(mode: CatalogMode) {
        edit { it[Keys.catalogMode] = mode.name }
    }

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) {
        edit { it[Keys.sharpPreviews] = mode.name }
    }

    override suspend fun setVideoCacheMegabytes(megabytes: Int) {
        edit { it[Keys.videoCacheMegabytes] = megabytes.coerceAtLeast(0) }
    }

    override suspend fun setSyncViewMode(mode: SyncViewMode) {
        edit { it[Keys.syncViewMode] = mode.name }
    }

    override suspend fun setSyncNavigationStyle(style: SyncNavigationStyle) {
        edit { it[Keys.syncNavigationStyle] = style.name }
    }

    override suspend fun setSyncFabAction(action: SyncFabAction) {
        edit { it[Keys.syncFabAction] = action.name }
    }

    override suspend fun setSyncDynamicColor(enabled: Boolean) {
        edit { it[Keys.syncDynamicColor] = enabled }
    }

    override suspend fun setHideBarsOnScroll(enabled: Boolean) {
        edit { it[Keys.hideBarsOnScroll] = enabled }
    }

    override suspend fun setBackOpensDrawer(enabled: Boolean) {
        edit { it[Keys.backOpensDrawer] = enabled }
    }

    override suspend fun setDimScreen(enabled: Boolean) {
        edit { it[Keys.dimScreen] = enabled }
    }

    override suspend fun setThreadReadingSettings(settings: ThreadReadingSettings) {
        edit { it[Keys.threadReadingSettings] = playbackJson.encodeToString(settings) }
    }

    override suspend fun setTintedMediaBackground(enabled: Boolean) {
        edit { it[Keys.tintedMediaBackground] = enabled }
    }

    override suspend fun setMediaPreload(preload: MediaPreload) {
        edit { it[Keys.mediaPreload] = playbackJson.encodeToString(preload) }
    }

    override suspend fun setMarkReadOnScroll(enabled: Boolean) {
        edit { it[Keys.markReadOnScroll] = enabled }
    }

    override suspend fun setPeekMediaOnLongPress(enabled: Boolean) {
        edit { it[Keys.peekMediaOnLongPress] = enabled }
    }

    override suspend fun setCardAutoplay(mode: CardAutoplayMode) {
        edit { it[Keys.cardAutoplay] = mode.name }
    }

    override suspend fun setNightSchedule(schedule: NightSchedule) {
        edit { it[Keys.nightSchedule] = playbackJson.encodeToString(schedule) }
    }

    override suspend fun setCustomColor(argb: Long?) {
        edit { prefs ->
            if (argb == null) {
                prefs.remove(Keys.customColor)
            } else {
                prefs[Keys.customColor] = argb and ARGB_MASK
            }
        }
    }

    override suspend fun setReaderFonts(fonts: ReaderFonts) {
        edit { it[Keys.readerFonts] = playbackJson.encodeToString(fonts) }
    }

    override suspend fun setSavedThemes(themes: List<String>) {
        edit { it[Keys.savedThemes] = playbackJson.encodeToString(themes) }
    }

    override suspend fun setApolloSwipeConfig(config: ApolloSwipeConfig) {
        edit { prefs ->
            // Keep the shared model in step so both formats always describe the same post swipes.
            val shared = prefs.swipeSettings().withPostEdges(config.toEdgeSwipeSet())
            prefs[Keys.apolloSwipeConfig] = playbackJson.encodeToString(config)
            prefs[Keys.swipeSettings] = playbackJson.encodeToString(shared)
        }
    }

    override suspend fun setSwipeSettings(settings: SwipeSettings) {
        edit { prefs ->
            prefs[Keys.swipeSettings] = playbackJson.encodeToString(settings)
            // Mirror the post edge set into the four-slot format still read by the current iOS settings screen.
            prefs[Keys.apolloSwipeConfig] = playbackJson.encodeToString(settings.posts.edge.toLegacySwipeConfig())
        }
    }

    override suspend fun setAndroidReaderSettings(settings: AndroidReaderSettings) {
        edit { it[Keys.androidReaderSettings] = playbackJson.encodeToString(settings) }
    }

    override suspend fun setNativeLaunchBoard(value: String) {
        edit { it[Keys.nativeLaunchBoard] = value }
    }

    override suspend fun setSwipeAnywhereToGoBack(enabled: Boolean) {
        edit { it[Keys.swipeAnywhereToGoBack] = enabled }
    }

    override suspend fun setIosDisplayPreferences(
        compactPosts: Boolean,
        largeCards: Boolean,
        commentTheme: String,
        textSize: String,
    ) {
        edit { prefs ->
            prefs[Keys.iosCompactPosts] = compactPosts
            prefs[Keys.iosLargeCards] = largeCards
            prefs[Keys.iosCommentTheme] = commentTheme
            prefs[Keys.iosTextSize] = textSize
        }
    }

    override suspend fun setSnapToCards(enabled: Boolean) {
        edit { it[Keys.snapToCards] = enabled }
    }

    override suspend fun setFlingSkipsCards(enabled: Boolean) {
        edit { it[Keys.flingSkipsCards] = enabled }
    }

    override suspend fun setSnapAnimationSpeed(speed: Float) {
        edit { it[Keys.snapAnimationSpeed] = speed.coerceAtLeast(MIN_SNAP_ANIMATION_SPEED) }
    }

    override suspend fun setSunsetSunriseTheme(enabled: Boolean) {
        edit { it[Keys.sunsetSunriseTheme] = enabled }
    }

    override suspend fun setAccentStrength(strength: AccentStrength) {
        edit { it[Keys.accentStrength] = strength.name }
    }

    override suspend fun setCardImageSharePercent(percent: Int) {
        edit {
            it[Keys.cardImageSharePercent] =
                percent.coerceIn(MIN_CARD_IMAGE_SHARE_PERCENT, MAX_CARD_IMAGE_SHARE_PERCENT)
        }
    }

    override suspend fun setRoundedCorners(enabled: Boolean) {
        edit { it[Keys.roundedCorners] = enabled }
    }

    override suspend fun setReduceMotionOverride(enabled: Boolean?) {
        edit { prefs ->
            if (enabled == null) {
                prefs.remove(Keys.reduceMotionOverride)
            } else {
                prefs[Keys.reduceMotionOverride] = enabled
            }
        }
    }

    override suspend fun setDimOverlayLevel(level: Float) {
        edit { it[Keys.dimOverlayLevel] = level.coerceIn(0f, MAX_DIM_OVERLAY_LEVEL) }
    }

    override suspend fun setStickyThreadsMode(mode: StickyThreadsMode) {
        edit { it[Keys.stickyThreadsMode] = mode.name }
    }

    override suspend fun setNsfwMode(mode: NsfwMode) {
        edit { it[Keys.nsfwMode] = mode.name }
    }

    override suspend fun setAutoCollapseDepth(depth: Int) {
        edit { it[Keys.autoCollapseDepth] = depth.coerceAtLeast(0) }
    }

    override suspend fun setWatchedArchiveDays(days: Int) {
        edit { it[Keys.watchedArchiveDays] = days.coerceAtLeast(0) }
    }

    override suspend fun setHistoryRetentionDays(days: Int) {
        edit { it[Keys.historyRetentionDays] = days.coerceAtLeast(0) }
    }

    override suspend fun setDeveloperOverlay(enabled: Boolean) {
        edit { it[Keys.developerOverlay] = enabled }
    }

    private suspend fun initializePrivacyDefaults() {
        dataStore.edit { prefs ->
            if (PRIVACY_DEFAULTS_MIGRATED !in prefs) {
                prefs[PRIVACY_DEFAULTS_MIGRATED] = true
            }
        }
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        initializePrivacyDefaults()
        dataStore.edit { block(it) }
    }

    @Suppress("ComplexMethod")
    private fun Preferences.toAppSettings(): AppSettings =
        AppSettings(
            threadReading = threadReadingSettings(),
            accentTheme = storedAccentTheme(this[Keys.accentTheme]),
            threadLayout =
                ThreadLayout.entries.firstOrNull { it.name == this[Keys.threadLayout] } ?: ThreadLayout.NESTED,
            autoScrollToLastSeen = this[Keys.autoScrollToLastSeen] ?: true,
            showStickyThreads = this[Keys.showStickyThreads] ?: true,
            collectionNewestFirst = this[Keys.collectionNewestFirst] ?: true,
            coverNsfwMedia = this[Keys.coverNsfwMedia] ?: false,
            historySessionOnly = this[Keys.historySessionOnly] ?: false,
            privateSavedFiles = this[Keys.privateSavedFiles] ?: false,
            askBeforePhotos = this[Keys.askBeforePhotos] ?: false,
            showSavedMediaTab = this[Keys.showSavedMediaTab] ?: true,
            fullscreenAutoAdvance = this[Keys.fullscreenAutoAdvance] ?: false,
            hiddenThreadPatterns = hiddenThreadPatterns(),
            postFilterRules = postFilterRules(),
            playbackPreferences = playbackPreferences(),
            coverViolentMedia = this[Keys.coverViolentMedia] ?: true,
            deepMediaScan = this[Keys.deepMediaScan] ?: false,
            openThreadComments = this[Keys.openThreadComments] ?: false,
            themeMode = AppThemeMode.entries.firstOrNull { it.name == this[Keys.themeMode] } ?: AppThemeMode.SYSTEM,
            amoled = this[Keys.amoled] ?: false,
            biometricLockEnabled = this[Keys.biometricLock] ?: false,
            screenPrivacyEnabled = this[Keys.screenPrivacy] ?: false,
            openLinksInApp = this[Keys.openLinksInApp] ?: true,
            dohProvider =
                DohProvider.entries.firstOrNull { it.name == this[Keys.dohProvider] }
                    ?: DohProvider.CLOUDFLARE,
            strictDohEnabled = this[Keys.strictDoh] ?: false,
            saveSearchHistory = this[Keys.saveSearchHistory] ?: false,
            saveBrowsingHistory = this[Keys.saveBrowsingHistory] ?: true,
            activeProviderId = this[Keys.activeProviderId] ?: "",
            onboardingCompleted = this[Keys.onboardingCompleted] ?: false,
            unfoldedFeedColumns = this[Keys.unfoldedFeedColumns] ?: DEFAULT_WIDE_FEED_COLUMNS,
            tabletFeedColumns = this[Keys.tabletFeedColumns] ?: DEFAULT_WIDE_FEED_COLUMNS,
            catalogMode = CatalogMode.entries.firstOrNull { it.name == this[Keys.catalogMode] } ?: CatalogMode.GRID,
            sharpPreviews =
                SharpPreviewsMode.entries.firstOrNull { it.name == this[Keys.sharpPreviews] }
                    ?: SharpPreviewsMode.WIFI_ONLY,
            videoCacheMegabytes = this[Keys.videoCacheMegabytes] ?: DEFAULT_VIDEO_CACHE_MEGABYTES,
            syncViewMode =
                SyncViewMode.entries.firstOrNull {
                    it.name == this[Keys.syncViewMode]
                } ?: SyncViewMode.CARDS,
            syncNavigationStyle =
                SyncNavigationStyle.entries.firstOrNull { it.name == this[Keys.syncNavigationStyle] }
                    ?: SyncNavigationStyle.BOTTOM_BAR,
            syncFabAction =
                SyncFabAction.entries.firstOrNull { it.name == this[Keys.syncFabAction] }
                    ?: SyncFabAction.MORE_ACTIONS,
            syncDynamicColor = this[Keys.syncDynamicColor] ?: true,
            hideBarsOnScroll = this[Keys.hideBarsOnScroll] ?: false,
            backOpensDrawer = this[Keys.backOpensDrawer] ?: false,
            dimScreen = this[Keys.dimScreen] ?: false,
            markReadOnScroll = this[Keys.markReadOnScroll] ?: false,
            peekMediaOnLongPress = this[Keys.peekMediaOnLongPress] ?: true,
            cardAutoplay =
                CardAutoplayMode.entries.firstOrNull { it.name == this[Keys.cardAutoplay] } ?: CardAutoplayMode.NEVER,
            apolloSwipeConfig = storedApolloSwipeConfig() ?: ApolloSwipeConfig(),
            swipeSettings = swipeSettings(),
            androidReader = androidReaderSettings(),
            nativeLaunchBoard = this[Keys.nativeLaunchBoard] ?: "",
            swipeAnywhereToGoBack = this[Keys.swipeAnywhereToGoBack] ?: false,
            iosCompactPosts = this[Keys.iosCompactPosts] ?: false,
            iosLargeCards = this[Keys.iosLargeCards] ?: false,
            iosCommentTheme = this[Keys.iosCommentTheme] ?: "rainbow",
            iosTextSize = this[Keys.iosTextSize] ?: "Normal",
        ).withMediaViewer(this).withLook(this).withPowerUserSettings(this)

    private fun AppSettings.withPowerUserSettings(prefs: Preferences): AppSettings =
        copy(
            snapToCards = prefs[Keys.snapToCards] ?: true,
            flingSkipsCards = prefs[Keys.flingSkipsCards] ?: true,
            snapAnimationSpeed = (prefs[Keys.snapAnimationSpeed] ?: 1.0f).coerceAtLeast(MIN_SNAP_ANIMATION_SPEED),
            sunsetSunriseTheme = prefs[Keys.sunsetSunriseTheme] ?: false,
            accentStrength =
                AccentStrength.entries.firstOrNull { it.name == prefs[Keys.accentStrength] }
                    ?: AccentStrength.STANDARD,
            cardImageSharePercent =
                (prefs[Keys.cardImageSharePercent] ?: DEFAULT_CARD_IMAGE_SHARE_PERCENT)
                    .coerceIn(MIN_CARD_IMAGE_SHARE_PERCENT, MAX_CARD_IMAGE_SHARE_PERCENT),
            roundedCorners = prefs[Keys.roundedCorners] ?: true,
            reduceMotionOverride = prefs[Keys.reduceMotionOverride],
            dimOverlayLevel = (prefs[Keys.dimOverlayLevel] ?: 0f).coerceIn(0f, MAX_DIM_OVERLAY_LEVEL),
            stickyThreadsMode =
                StickyThreadsMode.entries.firstOrNull { it.name == prefs[Keys.stickyThreadsMode] }
                    ?: StickyThreadsMode.SHOW,
            nsfwMode = NsfwMode.entries.firstOrNull { it.name == prefs[Keys.nsfwMode] } ?: NsfwMode.BLUR,
            autoCollapseDepth = (prefs[Keys.autoCollapseDepth] ?: 0).coerceAtLeast(0),
            watchedArchiveDays = (prefs[Keys.watchedArchiveDays] ?: DEFAULT_WATCHED_ARCHIVE_DAYS).coerceAtLeast(0),
            historyRetentionDays =
                (prefs[Keys.historyRetentionDays] ?: DEFAULT_HISTORY_RETENTION_DAYS).coerceAtLeast(0),
            developerOverlay = prefs[Keys.developerOverlay] ?: false,
        )

    /** The Android media viewer's tint and its preload choices. */
    private fun AppSettings.withMediaViewer(prefs: Preferences): AppSettings =
        copy(
            tintedMediaBackground = prefs[Keys.tintedMediaBackground] ?: true,
            mediaPreload =
                prefs[Keys.mediaPreload]?.let { encoded ->
                    runCatching { playbackJson.decodeFromString<MediaPreload>(encoded) }.getOrNull()
                } ?: MediaPreload(),
        )

    private fun Preferences.hiddenThreadPatterns(): List<String> =
        this[Keys.hiddenThreadPatterns]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<List<String>>(encoded) }.getOrNull()
        } ?: emptyList()

    private fun Preferences.postFilterRules(): List<PostFilterRule> =
        this[Keys.postFilterRules]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<List<PostFilterRule>>(encoded) }.getOrNull()
        } ?: emptyList()

    /** The Android look: the night timer, a picked color, fonts and saved themes. */
    private fun AppSettings.withLook(prefs: Preferences): AppSettings =
        copy(
            nightSchedule = prefs.decoded<NightSchedule>(Keys.nightSchedule) ?: NightSchedule(),
            customColorArgb = prefs[Keys.customColor],
            readerFonts = prefs.decoded<ReaderFonts>(Keys.readerFonts) ?: ReaderFonts(),
            savedThemes = prefs.decoded<List<String>>(Keys.savedThemes) ?: emptyList(),
        )

    /** The saved four-slot swipe configuration, or null when none is saved or it can't be read. */
    private fun Preferences.storedApolloSwipeConfig(): ApolloSwipeConfig? =
        this[Keys.apolloSwipeConfig]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<ApolloSwipeConfig>(encoded) }.getOrNull()
        }

    /** A JSON-encoded value, or null when it is missing or does not read. */
    private inline fun <reified T> Preferences.decoded(key: Preferences.Key<String>): T? =
        this[key]?.let { encoded -> runCatching { playbackJson.decodeFromString<T>(encoded) }.getOrNull() }

    /** Saved shared swipe settings, or ones migrated from the four-slot format, or the defaults. */
    private fun Preferences.swipeSettings(): SwipeSettings =
        this[Keys.swipeSettings]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<SwipeSettings>(encoded) }.getOrNull()
        } ?: migrateSwipeSettings(storedApolloSwipeConfig())

    private fun Preferences.androidReaderSettings(): AndroidReaderSettings =
        this[Keys.androidReaderSettings]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<AndroidReaderSettings>(encoded) }.getOrNull()
        } ?: AndroidReaderSettings()

    private fun Preferences.playbackPreferences(): PlaybackPreferences =
        this[Keys.playback]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<PlaybackPreferences>(encoded) }.getOrNull()
        } ?: PlaybackPreferences()

    private val playbackJson = Json { ignoreUnknownKeys = true }

    private fun Preferences.threadReadingSettings(): ThreadReadingSettings =
        this[Keys.threadReadingSettings]?.let { encoded ->
            runCatching { playbackJson.decodeFromString<ThreadReadingSettings>(encoded) }.getOrNull()
        } ?: ThreadReadingSettings.Default

    private object Keys {
        val threadReadingSettings = stringPreferencesKey("thread_reading_settings")
        val accentTheme = stringPreferencesKey("accent_theme")
        val threadLayout = stringPreferencesKey("thread_layout")
        val autoScrollToLastSeen = booleanPreferencesKey("auto_scroll_to_last_seen")
        val collectionNewestFirst = booleanPreferencesKey("collection_newest_first")
        val showStickyThreads = booleanPreferencesKey("show_sticky_threads")
        val coverNsfwMedia = booleanPreferencesKey("cover_nsfw_media")
        val historySessionOnly = booleanPreferencesKey("history_session_only")
        val privateSavedFiles = booleanPreferencesKey("private_saved_files")
        val askBeforePhotos = booleanPreferencesKey("ask_before_photos")
        val showSavedMediaTab = booleanPreferencesKey("show_saved_media_tab")
        val fullscreenAutoAdvance = booleanPreferencesKey("fullscreen_auto_advance")
        val hiddenThreadPatterns = stringPreferencesKey("hidden_thread_patterns")
        val postFilterRules = stringPreferencesKey("post_filter_rules")
        val playback = stringPreferencesKey("playback_preferences")
        val coverViolentMedia = booleanPreferencesKey("cover_violent_media")
        val deepMediaScan = booleanPreferencesKey("deep_media_scan")
        val openThreadComments = booleanPreferencesKey("open_thread_comments")
        val themeMode = stringPreferencesKey("theme_mode")
        val amoled = booleanPreferencesKey("amoled")
        val biometricLock = booleanPreferencesKey("biometric_lock")
        val screenPrivacy = booleanPreferencesKey("screen_privacy")
        val openLinksInApp = booleanPreferencesKey("open_links_in_app")
        val dohProvider = stringPreferencesKey("doh_provider")
        val strictDoh = booleanPreferencesKey("strict_doh")
        val saveSearchHistory = booleanPreferencesKey("save_search_history")
        val saveBrowsingHistory = booleanPreferencesKey("save_browsing_history")
        val activeProviderId = stringPreferencesKey("active_provider_id")
        val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
        val unfoldedFeedColumns = intPreferencesKey("unfolded_feed_columns")
        val tabletFeedColumns = intPreferencesKey("tablet_feed_columns")
        val catalogMode = stringPreferencesKey("catalog_mode")
        val sharpPreviews = stringPreferencesKey("sharp_previews")
        val videoCacheMegabytes = intPreferencesKey("video_cache_megabytes")
        val syncViewMode = stringPreferencesKey("sync_view_mode")
        val syncNavigationStyle = stringPreferencesKey("sync_navigation_style")
        val syncFabAction = stringPreferencesKey("sync_fab_action")
        val syncDynamicColor = booleanPreferencesKey("sync_dynamic_color")
        val hideBarsOnScroll = booleanPreferencesKey("hide_bars_on_scroll")
        val backOpensDrawer = booleanPreferencesKey("back_opens_drawer")
        val dimScreen = booleanPreferencesKey("dim_screen")
        val tintedMediaBackground = booleanPreferencesKey("tinted_media_background")
        val mediaPreload = stringPreferencesKey("media_preload")
        val markReadOnScroll = booleanPreferencesKey("mark_read_on_scroll")
        val peekMediaOnLongPress = booleanPreferencesKey("peek_media_on_long_press")
        val cardAutoplay = stringPreferencesKey("card_autoplay")
        val nightSchedule = stringPreferencesKey("night_schedule")
        val customColor = longPreferencesKey("custom_color_argb")
        val readerFonts = stringPreferencesKey("reader_fonts")
        val savedThemes = stringPreferencesKey("saved_themes")
        val apolloSwipeConfig = stringPreferencesKey("apollo_swipe_config")
        val swipeSettings = stringPreferencesKey("swipe_settings")
        val androidReaderSettings = stringPreferencesKey("android_reader_settings")
        val nativeLaunchBoard = stringPreferencesKey("native_launch_board")
        val swipeAnywhereToGoBack = booleanPreferencesKey("swipe_anywhere_to_go_back")
        val iosCompactPosts = booleanPreferencesKey("ios_compact_posts")
        val iosLargeCards = booleanPreferencesKey("ios_large_cards")
        val iosCommentTheme = stringPreferencesKey("ios_comment_theme")
        val iosTextSize = stringPreferencesKey("ios_text_size")
        val snapToCards = booleanPreferencesKey("snap_to_cards")
        val flingSkipsCards = booleanPreferencesKey("fling_skips_cards")
        val snapAnimationSpeed = floatPreferencesKey("snap_animation_speed")
        val sunsetSunriseTheme = booleanPreferencesKey("sunset_sunrise_theme")
        val accentStrength = stringPreferencesKey("accent_strength")
        val cardImageSharePercent = intPreferencesKey("card_image_share_percent")
        val roundedCorners = booleanPreferencesKey("rounded_corners")
        val reduceMotionOverride = booleanPreferencesKey("reduce_motion_override")
        val dimOverlayLevel = floatPreferencesKey("dim_overlay_level")
        val stickyThreadsMode = stringPreferencesKey("sticky_threads_mode")
        val nsfwMode = stringPreferencesKey("nsfw_mode")
        val autoCollapseDepth = intPreferencesKey("auto_collapse_depth")
        val watchedArchiveDays = intPreferencesKey("watched_archive_days")
        val historyRetentionDays = intPreferencesKey("history_retention_days")
        val developerOverlay = booleanPreferencesKey("developer_overlay")
    }
}

private const val MIN_SNAP_ANIMATION_SPEED = 0.1f

/** A color is stored as its 32 ARGB bits, whatever sign the caller's Long carried. */
private const val ARGB_MASK = 0xFFFFFFFFL

private val PRIVACY_DEFAULTS_MIGRATED = booleanPreferencesKey("privacy_defaults_migrated")

/**
 * The saved accent by its stable name. The picker's separate Orange became Orbin's default accent, so a
 * saved `ORANGE` (and anything unknown) reads as [AccentTheme.ORBIN].
 */
internal fun storedAccentTheme(name: String?): AccentTheme =
    AccentTheme.entries.firstOrNull { it.name == name } ?: AccentTheme.ORBIN
