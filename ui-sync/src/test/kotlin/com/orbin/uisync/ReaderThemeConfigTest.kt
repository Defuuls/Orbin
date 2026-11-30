package com.orbin.uisync

import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.theme.ReaderThemeConfig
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
    fun textThatIsNotAThemeFails() {
        assertThat(ReaderThemeConfig.fromJson("not a theme").isFailure).isTrue()
    }
}
