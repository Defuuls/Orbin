package com.orbin.app

import com.orbin.ui.tokens.Accents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsHostAccentTest {
    @Test
    fun savedColorDoesNotReplaceViolet() {
        val violet =
            Accents.Violet.fill.value
                .toLong() and 0xFFFFFFFFL
        val custom = 0xFF1E88E5
        val look =
            settingsHostAccent(
                redesign = true,
                syncDynamicColor = true,
                accentName = "TEAL",
                customColorArgb = custom,
                violetArgb = violet,
            )
        assertEquals(violet, look.violetArgb)
        assertNull(look.customArgb)
        assertFalse(look.dynamicColor)
        assertEquals("ORBIN", look.accentName)
    }

    @Test
    fun theOldThemeStillUsesASavedColor() {
        val look =
            settingsHostAccent(
                redesign = false,
                syncDynamicColor = true,
                accentName = "TEAL",
                customColorArgb = 0xFF1E88E5,
                violetArgb = 0xFF7C3AED,
            )
        assertNull(look.violetArgb)
        assertEquals(0xFF1E88E5, look.customArgb)
        assertEquals("TEAL", look.accentName)
        assertFalse(look.dynamicColor)
    }
}
