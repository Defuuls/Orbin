package com.orbin.feature.settings

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import org.junit.Test

class ThemeSharingTest {
    private val look =
        AppSettings(
            amoled = true,
            syncDynamicColor = false,
            accentTheme = AccentTheme.TEAL,
            customColorArgb = 0xFF1E88E5,
            readerFonts = ReaderFonts(titles = ReaderFont.SERIF, replies = ReaderFont.MONOSPACE),
        )

    @Test
    fun aSharedThemeImportsAsTheSameLook() {
        val shared = ThemeSharing.current(look, "Harbor").toJson()
        val imported = checkNotNull(ThemeSharing.parse(shared))
        val applied = ThemeSharing.applied(imported)
        assertThat(imported.name).isEqualTo("Harbor")
        assertThat(applied.amoled).isTrue()
        assertThat(applied.dynamicColor).isFalse()
        assertThat(applied.accent).isEqualTo(AccentTheme.TEAL)
        assertThat(applied.customColorArgb).isEqualTo(0xFF1E88E5)
        assertThat(applied.fonts).isEqualTo(look.readerFonts)
    }

    @Test
    fun withoutAPickedColorTheAccentThemeIsKept() {
        val applied = ThemeSharing.applied(ThemeSharing.current(AppSettings(), " "))
        assertThat(applied.customColorArgb).isNull()
        assertThat(applied.accent).isEqualTo(AccentTheme.ORBIN)
        assertThat(ThemeSharing.current(AppSettings(), " ").name).isEqualTo("My theme")
    }

    @Test
    fun pastedTextThatIsNotAThemeIsRefused() {
        assertThat(ThemeSharing.parse("")).isNull()
        assertThat(ThemeSharing.parse("hello")).isNull()
        assertThat(ThemeSharing.parse("{broken")).isNull()
    }

    @Test
    fun unknownFontsAndAccentsFromANewerBuildReadAsDefaults() {
        val theme = checkNotNull(ThemeSharing.parse("""{"accent":"PLAID","titleFont":"COMIC"}"""))
        val applied = ThemeSharing.applied(theme)
        assertThat(applied.accent).isEqualTo(AccentTheme.ORBIN)
        assertThat(applied.fonts.titles).isEqualTo(ReaderFont.DEFAULT)
    }

    @Test
    fun savingANameAgainReplacesItAndTheListStaysBounded() {
        val first = ThemeSharing.current(look, "One")
        var saved = ThemeSharing.withSaved(emptyList(), first)
        saved = ThemeSharing.withSaved(saved, ThemeSharing.current(AppSettings(), "One"))
        assertThat(ThemeSharing.saved(saved).map { it.name }).containsExactly("One")
        assertThat(ThemeSharing.saved(saved).single().amoled).isFalse()
        repeat(ThemeSharing.MAX_SAVED_THEMES + 5) { saved = ThemeSharing.withSaved(saved, first.copy(name = "T$it")) }
        assertThat(saved).hasSize(ThemeSharing.MAX_SAVED_THEMES)
    }

    @Test
    fun aColorShowsAsItsHexCode() {
        assertThat(hexColor(0xFF2E7D32)).isEqualTo("#2E7D32")
        assertThat(hexColor(0xFF00000A)).isEqualTo("#00000A")
    }
}
