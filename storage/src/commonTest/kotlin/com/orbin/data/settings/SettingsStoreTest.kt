package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeAction
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.BoardId
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.DohProvider
import com.orbin.core.model.EdgeSwipeSet
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.SurfaceSwipeSettings
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.core.model.ThreadStats
import com.orbin.core.model.UserContentFilters
import com.orbin.domain.repository.restorePortableSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The shared app settings over a real DataStore file, on the Android host and on iOS. */
class SettingsStoreTest {
    private fun storedPatternThread(subject: String) =
        CatalogThread(
            ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(1)),
            Post(
                PostId(1),
                BoardId("g"),
                ThreadId(1),
                true,
                subject = subject,
                comment = PostComment.Empty,
            ),
            ThreadStats(),
        )

    private fun CoroutineScope.dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage =
                OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = {
                        FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "settings-${Random.nextLong()}.preferences_pb"
                    },
                ),
            scope = this,
        )

    @Test
    fun featurePreferencesRoundTripWithoutRevivingLegacyThemeKeys() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit { it[LegacyThemeMigration.COLOR_THEME] = "PURPLE" }
            val store = SettingsStore(dataStore)
            val rules = listOf(PostFilterRule(PostFilterKind.COUNTRY, "Example"))
            store.setAccentTheme(AccentTheme.TEAL)
            store.setThreadLayout(ThreadLayout.FLAT)
            store.setHistorySessionOnly(true)
            store.setPrivateSavedFiles(true)
            store.setFullscreenAutoAdvance(true)
            store.setHiddenThreadPatterns(listOf("example.*"))
            store.setPostFilterRules(rules)
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(AccentTheme.TEAL, restored.accentTheme)
            assertEquals(ThreadLayout.FLAT, restored.threadLayout)
            assertTrue(restored.historySessionOnly)
            assertTrue(restored.privateSavedFiles)
            assertTrue(restored.fullscreenAutoAdvance)
            assertEquals(listOf("example.*"), restored.hiddenThreadPatterns)
            assertEquals(rules, restored.postFilterRules)
            assertTrue(LegacyThemeMigration.COLOR_THEME !in dataStore.data.first())
        }

    @Test
    fun aRejectedThreadPatternSurvivesSaveRestoreAndReload() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            store.setHiddenThreadPatterns(listOf("(a+)+", "[", "spam"))
            val withAds = store.settings.first().hiddenThreadPatterns + "ads"
            store.setHiddenThreadPatterns(withAds)
            val reloaded = SettingsStore(dataStore).settings.first().hiddenThreadPatterns
            assertEquals(listOf("(a+)+", "[", "spam", "ads"), reloaded)

            store.setHiddenThreadPatterns(listOf("gone"))
            store.restorePortableSettings(AppSettings(hiddenThreadPatterns = reloaded))
            val afterRestore = SettingsStore(dataStore).settings.first().hiddenThreadPatterns
            assertEquals(listOf("(a+)+", "[", "spam", "ads"), afterRestore)

            val filters = UserContentFilters(threadPatterns = afterRestore)
            assertFalse(filters.hidesThread(storedPatternThread("aaaa")))
            assertFalse(filters.hidesThread(storedPatternThread("[")))
            assertTrue(filters.hidesThread(storedPatternThread("spam here")))
            assertTrue(filters.hidesThread(storedPatternThread("buy ads today")))
        }

    @Test
    fun newSavesArePrivateUntilTheReaderTurnsThatOff() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            assertTrue(store.settings.first().privateSavedFiles)

            store.setPrivateSavedFiles(false)

            assertFalse(SettingsStore(dataStore).settings.first().privateSavedFiles)
        }

    @Test
    fun aSavedFourSlotSwipeConfigMigratesIntoTheSharedSwipeSettings() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("apollo_swipe_config")] =
                    """{"shortRight":"SAVE","longRight":"OPEN_BOARD","shortLeft":"COLLAPSE","longLeft":"NONE"}"""
            }
            val store = SettingsStore(dataStore)
            val migrated = store.settings.first().swipeSettings
            assertEquals(
                EdgeSwipeSet(SwipeAction.SAVE, SwipeAction.OPEN_BOARD, SwipeAction.HIDE, SwipeAction.NONE),
                migrated.posts.edge,
            )
            assertEquals(SwipeSettings.Default.replies, migrated.replies)
            assertEquals(
                ApolloSwipeAction.COLLAPSE,
                store.settings
                    .first()
                    .apolloSwipeConfig.shortLeft,
            )
        }

    @Test
    fun swipeSettingsRoundTripAndStayInStepWithTheFourSlotConfig() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            assertEquals(SwipeSettings.Default, store.settings.first().swipeSettings)
            val custom =
                SwipeSettings(
                    posts =
                        SurfaceSwipeSettings(
                            edge =
                                EdgeSwipeSet(
                                    SwipeAction.SHARE,
                                    SwipeAction.COPY_LINK,
                                    SwipeAction.HIDE,
                                    SwipeAction.WATCH,
                                ),
                            sequential =
                                SequentialSwipeSet(
                                    true,
                                    listOf(SwipeAction.SAVE, SwipeAction.HIDE),
                                    vibrate = true,
                                ),
                        ),
                    replies =
                        SurfaceSwipeSettings(
                            edge = EdgeSwipeSet(SwipeAction.COLLAPSE, SwipeAction.FILTER_POSTER_ID),
                        ),
                    swipeToHidePosts = false,
                )
            store.setSwipeSettings(custom)
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(custom, restored.swipeSettings)
            assertEquals(
                ApolloSwipeConfig(
                    ApolloSwipeAction.SHARE,
                    ApolloSwipeAction.NONE,
                    ApolloSwipeAction.HIDE,
                    ApolloSwipeAction.WATCH,
                ),
                restored.apolloSwipeConfig,
            )
            store.setApolloSwipeConfig(ApolloSwipeConfig(shortRight = ApolloSwipeAction.SAVE))
            val afterLegacySave = SettingsStore(dataStore).settings.first().swipeSettings
            assertEquals(SwipeAction.SAVE, afterLegacySave.posts.edge.leadingShort)
            assertEquals(custom.posts.sequential, afterLegacySave.posts.sequential)
            assertEquals(custom.replies, afterLegacySave.replies)
            assertEquals(false, afterLegacySave.swipeToHidePosts)
        }

    @Test
    fun threadReadingSettingsRoundTrip() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            assertEquals(ThreadReadingSettings.Default, store.settings.first().threadReading)
            val custom =
                ThreadReadingSettings(
                    highlightNewReplies = false,
                    colorfulIndents = false,
                    quotePreviews = false,
                    volumeKeyNavigation = true,
                    deletedThreadArchive = true,
                    liveRefresh = LiveRefreshInterval.OFF,
                )
            store.setThreadReadingSettings(custom)
            assertEquals(custom, SettingsStore(dataStore).settings.first().threadReading)
        }

    @Test
    fun aStoredOrbinAccentRestoresToTheVioletDefault() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit { it[stringPreferencesKey("accent_theme")] = "ORBIN" }
            assertEquals(AccentTheme.ORBIN, SettingsStore(dataStore).settings.first().accentTheme)
            assertEquals(AccentTheme.ORBIN, storedAccentTheme("ORBIN"))
        }

    fun aSavedOrangeAccentStaysTheOptInOrangePalette() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit { it[stringPreferencesKey("accent_theme")] = "ORANGE" }
            assertEquals(AccentTheme.ORANGE, SettingsStore(dataStore).settings.first().accentTheme)
            assertEquals(AccentTheme.ORBIN, storedAccentTheme(null))
            assertEquals(AccentTheme.TEAL, storedAccentTheme("TEAL"))
        }

    @Test
    fun scopedPlaybackPersistsAndResetResumesInheritance() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            val site = PlaybackScope("4chan")
            val board = PlaybackScope("4chan", "gif")
            store.setPlaybackSettings(site, PlaybackSettings(autoplay = false))
            store.setPlaybackSettings(board, PlaybackSettings(startMuted = false))
            val restored = SettingsStore(dataStore).settings.first().playbackPreferences
            assertEquals(false, restored.forScope(board).startMuted)
            assertEquals(false, restored.forScope(PlaybackScope("4chan", "g")).autoplay)
            assertEquals(true, restored.forScope(PlaybackScope("bbwchan", "gif")).autoplay)
            store.setPlaybackSettings(board, null)
            assertEquals(
                false,
                SettingsStore(dataStore)
                    .settings
                    .first()
                    .playbackPreferences
                    .forScope(board)
                    .autoplay,
            )
            assertEquals(
                true,
                SettingsStore(dataStore)
                    .settings
                    .first()
                    .playbackPreferences
                    .forScope(board)
                    .startMuted,
            )
        }

    @Test
    fun malformedPlaybackDoesNotPreventOtherSettingsFromLoading() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("playback_preferences")] = "invalid"
                it[booleanPreferencesKey("screen_privacy")] = true
            }
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(AppSettings.Default.playbackPreferences, restored.playbackPreferences)
            assertTrue(restored.screenPrivacyEnabled)
        }

    @Test
    fun androidReaderSettingsDefaultAndRoundTrip() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            val fresh = store.settings.first().androidReader
            assertEquals(AndroidReaderSettings(), fresh)
            assertEquals(false, fresh.confirmExit)
            assertEquals(true, fresh.showBottomNavLabels)
            val updated =
                fresh.copy(
                    confirmExit = true,
                    showPostAuthor = false,
                    dataSavingMode = true,
                    defaultCatalogSort = CatalogSort.REPLY_COUNT,
                    cards = fresh.cards.copy(imageAboveTitle = true),
                )
            store.setAndroidReaderSettings(updated)
            val restored = SettingsStore(dataStore).settings.first().androidReader
            assertEquals(updated, restored)
            assertEquals(true, restored.cards.imageAboveTitle)
            assertEquals(false, restored.slides.imageAboveTitle)
        }

    @Test
    fun malformedAndroidReaderSettingsFallBackWithoutLosingOtherSettings() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("android_reader_settings")] = "invalid"
                it[booleanPreferencesKey("screen_privacy")] = true
            }
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(AndroidReaderSettings(), restored.androidReader)
            assertTrue(restored.screenPrivacyEnabled)
        }

    fun theLookIsKeptAcrossLaunches() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val schedule =
                com.orbin.core.model
                    .NightSchedule(enabled = true, startMinute = 1290, endMinute = 390)
            val fonts =
                com.orbin.core.model
                    .ReaderFonts(body = com.orbin.core.model.ReaderFont.SERIF)
            SettingsStore(dataStore).run {
                setNightSchedule(schedule)
                setCustomColor(0xFF1E88E5)
                setReaderFonts(fonts)
                setSavedThemes(listOf("""{"name":"Harbor"}"""))
            }
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(schedule, restored.nightSchedule)
            assertEquals(0xFF1E88E5, restored.customColorArgb)
            assertEquals(fonts, restored.readerFonts)
            assertEquals(listOf("""{"name":"Harbor"}"""), restored.savedThemes)
            SettingsStore(dataStore).setCustomColor(null)
            assertEquals(null, SettingsStore(dataStore).settings.first().customColorArgb)
        }

    @Test
    fun barsStayPutUntilHidingOnScrollIsTurnedOn() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            assertEquals(false, SettingsStore(dataStore).settings.first().hideBarsOnScroll)
            SettingsStore(dataStore).setHideBarsOnScroll(true)
            assertEquals(true, SettingsStore(dataStore).settings.first().hideBarsOnScroll)
            assertEquals(false, SettingsStore(dataStore).settings.first().backOpensDrawer)
            SettingsStore(dataStore).setBackOpensDrawer(true)
            assertEquals(true, SettingsStore(dataStore).settings.first().backOpensDrawer)
            assertEquals(false, SettingsStore(dataStore).settings.first().dimScreen)
            SettingsStore(dataStore).setDimScreen(true)
            assertEquals(true, SettingsStore(dataStore).settings.first().dimScreen)
            assertEquals(false, SettingsStore(dataStore).settings.first().markReadOnScroll)
            SettingsStore(dataStore).setMarkReadOnScroll(true)
            assertEquals(true, SettingsStore(dataStore).settings.first().markReadOnScroll)
            assertEquals(true, SettingsStore(dataStore).settings.first().peekMediaOnLongPress)
            SettingsStore(dataStore).setPeekMediaOnLongPress(false)
            assertEquals(false, SettingsStore(dataStore).settings.first().peekMediaOnLongPress)
            assertEquals(CardAutoplayMode.NEVER, SettingsStore(dataStore).settings.first().cardAutoplay)
            SettingsStore(dataStore).setCardAutoplay(CardAutoplayMode.WIFI_ONLY)
            assertEquals(CardAutoplayMode.WIFI_ONLY, SettingsStore(dataStore).settings.first().cardAutoplay)
        }

    @Test
    fun nativeLaunchBoardAndSwipeBackAreKept() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            assertEquals("", SettingsStore(dataStore).settings.first().nativeLaunchBoard)
            assertEquals(false, SettingsStore(dataStore).settings.first().swipeAnywhereToGoBack)
            SettingsStore(dataStore).setNativeLaunchBoard("fourchan/g")
            SettingsStore(dataStore).setSwipeAnywhereToGoBack(true)
            assertEquals("fourchan/g", SettingsStore(dataStore).settings.first().nativeLaunchBoard)
            assertEquals(true, SettingsStore(dataStore).settings.first().swipeAnywhereToGoBack)
        }

    @Test
    fun everyCatalogModeSurvivesAStoreWrapperRecreation() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            AppThemeMode.entries.forEach { mode ->
                store.setThemeMode(mode)
                listOf(true, false).forEach { amoled ->
                    store.setAmoled(amoled)
                    CatalogMode.entries.forEach { catalogMode ->
                        store.setCatalogMode(catalogMode)
                        val restored = SettingsStore(dataStore).settings.first()
                        assertEquals(catalogMode, restored.catalogMode)
                        assertEquals(mode, restored.themeMode)
                        assertEquals(amoled, restored.amoled)
                    }
                }
            }
        }

    @Test
    fun legacyColorAndColumnSettingsAreIgnoredWithoutLosingOtherSettings() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("color_theme")] = "FUTURE_COLOR"
                it[intPreferencesKey("tablet_catalog_columns")] = 8
                it[stringPreferencesKey("theme_mode")] = "DARK"
            }
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(CatalogMode.GRID, restored.catalogMode)
            assertEquals(AppThemeMode.DARK, restored.themeMode)
            assertTrue(LegacyThemeMigration.COLOR_THEME !in dataStore.data.first())
            assertEquals(8, dataStore.data.first()[intPreferencesKey("tablet_catalog_columns")])
        }

    @Test
    fun unknownCatalogModeFallsBackToGridWithoutLosingOtherSettings() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("catalog_mode")] = "FUTURE_MODE"
                it[booleanPreferencesKey("screen_privacy")] = true
            }

            val restored = SettingsStore(dataStore).settings.first()

            assertEquals(CatalogMode.GRID, restored.catalogMode)
            assertTrue(restored.screenPrivacyEnabled)
        }

    @Test
    fun everySharpPreviewsModeSurvivesAStoreWrapperRecreation() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            SharpPreviewsMode.entries.forEach { mode ->
                store.setSharpPreviews(mode)
                val restored = SettingsStore(dataStore).settings.first()
                assertEquals(mode, restored.sharpPreviews)
            }
        }

    @Test
    fun unknownSharpPreviewsFallsBackToWifiOnlyWithoutLosingOtherSettings() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("sharp_previews")] = "FUTURE_MODE"
                it[booleanPreferencesKey("screen_privacy")] = true
            }
            val restored = SettingsStore(dataStore).settings.first()
            assertEquals(SharpPreviewsMode.WIFI_ONLY, restored.sharpPreviews)
            assertTrue(restored.screenPrivacyEnabled)
        }

    @Test
    fun aMissingSharpPreviewsKeyDefaultsToWifiOnly() =
        runTest {
            assertEquals(
                SharpPreviewsMode.WIFI_ONLY,
                SettingsStore(backgroundScope.dataStore()).settings.first().sharpPreviews,
            )
        }

    @Test
    fun savedCatalogModeTakesPrecedenceOverIgnoredLegacyValues() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[stringPreferencesKey("color_theme")] = "PURPLE"
                it[intPreferencesKey("tablet_catalog_columns")] = -1
            }
            SettingsStore(dataStore).setCatalogMode(CatalogMode.GRID)

            assertEquals(CatalogMode.GRID, SettingsStore(dataStore).settings.first().catalogMode)
            assertTrue(LegacyThemeMigration.COLOR_THEME !in dataStore.data.first())
            assertEquals(-1, dataStore.data.first()[intPreferencesKey("tablet_catalog_columns")])
        }

    @Test
    fun aNewInstallLeavesDynamicColorOffAndAStoredValueStays() =
        runTest {
            assertEquals(false, SettingsStore(backgroundScope.dataStore()).settings.first().syncDynamicColor)
            val dataStore = backgroundScope.dataStore()
            dataStore.edit { it[booleanPreferencesKey("sync_dynamic_color")] = true }
            assertEquals(true, SettingsStore(dataStore).settings.first().syncDynamicColor)
            dataStore.edit { it[booleanPreferencesKey("sync_dynamic_color")] = false }
            assertEquals(false, SettingsStore(dataStore).settings.first().syncDynamicColor)
        }

    @Test
    fun aNewStoreStartsWithTheDefaults() =
        runTest {
            assertEquals(AppSettings.Default, SettingsStore(backgroundScope.dataStore()).settings.first())
        }

    @Test
    fun theRemovedNsfwHideKeysAreIgnored() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[booleanPreferencesKey("hide_nsfw_boards")] = true
                it[booleanPreferencesKey("nsfw_each_session")] = true
            }
            assertEquals(AppSettings.Default, SettingsStore(dataStore).settings.first())
        }

    @Test
    fun existingStoresOpenThreadVideosUntilCommentsAreEnabled() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit { it[stringPreferencesKey("theme_mode")] = "DARK" }

            val restored = SettingsStore(dataStore).settings.first()

            assertEquals(false, restored.openThreadComments)
            assertEquals(AppThemeMode.DARK, restored.themeMode)
        }

    @Test
    fun chatButtonPreferencePersistsAcrossStoreWrapperRecreation() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = SettingsStore(dataStore)
            store.setAmoled(true)
            store.setOpenThreadComments(true)

            val restored = SettingsStore(dataStore)
            assertEquals(true, restored.settings.first().openThreadComments)
            restored.setOpenThreadComments(false)

            val reset = SettingsStore(dataStore).settings.first()
            assertEquals(false, reset.openThreadComments)
            assertTrue(reset.amoled)
        }

    @Test
    fun whatIsSetIsReadBack() =
        runTest {
            val store = SettingsStore(backgroundScope.dataStore())

            store.setThemeMode(AppThemeMode.DARK)
            store.setAmoled(true)

            val settings = store.settings.first()
            assertEquals(AppThemeMode.DARK, settings.themeMode)
            assertTrue(settings.amoled)
        }

    @Test
    fun itReadsTheKeysAndroidHasAlwaysWritten() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[booleanPreferencesKey("amoled")] = true
                // Left behind by builds that still had app covers; read and ignored.
                it[booleanPreferencesKey("cover_nsfw_media")] = true
                it[booleanPreferencesKey("cover_violent_media")] = true
                it[stringPreferencesKey("theme_mode")] = "LIGHT"
            }

            val settings = SettingsStore(dataStore).settings.first()
            assertTrue(settings.amoled)
            assertEquals(AppThemeMode.LIGHT, settings.themeMode)
            assertEquals(CatalogMode.GRID, settings.catalogMode)
        }

    @Test
    fun privacyAndSecuritySettingsPersistAndReadBack() =
        runTest {
            val store = SettingsStore(backgroundScope.dataStore())

            store.setScreenPrivacyEnabled(true)
            store.setDohProvider(DohProvider.NEXTDNS)
            store.setStrictDohEnabled(true)
            store.setSaveSearchHistory(true)
            store.setSaveBrowsingHistory(false)

            val settings = store.settings.first()
            assertTrue(settings.screenPrivacyEnabled)
            assertEquals(DohProvider.NEXTDNS, settings.dohProvider)
            assertTrue(settings.strictDohEnabled)
            assertEquals(true, settings.saveSearchHistory)
            assertEquals(false, settings.saveBrowsingHistory)
        }

    @Test
    fun mediaViewerChoicesRoundTrip() =
        runTest {
            val store = SettingsStore(backgroundScope.dataStore())
            assertTrue(store.settings.first().tintedMediaBackground)
            assertEquals(MediaPreload(), store.settings.first().mediaPreload)
            val preload =
                MediaPreload(
                    thumbnails = SharpPreviewsMode.WIFI_ONLY,
                    images = SharpPreviewsMode.NEVER,
                    clips = SharpPreviewsMode.ALWAYS,
                )
            store.setTintedMediaBackground(false)
            store.setMediaPreload(preload)
            val settings = store.settings.first()
            assertEquals(false, settings.tintedMediaBackground)
            assertEquals(preload, settings.mediaPreload)
        }

    @Test
    fun redesignRestoreLeavesStoredColourUntouched() =
        runTest {
            val store = preparedColourStore()
            store.restorePortableSettings(colourBackup(), redesign = true)
            val stored = store.settings.first()
            assertEquals(AccentTheme.TEAL, stored.accentTheme)
            assertEquals(0xFF1E88E5, stored.customColorArgb)
            assertTrue(stored.syncDynamicColor)
            assertTrue(stored.amoled)
        }

    @Test
    fun theOldRestoreWritesTheAccentBack() =
        runTest {
            val store = preparedColourStore()
            store.restorePortableSettings(colourBackup(), redesign = false)
            val stored = store.settings.first()
            assertEquals(AccentTheme.CYAN, stored.accentTheme)
            assertEquals(0xFF1E88E5, stored.customColorArgb)
            assertTrue(stored.syncDynamicColor)
        }

    private suspend fun CoroutineScope.preparedColourStore(): SettingsStore {
        val store = SettingsStore(dataStore())
        store.setAccentTheme(AccentTheme.TEAL)
        store.setCustomColor(0xFF1E88E5)
        store.setSyncDynamicColor(true)
        return store
    }

    private fun colourBackup() =
        AppSettings(
            accentTheme = AccentTheme.CYAN,
            customColorArgb = 0xFF010203,
            syncDynamicColor = false,
            amoled = true,
        )
}
