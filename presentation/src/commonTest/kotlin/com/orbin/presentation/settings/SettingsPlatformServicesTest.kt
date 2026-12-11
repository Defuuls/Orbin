package com.orbin.presentation.settings

import com.orbin.presentation.runOnMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Which [SettingsServices] each platform's rows reach. A service a platform leaves to the
 * do-nothing default must never sit behind a row that says it did something.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsPlatformServicesTest {
    @Test
    fun iosRowsReachOnlyTheServicesIosProvides() =
        runOnMain {
            val reached = everyRowActivated(SettingPlatform.IOS)
            assertEquals(IOS_PROVIDED + IOS_LEFT_IDLE, reached)
        }

    @Test
    fun theCacheRowsStayAndroidOnly() {
        val android = SettingsCatalog.ids(SettingPlatform.ANDROID)
        val ios = SettingsCatalog.ids(SettingPlatform.IOS)
        for (id in CACHE_ROWS) {
            assertTrue(id in android, id)
            assertFalse(id in ios, id)
        }
    }

    @Test
    fun clearingActivityAlsoClearsTheDeviceOnBothPlatforms() =
        runOnMain {
            for (platform in listOf(SettingPlatform.ANDROID, SettingPlatform.IOS)) {
                val harness = harness(platform = platform)
                harness.model.onIntent(SettingsIntent.Activate("clearActivity"))
                advanceUntilIdle()
                assertEquals(0, harness.services.deviceClears, "$platform cleared before confirming")
                harness.model.onIntent(SettingsIntent.Activate("clearActivity"))
                advanceUntilIdle()
                assertEquals(1, harness.services.deviceClears, "$platform")
                assertEquals(1, harness.services.imageClears, "$platform")
                assertEquals(1, harness.services.videoClears, "$platform")
                assertEquals(SettingsCopy.CLEARED, (harness.page().notice as SettingsNotice.Plain).copy)
            }
        }

    /** Toggles every switch and confirms every action on [platform], then names the services reached. */
    private suspend fun kotlinx.coroutines.test.TestScope.everyRowActivated(platform: SettingPlatform): Set<String> {
        val harness = harness(platform = platform)
        advanceUntilIdle()
        harness.model.onIntent(SettingsIntent.ImportDraft("backup"))
        for (row in harness.page().rows) {
            when (row.value) {
                is SettingValue.Switch -> harness.model.onIntent(SettingsIntent.Toggle(row.id))
                is SettingValue.Action -> {
                    harness.model.onIntent(SettingsIntent.Activate(row.id))
                    harness.model.onIntent(SettingsIntent.Activate(row.id))
                }
                is SettingValue.Choice, is SettingValue.Text, is SettingValue.Info, is SettingValue.Link -> Unit
            }
            advanceUntilIdle()
        }
        return harness.services.calls.toSet()
    }

    private companion object {
        /** What `IosSettingsServices` in :app-ios implements. */
        val IOS_PROVIDED =
            setOf(
                "setDeviceSyncEnabled",
                "syncDeviceNow",
                "deleteDeviceSync",
                "clearImageCache",
                "clearVideoCache",
                "clearDeviceActivity",
                "exportBackup",
                "importBackup",
            )

        /**
         * Reached on iOS but correctly left idle there:
         * - cache sizes are measured on open, but no iOS row shows them;
         * - iOS reads Strict DNS from the stored setting, which the toggle already writes;
         * - iOS has no search web view; the video cache step empties its web data.
         */
        val IOS_LEFT_IDLE =
            setOf(
                "imageCacheBytes",
                "videoCacheBytes",
                "setStrictMode",
                "clearWebSearchData",
            )

        val CACHE_ROWS = listOf("clearMediaCache", "clearImageCache", "clearVideoCache")
    }
}
