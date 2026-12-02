package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.uinext.screens.OFF_LABEL
import com.orbin.uinext.screens.ON_LABEL
import com.orbin.uinext.screens.SettingKind
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsRowsTest {
    @Test
    fun combinedCacheRowReportsMeasuredImageAndVideoBytesWithoutActivityDeletion() {
        val row =
            settingsGroups(AppSettings.Default, false, false, mediaCacheLabel = "4 MiB · 4194304 B")
                .flatMap { it.second }
                .single { it.id == SettingIds.CLEAR_MEDIA_CACHE }
        assertEquals("Clear cache", row.label)
        assertEquals("4 MiB · 4194304 B", row.value)
        assertTrue(row.hint.orEmpty().contains("Keeps browsing history"))
    }

    @Test
    fun sectionsKeepEverySettingReachableExactlyOnce() {
        val groups = settingsGroups(AppSettings.Default, false, false)
        assertEquals(listOf("Appearance", "Privacy and safety", "Data and storage", "About"), groups.map { it.first })
        assertTrue(groups.all { it.second.isNotEmpty() })
        val ids = groups.flatMap { it.second }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(31, ids.size)
        assertEquals(
            setOf(
                "themeMode",
                "amoled",
                "catalogMode",
                "sharpPreviews",
                "accentTheme",
                "coverViolent",
                "biometric",
                "screenPrivacy",
                "openLinksInApp",
                "dohProvider",
                "strictDns",
                "saveSearchHistory",
                "saveBrowsingHistory",
                "coverNsfwMedia",
                "historySessionOnly",
                "privateSavedFiles",
                "askBeforePhotos",
                "showSavedMediaTab",
                "fullscreenAutoAdvance",
                "threadLayout",
                "autoScrollToLastSeen",
                "showStickyThreads",
                "hiddenThreadPatterns",
                "postFilterRules",
                "clearActivity",
                "clearMediaCache",
                "clearImageCache",
                "exportBackup",
                "importBackup",
                "privacy",
                "contact",
            ),
            ids.toSet(),
        )
        assertTrue("colorTheme" !in ids)
        assertTrue("color_theme" !in ids)
    }

    @Test
    fun linksOpenInTheAppByDefaultAndTheRowSaysWhatThatMeans() {
        val row = rowFor(AppSettings.Default, SettingIds.OPEN_LINKS_IN_APP)
        assertEquals("Open links in the app", row.label)
        assertEquals(ON_LABEL, row.value)
        assertTrue("device's DNS" in row.hint.orEmpty())
        assertTrue("clear local activity" in row.hint.orEmpty())
        assertEquals(OFF_LABEL, rowFor(AppSettings(openLinksInApp = false), SettingIds.OPEN_LINKS_IN_APP).value)
        // Strict encrypted DNS does not turn the browser off, and says so.
        assertTrue("in-app browser still use the device's DNS" in STRICT_DNS_HINT)
    }

    @Test
    fun openLinksInAppWritesThroughTheSharedRepository() =
        runTest {
            val repository = FakeSettings()
            val reader = ReaderSettings(repository, FakeHistory(), backgroundScope)
            runCurrent()
            reader.setOpenLinksInApp(false).join()
            assertEquals(false, repository.settings.value.openLinksInApp)
            reader.setOpenLinksInApp(true).join()
            assertEquals(true, repository.settings.value.openLinksInApp)
        }

    @Test
    fun clearingActivityAlsoClearsTheInAppBrowsersSiteData() =
        runTest {
            val cleared = mutableListOf<String>()
            val reader =
                ReaderSettings(
                    FakeSettings(),
                    FakeHistory(),
                    backgroundScope,
                    clearBrowserData = { cleared += "browser" },
                )
            reader.clearActivity { cleared += "caches" }.join()
            assertEquals(listOf("browser", "caches"), cleared)
        }

    private fun rowFor(
        settings: AppSettings,
        id: String,
    ) = settingsGroups(settings, false, false).flatMap { it.second }.single { it.id == id }

    @Test
    fun everyCatalogViewShowsItsSavedSelection() {
        CatalogMode.entries.forEach { mode ->
            val row =
                settingsGroups(AppSettings(catalogMode = mode), false, false)
                    .flatMap { it.second }
                    .single { it.id == SettingIds.CATALOG_MODE }
            assertEquals(SettingKind.CHOICE, row.kind)
            assertEquals(listOf("List", "Grid", "Card"), row.options)
            assertEquals(mode.label, row.value)
            assertEquals(mode.ordinal, row.selected)
        }
    }

    @Test
    fun catalogViewWritesThroughTheSharedRepositoryAndSurvivesReaderRecreation() =
        runTest {
            val repository = FakeSettings()
            val reader = ReaderSettings(repository, FakeHistory(), backgroundScope)
            runCurrent()
            reader.setCatalogMode(CatalogMode.CARD).join()
            runCurrent()
            assertEquals(CatalogMode.CARD, reader.current.value.catalogMode)
            assertEquals(CatalogMode.CARD, repository.settings.value.catalogMode)
            val reopened = ReaderSettings(repository, FakeHistory(), backgroundScope)
            runCurrent()
            assertEquals(CatalogMode.CARD, reopened.current.value.catalogMode)
            assertEquals(AppThemeMode.SYSTEM, reopened.current.value.themeMode)
        }

    @Test
    fun sharpPreviewsWritesThroughTheSharedRepositoryAndDefaultsToWifiOnly() =
        runTest {
            val repository = FakeSettings()
            val reader = ReaderSettings(repository, FakeHistory(), backgroundScope)
            runCurrent()
            assertEquals(SharpPreviewsMode.WIFI_ONLY, reader.current.value.sharpPreviews)
            reader.setSharpPreviews(SharpPreviewsMode.ALWAYS).join()
            runCurrent()
            assertEquals(SharpPreviewsMode.ALWAYS, repository.settings.value.sharpPreviews)
            val reopened = ReaderSettings(repository, FakeHistory(), backgroundScope)
            runCurrent()
            assertEquals(SharpPreviewsMode.ALWAYS, reopened.current.value.sharpPreviews)
            val row =
                settingsGroups(AppSettings(), false, false)
                    .flatMap { it.second }
                    .single { it.id == SettingIds.SHARP_PREVIEWS }
            assertEquals(SettingKind.CHOICE, row.kind)
            assertEquals(listOf("Always", "Wi-Fi only", "Never"), row.options)
            assertEquals("Wi-Fi only", row.value)
            assertEquals(1, row.selected)
        }

    @Test
    fun theRowsShowTheCurrentSettings() {
        val rows =
            settingsGroups(
                AppSettings(themeMode = AppThemeMode.DARK),
                clearArmed = false,
                imageCacheCleared = false,
            ).flatMap { it.second }.associateBy { it.id }

        assertTrue(rows.keys.none { "nsfw" in it.lowercase() && it != "coverNsfwMedia" })
        // On by default, as on Android.
        assertEquals(ON_LABEL, rows.getValue(SettingIds.COVER_VIOLENT).value)
        val theme = rows.getValue(SettingIds.THEME)
        assertEquals(SettingKind.CHOICE, theme.kind)
        assertEquals(listOf("System", "Light", "Dark"), theme.options)
        assertEquals("Dark", theme.value)
        assertEquals(2, theme.selected)
    }

    @Test
    fun thePrivacyPolicyAndContactAreReachableFromSettings() {
        val rows =
            settingsGroups(AppSettings(), clearArmed = false, imageCacheCleared = false)
                .flatMap { it.second }
                .associateBy { it.id }

        assertEquals(SettingKind.ACTION, rows.getValue(SettingIds.PRIVACY).kind)
        assertEquals(SettingKind.ACTION, rows.getValue(SettingIds.CONTACT).kind)
        assertTrue(PRIVACY_POLICY_URL.startsWith("https://"))
        assertTrue(CONTACT_URL.startsWith("https://"))
    }

    @Test
    fun appearanceHasBrightnessAmoledCatalogViewAndSharpPreviews() {
        val appearance = settingsGroups(AppSettings(), false, false).single { it.first == "Appearance" }.second
        assertEquals(
            listOf(
                SettingIds.THEME,
                SettingIds.AMOLED,
                SettingIds.CATALOG_MODE,
                SettingIds.SHARP_PREVIEWS,
            ),
            appearance.map { it.id },
        )
        assertEquals(
            listOf("Theme", "AMOLED black", "Catalog view", "Sharp previews"),
            appearance.map { it.label },
        )
        val catalog = appearance.single { it.id == SettingIds.CATALOG_MODE }
        assertEquals(listOf("List", "Grid", "Card"), catalog.options)
        assertEquals("Grid", catalog.value)
        assertEquals(1, catalog.selected)
    }

    @Test
    fun theViolentMediaCoverCanBeTurnedOff() {
        val row =
            settingsGroups(AppSettings(coverViolentMedia = false), clearArmed = false, imageCacheCleared = false)
                .flatMap { it.second }
                .single { it.id == SettingIds.COVER_VIOLENT }
        assertEquals(OFF_LABEL, row.value)
        assertEquals(SettingKind.TOGGLE, row.kind)
        assertEquals(false, row.checked)
    }

    @Test
    fun clearingActivityAsksForASecondTap() {
        fun clearRow(armed: Boolean) =
            settingsGroups(AppSettings.Default, clearArmed = armed, imageCacheCleared = false)
                .flatMap { it.second }
                .single { it.id == SettingIds.CLEAR_ACTIVITY }
                .value

        assertEquals("Delete", clearRow(armed = false))
        assertEquals("Tap again to delete", clearRow(armed = true))
    }

    @Test
    fun theVersionRowNamesTheAndroidReleaseAndTheTestFlightBuild() {
        val rows =
            settingsGroups(
                AppSettings.Default,
                clearArmed = false,
                imageCacheCleared = false,
                version = AppVersion(name = "158-Yuzu", build = "176.202609262351"),
            ).flatMap { it.second }.associateBy { it.id }

        val version = rows.getValue(SettingIds.VERSION)
        assertEquals(SettingKind.INFO, version.kind)
        assertEquals("158-Yuzu", version.value)
        assertEquals("Build 176.202609262351", version.hint)
    }

    @Test
    fun aBuildWithNoVersionShowsNoVersionRow() {
        val ids =
            settingsGroups(AppSettings.Default, clearArmed = false, imageCacheCleared = false)
                .flatMap { it.second }
                .map { it.id }

        assertTrue(SettingIds.VERSION !in ids)
    }

    @Test
    fun destructiveRowsUseTheDestructiveFlag() {
        val rows =
            settingsGroups(AppSettings.Default, clearArmed = false, imageCacheCleared = false)
                .flatMap { it.second }
                .associateBy { it.id }
        assertTrue(rows.getValue(SettingIds.CLEAR_ACTIVITY).destructive)
        assertTrue(rows.getValue(SettingIds.CLEAR_IMAGE_CACHE).destructive)
        assertTrue(!rows.getValue(SettingIds.EXPORT_BACKUP).destructive)
    }

    @Test
    fun privacySettingsIncludeShieldDohAndHistoryToggles() {
        val rows =
            settingsGroups(
                AppSettings(
                    screenPrivacyEnabled = true,
                    strictDohEnabled = true,
                    saveSearchHistory = false,
                    saveBrowsingHistory = false,
                ),
                clearArmed = false,
                imageCacheCleared = false,
            ).flatMap { it.second }.associateBy { it.id }

        assertEquals(ON_LABEL, rows.getValue(SettingIds.SCREEN_PRIVACY).value)
        assertEquals(true, rows.getValue(SettingIds.SCREEN_PRIVACY).checked)
        assertEquals(SettingKind.CHOICE, rows.getValue(SettingIds.DOH_PROVIDER).kind)
        assertEquals(ON_LABEL, rows.getValue(SettingIds.STRICT_DOH).value)
        assertEquals(OFF_LABEL, rows.getValue(SettingIds.SAVE_SEARCH_HISTORY).value)
        assertEquals(false, rows.getValue(SettingIds.SAVE_SEARCH_HISTORY).checked)
        assertEquals(OFF_LABEL, rows.getValue(SettingIds.SAVE_BROWSING_HISTORY).value)
        assertEquals(false, rows.getValue(SettingIds.SAVE_BROWSING_HISTORY).checked)
    }

    @Test
    fun nativeSettingsExposesAndActivatesBackupAndCloudSyncRows() =
        runTest {
            val reader =
                ReaderSettings(
                    FakeSettingsRepository(),
                    FakeHistoryRepository(),
                    backgroundScope,
                )
            val invoked = mutableListOf<String>()
            val native =
                NativeSettings(
                    reader = reader,
                    setAppLock = {},
                    exportBackup = { invoked += "export" },
                    importBackup = { invoked += "import" },
                    setCloudSyncEnabled = { invoked += "cloud:$it" },
                    syncCloudNow = { invoked += "syncNow" },
                    deleteCloudData = { invoked += "deleteCloud" },
                )
            val cloud = CloudSyncState(available = true, enabled = false, detail = "Ready")
            val rowIds =
                native
                    .sections(AppSettings.Default, cloudSync = cloud)
                    .flatMap { it.rows }
                    .map { it.id }
                    .toSet()
            assertTrue(SettingIds.EXPORT_BACKUP in rowIds)
            assertTrue(SettingIds.IMPORT_BACKUP in rowIds)
            assertTrue("cloudSyncEnable" in rowIds)
            assertTrue("cloudSyncNow" in rowIds)
            assertTrue("cloudSyncDelete" in rowIds)

            assertTrue(native.activate(SettingIds.EXPORT_BACKUP, AppSettings.Default, cloud))
            assertTrue(native.activate(SettingIds.IMPORT_BACKUP, AppSettings.Default, cloud))
            assertTrue(native.activate("cloudSyncEnable", AppSettings.Default, cloud))
            assertTrue(native.activate("cloudSyncNow", AppSettings.Default, cloud))
            assertTrue(native.activate("cloudSyncDelete", AppSettings.Default, cloud))
            assertTrue(native.activate("cloudSyncDelete", AppSettings.Default, cloud))
            assertEquals(listOf("export", "import", "cloud:true", "syncNow", "deleteCloud"), invoked)
        }
}
