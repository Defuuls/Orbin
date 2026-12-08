package com.orbin.presentation.settings

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.presentation.runOnMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
}
