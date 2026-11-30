package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.PlaybackScope
import com.orbin.uinext.screens.SettingKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NativeSettingsTest {
    private fun ids(sections: List<NativeSettingSection>) = sections.flatMap { section -> section.rows.map { it.id } }

    @Test
    fun nativeTabShowsEverySharedSettingExceptTheDeferredOnes() =
        runTest {
            val native = NativeSettings(ReaderSettings(FakeSettings(), FakeHistory(), backgroundScope)) {}
            val shown = ids(native.sections(AppSettings.Default)).toSet()
            val appDefaults = PlaybackScope()
            val rows =
                settingsGroups(AppSettings.Default, false, false).flatMap { it.second } +
                    playbackRows(AppSettings.Default, listOf(appDefaults to "App defaults"), appDefaults)
            val full = rows.filterNot { it.kind == SettingKind.TEXT }.map { it.id }.toSet()
            assertEquals(full - NATIVE_SETTINGS_DEFERRED_IDS, shown)
            listOf(
                SettingIds.APP_LOCK,
                SettingIds.SCREEN_PRIVACY,
                SettingIds.THEME,
                SettingIds.AMOLED,
                "accentTheme",
                "autoplay",
                "startMuted",
                SettingIds.SAVE_BROWSING_HISTORY,
                SettingIds.CLEAR_ACTIVITY,
            ).forEach { assertTrue(it in shown, "$it should be reachable from the native Settings tab") }
            assertFalse("usePlatformNativeUi" in shown)
        }

    @Test
    fun togglesAndChoicesWriteThroughTheSharedRepository() =
        runTest {
            val repository = FakeSettings()
            val lock = mutableListOf<Boolean>()
            val native = NativeSettings(ReaderSettings(repository, FakeHistory(), backgroundScope)) { lock += it }
            runCurrent()
            assertTrue(native.activate(SettingIds.AMOLED, repository.settings.value))
            assertTrue(native.activate(SettingIds.SCREEN_PRIVACY, repository.settings.value))
            assertTrue(native.select(SettingIds.THEME, AppThemeMode.DARK.ordinal, repository.settings.value))
            assertTrue(native.activate(SettingIds.APP_LOCK, repository.settings.value))
            runCurrent()
            assertTrue(repository.settings.value.amoled)
            assertTrue(repository.settings.value.screenPrivacyEnabled)
            assertEquals(AppThemeMode.DARK, repository.settings.value.themeMode)
            assertEquals(listOf(true), lock)
            assertFalse(native.activate(SettingIds.EXPORT_BACKUP, repository.settings.value))
        }

    @Test
    fun clearingActivityTakesTwoTaps() =
        runTest {
            val cleared = mutableListOf<String>()
            val native =
                NativeSettings(
                    ReaderSettings(
                        FakeSettings(),
                        FakeHistory(),
                        backgroundScope,
                        clearBrowserData = { cleared += "browser" },
                    ),
                ) {}
            native.activate(SettingIds.CLEAR_ACTIVITY, AppSettings.Default)
            runCurrent()
            assertTrue(native.clearArmed)
            assertTrue(cleared.isEmpty())
            native.activate(SettingIds.CLEAR_ACTIVITY, AppSettings.Default)
            runCurrent()
            assertFalse(native.clearArmed)
            assertEquals(listOf("browser"), cleared)
        }
}
