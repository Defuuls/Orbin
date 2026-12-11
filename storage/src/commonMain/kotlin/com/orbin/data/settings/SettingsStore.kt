package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DEFAULT_VIDEO_CACHE_MEGABYTES
import com.orbin.core.model.DEFAULT_WIDE_FEED_COLUMNS
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FormFactor
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.PRIVATE_SAVED_FILES_BY_DEFAULT
import com.orbin.core.model.PlaybackPreferences
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SharpPreviewsMode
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
        // Keep every pattern the reader stored, including ones matching now rejects. The editor
        // flags those; matching skips them. Trimming is the only rewrite.
        val stored = value.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        edit { it[Keys.hiddenThreadPatterns] = playbackJson.encodeToString(stored) }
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

    override suspend fun setFirstRunChoicesSeen(seen: Boolean) {
        edit { it[Keys.firstRunChoicesSeen] = seen }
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

    override suspend fun setFeedLayout(
        surface: String,
        mode: CatalogMode,
    ) {
        edit { prefs ->
            val next = decodeFeedLayouts(prefs[Keys.feedLayouts]).toMutableMap()
            next[surface] = mode
            prefs[Keys.feedLayouts] = encodeFeedLayouts(next)
        }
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
        edit { prefs ->
            prefs[Keys.threadReadingSettings] = playbackJson.encodeToString(settings)
            prefs[Keys.deletedThreadArchive] = settings.deletedThreadArchive
        }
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
            historySessionOnly = this[Keys.historySessionOnly] ?: false,
            privateSavedFiles = this[Keys.privateSavedFiles] ?: PRIVATE_SAVED_FILES_BY_DEFAULT,
            askBeforePhotos = this[Keys.askBeforePhotos] ?: false,
            showSavedMediaTab = this[Keys.showSavedMediaTab] ?: true,
            fullscreenAutoAdvance = this[Keys.fullscreenAutoAdvance] ?: false,
            hiddenThreadPatterns = hiddenThreadPatterns(),
            postFilterRules = postFilterRules(),
            playbackPreferences = playbackPreferences(),
            deepMediaScan = this[Keys.deepMediaScan] ?: false,
            openThreadComments = this[Keys.openThreadComments] ?: false,
            themeMode = AppThemeMode.entries.firstOrNull { it.name == this[Keys.themeMode] } ?: AppThemeMode.SYSTEM,
            amoled = this[Keys.amoled] ?: false,
            biometricLockEnabled = this[Keys.biometricLock] ?: false,
            screenPrivacyEnabled = this[Keys.screenPrivacy] ?: false,
            dohProvider =
                DohProvider.entries.firstOrNull { it.name == this[Keys.dohProvider] }
                    ?: DohProvider.CLOUDFLARE,
            strictDohEnabled = this[Keys.strictDoh] ?: false,
            saveSearchHistory = this[Keys.saveSearchHistory] ?: false,
            saveBrowsingHistory = this[Keys.saveBrowsingHistory] ?: true,
            activeProviderId = this[Keys.activeProviderId] ?: "",
            onboardingCompleted = this[Keys.onboardingCompleted] ?: false,
            firstRunChoicesSeen = this[Keys.firstRunChoicesSeen] ?: false,
            unfoldedFeedColumns = this[Keys.unfoldedFeedColumns] ?: DEFAULT_WIDE_FEED_COLUMNS,
            tabletFeedColumns = this[Keys.tabletFeedColumns] ?: DEFAULT_WIDE_FEED_COLUMNS,
            catalogMode = CatalogMode.entries.firstOrNull { it.name == this[Keys.catalogMode] } ?: CatalogMode.GRID,
            feedLayoutBySurface = decodeFeedLayouts(this[Keys.feedLayouts]),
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
            syncDynamicColor = this[Keys.syncDynamicColor] ?: false,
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
        ).withMediaViewer(this).withLook(this)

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

    private fun Preferences.threadReadingSettings(): ThreadReadingSettings {
        val decoded =
            this[Keys.threadReadingSettings]?.let { encoded ->
                runCatching { playbackJson.decodeFromString<ThreadReadingSettings>(encoded) }.getOrNull()
            } ?: ThreadReadingSettings.Default
        return decoded.copy(deletedThreadArchive = this[Keys.deletedThreadArchive] ?: false)
    }

    private object Keys {
        val threadReadingSettings = stringPreferencesKey("thread_reading_settings")
        val deletedThreadArchive = booleanPreferencesKey("deleted_thread_archive")
        val accentTheme = stringPreferencesKey("accent_theme")
        val threadLayout = stringPreferencesKey("thread_layout")
        val autoScrollToLastSeen = booleanPreferencesKey("auto_scroll_to_last_seen")
        val collectionNewestFirst = booleanPreferencesKey("collection_newest_first")
        val showStickyThreads = booleanPreferencesKey("show_sticky_threads")
        val historySessionOnly = booleanPreferencesKey("history_session_only")
        val privateSavedFiles = booleanPreferencesKey("private_saved_files")
        val askBeforePhotos = booleanPreferencesKey("ask_before_photos")
        val showSavedMediaTab = booleanPreferencesKey("show_saved_media_tab")
        val fullscreenAutoAdvance = booleanPreferencesKey("fullscreen_auto_advance")
        val hiddenThreadPatterns = stringPreferencesKey("hidden_thread_patterns")
        val postFilterRules = stringPreferencesKey("post_filter_rules")
        val playback = stringPreferencesKey("playback_preferences")
        val deepMediaScan = booleanPreferencesKey("deep_media_scan")
        val openThreadComments = booleanPreferencesKey("open_thread_comments")
        val themeMode = stringPreferencesKey("theme_mode")
        val amoled = booleanPreferencesKey("amoled")
        val biometricLock = booleanPreferencesKey("biometric_lock")
        val screenPrivacy = booleanPreferencesKey("screen_privacy")

        // "open_links_in_app" belonged to the removed in-app browser. Old installs may still hold
        // it; it is never read, and the name must not be reused for a different setting.
        val dohProvider = stringPreferencesKey("doh_provider")
        val strictDoh = booleanPreferencesKey("strict_doh")
        val saveSearchHistory = booleanPreferencesKey("save_search_history")
        val saveBrowsingHistory = booleanPreferencesKey("save_browsing_history")
        val activeProviderId = stringPreferencesKey("active_provider_id")
        val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
        val firstRunChoicesSeen = booleanPreferencesKey("first_run_choices_seen")
        val unfoldedFeedColumns = intPreferencesKey("unfolded_feed_columns")
        val tabletFeedColumns = intPreferencesKey("tablet_feed_columns")
        val catalogMode = stringPreferencesKey("catalog_mode")
        val feedLayouts = stringPreferencesKey("feed_layout_by_surface")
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
    }
}

/** A color is stored as its 32 ARGB bits, whatever sign the caller's Long carried. */
private const val ARGB_MASK = 0xFFFFFFFFL

private val PRIVACY_DEFAULTS_MIGRATED = booleanPreferencesKey("privacy_defaults_migrated")

/**
 * The saved accent by its stable name. Unknown names read as [AccentTheme.ORBIN], the violet default.
 * Orange is an opt-in palette, so a saved `ORANGE` stays orange.
 */
internal fun storedAccentTheme(name: String?): AccentTheme =
    AccentTheme.entries.firstOrNull { it.name == name } ?: AccentTheme.ORBIN

/** One surface per line, `key=MODE`. A blank store means every surface still uses the catalog mode. */
internal fun encodeFeedLayouts(layouts: Map<String, CatalogMode>): String =
    layouts.entries.joinToString("\n") { (surface, mode) -> "$surface=${mode.name}" }

internal fun decodeFeedLayouts(raw: String?): Map<String, CatalogMode> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw
        .lineSequence()
        .mapNotNull { line ->
            val split = line.split('=', limit = 2)
            if (split.size != 2) return@mapNotNull null
            val mode = CatalogMode.entries.firstOrNull { it.name == split[1] } ?: return@mapNotNull null
            split[0] to mode
        }.toMap()
}
