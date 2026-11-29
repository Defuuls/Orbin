package com.orbin.uisync

import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.theme.SyncThemeConfig
import org.junit.Test

class SyncThemeConfigTest {
    @Test
    fun themeConfigRoundTripsThroughJson() {
        val original =
            SyncThemeConfig(
                name = "Solarized Sync",
                dynamicColor = false,
                amoled = true,
                seedArgb = 0xFF268BD2,
                quoteColorArgb = 0xFF859900,
                opBadgeArgb = 0xFFCB4B16,
            )
        val decoded = SyncThemeConfig.fromJson(original.toJson()).getOrThrow()
        assertThat(decoded).isEqualTo(original)
    }
}
