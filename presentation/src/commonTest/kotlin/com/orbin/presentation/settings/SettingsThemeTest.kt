package com.orbin.presentation.settings

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.presentation.runOnMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsThemeTest {
    @Test
    fun flagOnViewModelLeavesAccentAlone() =
        runOnMain {
            val harness =
                harness(redesign = true).also {
                    it.settings.state.value =
                        AppSettings(accentTheme = AccentTheme.ORBIN, customColorArgb = 0xFF010203)
                }
            val old =
                ThemeText.capture(
                    AppSettings(accentTheme = AccentTheme.TEAL, customColorArgb = 0xFF1E88E5, amoled = true),
                    "Night",
                    redesign = false,
                )
            harness.model.onIntent(SettingsIntent.ImportDraft(old))
            harness.model.onIntent(SettingsIntent.Activate("importTheme"))
            advanceUntilIdle()
            assertEquals(AccentTheme.ORBIN, harness.settings.state.value.accentTheme)
            assertEquals(0xFF010203, harness.settings.state.value.customColorArgb)
            assertTrue(harness.settings.state.value.amoled)
            harness.settings.state.value =
                harness.settings.state.value
                    .copy(accentTheme = AccentTheme.TEAL)
            harness.model.onIntent(SettingsIntent.ThemeName("Night"))
            harness.model.onIntent(SettingsIntent.Activate("saveTheme"))
            advanceUntilIdle()
            val saved =
                harness.settings.state.value.savedThemes
                    .single()
            assertFalse(saved.contains("TEAL"))
            assertFalse(saved.contains(0xFF1E88E5.toString()))
        }

    @Test
    fun exportKeepsAccentLinesWhileTheRedesignIsOff() {
        val settings = AppSettings(accentTheme = AccentTheme.TEAL, customColorArgb = 0xFF1E88E5, amoled = true)
        val text = ThemeText.capture(settings, "Night", redesign = false)
        assertTrue(text.contains("TEAL"))
        assertTrue(text.contains(0xFF1E88E5.toString()))
        val parsed = ThemeText.parse(text, redesign = false)
        assertEquals(AccentTheme.TEAL, parsed?.accent)
        assertEquals(0xFF1E88E5, parsed?.color)
    }

    @Test
    fun exportLeavesOutAccentAndCustomColour() {
        val settings = AppSettings(accentTheme = AccentTheme.TEAL, customColorArgb = 0xFF1E88E5, amoled = true)
        val text = ThemeText.capture(settings, "Night", redesign = true)
        assertFalse(text.contains("TEAL"))
        assertFalse(text.contains("1E88E5"))
        assertFalse(text.contains(0xFF1E88E5.toString()))
        val parsed = ThemeText.parse(text, redesign = true)
        assertEquals("Night", parsed?.name)
        assertEquals(AccentTheme.ORBIN, parsed?.accent)
        assertNull(parsed?.color)
    }

    @Test
    fun importIgnoresAccentInAnOldFile() =
        runOnMain {
            val old =
                ThemeText.capture(
                    AppSettings(accentTheme = AccentTheme.TEAL, customColorArgb = 0xFF1E88E5, amoled = true),
                    "Night",
                    redesign = false,
                )
            val parsed = ThemeText.parse(old, redesign = true)
            assertEquals("Night", parsed?.name)
            assertEquals(AccentTheme.ORBIN, parsed?.accent)
            assertNull(parsed?.color)
            val repo = MemorySettings(AppSettings(accentTheme = AccentTheme.ORBIN, customColorArgb = 0xFF010203))
            repo.applyImportedTheme(checkNotNull(parsed), redesign = true)
            advanceUntilIdle()
            assertEquals(AccentTheme.ORBIN, repo.state.value.accentTheme)
            assertEquals(0xFF010203, repo.state.value.customColorArgb)
            assertTrue(repo.state.value.amoled)
        }

    @Test
    fun storedColourSurvivesEveryActionAndAThemeImport() =
        runOnMain {
            val accent = AccentTheme.TEAL
            val custom = 0xFF1E88E5L
            listOf(SettingPlatform.ANDROID, SettingPlatform.IOS).forEach { platform ->
                val harness =
                    harness(redesign = true, platform = platform).also {
                        it.settings.state.value =
                            AppSettings(
                                accentTheme = accent,
                                customColorArgb = custom,
                                syncDynamicColor = true,
                            )
                    }
                advanceUntilIdle()
                exercise(harness)
                val stored = harness.settings.state.value
                assertEquals(accent, stored.accentTheme, platform.name)
                assertEquals(custom, stored.customColorArgb, platform.name)
                assertTrue(stored.syncDynamicColor, platform.name)
            }
        }
}

private fun oldThemeFile(): String =
    ThemeText.capture(
        AppSettings(accentTheme = AccentTheme.CYAN, customColorArgb = 0xFF112233, amoled = true),
        "Imported",
        redesign = false,
    )

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.exercise(harness: Harness) {
    harness.model.onIntent(SettingsIntent.ThemeName("Kept"))
    harness.model.onIntent(SettingsIntent.ImportDraft(oldThemeFile()))
    harness.model.onIntent(SettingsIntent.Appeared)
    advanceUntilIdle()
    for (row in harness.page().rows) {
        when (val value = row.value) {
            is SettingValue.Switch -> harness.model.onIntent(SettingsIntent.Toggle(row.id))
            is SettingValue.Choice -> {
                val index = if (value.options.size > 1) value.options.lastIndex else 0
                harness.model.onIntent(SettingsIntent.OpenChoice(row.id))
                harness.model.onIntent(SettingsIntent.Choose(row.id, index))
            }
            is SettingValue.Text -> harness.model.onIntent(SettingsIntent.EditText(row.id, "kept"))
            is SettingValue.Action ->
                if (row.id == "postFilterRules") {
                    harness.model.onIntent(SettingsIntent.OpenPostFilters)
                    harness.model.onIntent(SettingsIntent.ClosePostFilters)
                } else {
                    harness.model.onIntent(SettingsIntent.Activate(row.id))
                    harness.model.onIntent(SettingsIntent.Activate(row.id))
                }
            is SettingValue.Link -> harness.model.onIntent(SettingsIntent.OpenLink(row.id))
            is SettingValue.Info -> Unit
        }
        advanceUntilIdle()
    }
}
