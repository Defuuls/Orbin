package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import com.orbin.core.model.AccentStrength
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeAction
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.BackupDocument
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.DownloadOrganization
import com.orbin.core.model.MediaPreload
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.StickyThreadsMode
import com.orbin.core.model.SyncFabAction
import com.orbin.core.model.SyncNavigationStyle
import com.orbin.core.model.SyncViewMode
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.decodeBackupDocument
import com.orbin.core.model.portableExport
import com.orbin.domain.repository.restorePortableSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsBackupRoundTripTest {
    private fun CoroutineScope.dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage =
                OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = {
                        val suffix = Random.nextLong().toString(16)
                        FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "orbin-backup-rt-$suffix.preferences_pb"
                    },
                ),
            scope = this,
        )

    private fun expectedBackupSettings(): AppSettings =
        AppSettings(
            accentTheme = AccentTheme.EMERALD,
            threadLayout = ThreadLayout.FLAT,
            autoScrollToLastSeen = false,
            showStickyThreads = false,
            collectionNewestFirst = false,
            coverNsfwMedia = true,
            showSavedMediaTab = false,
            fullscreenAutoAdvance = true,
            hiddenThreadPatterns = listOf("spoiler.*"),
            postFilterRules = listOf(PostFilterRule(PostFilterKind.POSTER_ID, "abc123")),
            coverViolentMedia = false,
            deepMediaScan = true,
            themeMode = AppThemeMode.DARK,
            amoled = true,
            openThreadComments = true,
            activeProviderId = "fourchan",
            unfoldedFeedColumns = 3,
            tabletFeedColumns = 4,
            catalogMode = CatalogMode.CARD,
            sharpPreviews = SharpPreviewsMode.ALWAYS,
            videoCacheMegabytes = 500,
            syncViewMode = SyncViewMode.COMPACT,
            syncNavigationStyle = SyncNavigationStyle.DRAWER_ONLY,
            syncFabAction = SyncFabAction.SEARCH,
            syncDynamicColor = false,
            hideBarsOnScroll = true,
            backOpensDrawer = true,
            markReadOnScroll = true,
            peekMediaOnLongPress = false,
            cardAutoplay = CardAutoplayMode.ALWAYS,
            dimScreen = true,
            tintedMediaBackground = false,
            mediaPreload =
                MediaPreload(
                    thumbnails = SharpPreviewsMode.NEVER,
                    images = SharpPreviewsMode.ALWAYS,
                    clips = SharpPreviewsMode.WIFI_ONLY,
                ),
            nightSchedule = NightSchedule(enabled = true, startMinute = 1320, endMinute = 420),
            customColorArgb = 0xFF1E88E5L,
            readerFonts = ReaderFonts(titles = ReaderFont.CONDENSED, body = ReaderFont.SERIF),
            savedThemes = listOf("""{"name":"Orbin"}"""),
            apolloSwipeConfig = ApolloSwipeConfig(shortLeft = ApolloSwipeAction.HIDE),
            androidReader =
                AndroidReaderSettings(
                    confirmExit = true,
                    defaultCatalogSort = CatalogSort.REPLY_COUNT,
                    downloadOrganization = DownloadOrganization.BY_BOARD,
                ),
            nativeLaunchBoard = "fourchan/g",
            swipeAnywhereToGoBack = true,
            iosCompactPosts = true,
            iosLargeCards = true,
            iosCommentTheme = "monochrome",
            iosTextSize = "Large",
            snapToCards = false,
            flingSkipsCards = false,
            snapAnimationSpeed = 1.75f,
            sunsetSunriseTheme = true,
            accentStrength = AccentStrength.STRONG,
            cardImageSharePercent = 70,
            roundedCorners = false,
            reduceMotionOverride = false,
            dimOverlayLevel = 0.35f,
            stickyThreadsMode = StickyThreadsMode.HIDE,
            nsfwMode = NsfwMode.SHOW,
            autoCollapseDepth = 3,
            watchedArchiveDays = 21,
            historyRetentionDays = 60,
            developerOverlay = true,
        )

    @Test
    fun backupRestoreRoundTripsAllExistingOmittedAndNewSettings() =
        runTest {
            val expected = expectedBackupSettings()
            val json =
                Json {
                    ignoreUnknownKeys = true
                    encodeDefaults = true
                }
            val encoded =
                json.encodeToString(
                    BackupDocument.serializer(),
                    BackupDocument(settings = expected.portableExport()),
                )
            val decoded = json.decodeBackupDocument(encoded)

            val target = SettingsStore(backgroundScope.dataStore())
            target.restorePortableSettings(decoded.settings)
            val restored = target.settings.first()

            assertEquals(expected, restored)
        }
}
