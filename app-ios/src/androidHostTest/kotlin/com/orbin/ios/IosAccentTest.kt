package com.orbin.ios

import com.orbin.ui.tokens.Accents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IosAccentTest {
    @Test
    fun savedColorDoesNotReplaceViolet() {
        val violet =
            Accents.Violet.fill.value
                .toLong()
                .and(0xFFFFFFFFL)
                .toInt()
        val custom = 0xFF1E88E5.toInt()
        assertEquals(violet, iosAccentArgb(redesign = true, accentName = "TEAL", customColorArgb = custom))
        assertEquals(violet, violetAccentArgb())
        assertNotEquals(violet, iosAccentArgb(redesign = false, accentName = "TEAL", customColorArgb = custom))
        assertEquals(custom, iosAccentArgb(redesign = false, accentName = "TEAL", customColorArgb = custom))
        val teal = iosAccentArgb(redesign = false, accentName = "TEAL", customColorArgb = 0)
        assertEquals(0xFF2DD4BF.toInt(), teal)
        assertNotEquals(0, teal)
    }
}
