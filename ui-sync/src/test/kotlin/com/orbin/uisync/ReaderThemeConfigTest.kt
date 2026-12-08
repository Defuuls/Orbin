package com.orbin.uisync

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import com.orbin.core.designsystem.theme.VioletRoles
import com.orbin.core.designsystem.theme.inkOnFill
import com.orbin.uisync.theme.ReaderThemeConfig
import com.orbin.uisync.theme.nonDynamicFallbackScheme
import com.orbin.uisync.theme.nonDynamicScheme
import org.junit.Test

class ReaderThemeConfigTest {
    @Test
    fun themeConfigRoundTripsThroughJson() {
        val original =
            ReaderThemeConfig(
                name = "Harbor",
                dynamicColor = false,
                amoled = true,
                seedArgb = 0xFF268BD2,
                quoteColorArgb = 0xFF859900,
                opBadgeArgb = 0xFFCB4B16,
                accent = "TEAL",
                customColor = true,
                titleFont = "SERIF",
                replyFont = "MONOSPACE",
            )
        val decoded = ReaderThemeConfig.fromJson(original.toJson()).getOrThrow()
        assertThat(decoded).isEqualTo(original)
    }

    @Test
    fun aThemeFromAnOlderBuildReadsWithDefaultFonts() {
        val decoded = ReaderThemeConfig.fromJson("""{"name":"Old","amoled":true,"extra":1}""").getOrThrow()
        assertThat(decoded.name).isEqualTo("Old")
        assertThat(decoded.amoled).isTrue()
        assertThat(decoded.titleFont).isEqualTo(ReaderThemeConfig.DEFAULT_FONT)
        assertThat(decoded.customColor).isFalse()
    }

    @Test
    fun violetSeedAndUnreadHighlightMirrorTheUiTokens() {
        assertThat(VioletRoles.FILL_ARGB).isEqualTo(0xFF7C3AED)
        assertThat(VioletRoles.MARK_ARGB).isEqualTo(0xFF8B5CF6)
        assertThat(VioletRoles.UNREAD_HIGHLIGHT_ARGB).isEqualTo(0x1F8B5CF6)
        assertThat(ReaderThemeConfig().seedArgb).isEqualTo(VioletRoles.FILL_ARGB)
        assertThat(VioletRoles.unreadHighlight).isEqualTo(Color(0x1F8B5CF6))
    }

    @Test
    fun nonDynamicSchemesSplitTextAndFill() {
        val light = nonDynamicFallbackScheme(dark = false)
        assertThat(light.primary).isEqualTo(Color(0xFF6B28D0))
        assertThat(light.onPrimary).isEqualTo(Color.White)
        assertThat(light.primaryContainer).isEqualTo(Color(0xFF7C3AED))
        assertThat(light.onPrimaryContainer).isEqualTo(Color.White)
        val dark = nonDynamicFallbackScheme(dark = true)
        assertThat(dark.primary).isEqualTo(Color(0xFFA78BFA))
        assertThat(dark.onPrimary).isEqualTo(Color.White)
        assertThat(dark.primaryContainer).isEqualTo(Color(0xFF7C3AED))
        assertThat(dark.onPrimaryContainer).isEqualTo(Color.White)
        val blue = Color(0xFF1565C0)
        val otherSeed = nonDynamicScheme(dark = true, seed = blue, violetRoles = false)
        assertThat(otherSeed.onPrimary).isEqualTo(Color.White)
        assertThat(otherSeed.primary).isEqualTo(blue)
        assertThat(otherSeed.primaryContainer).isEqualTo(blue)
        assertThat(otherSeed.onPrimaryContainer).isEqualTo(inkOnFill(blue))
        val lime = Color(0xFFA3E635)
        val limeScheme = nonDynamicScheme(dark = false, seed = lime, violetRoles = false)
        assertThat(limeScheme.primaryContainer).isEqualTo(lime)
        assertThat(limeScheme.onPrimaryContainer).isEqualTo(inkOnFill(lime))
        assertThat(limeScheme.primaryContainer).isNotEqualTo(Color(0xFFEADDFF))
    }

    @Test
    fun textThatIsNotAThemeFails() {
        assertThat(ReaderThemeConfig.fromJson("not a theme").isFailure).isTrue()
    }
}
