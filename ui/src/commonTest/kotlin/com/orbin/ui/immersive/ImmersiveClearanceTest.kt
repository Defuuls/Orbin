package com.orbin.ui.immersive

import com.orbin.ui.tokens.Accents
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.PaletteMode
import com.orbin.ui.tokens.contrastRatio
import com.orbin.ui.tokens.schemeFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImmersiveClearanceTest {
    @Test
    fun aTextCardClearsTheCloseControl() {
        val top = immersiveCardTopClearance(OrbinMetrics.ICON_BUTTON, OrbinMetrics.TIGHT)
        assertTrue(top > OrbinMetrics.ICON_BUTTON)
        assertEquals(OrbinMetrics.ICON_BUTTON + OrbinMetrics.TIGHT, top)
    }

    @Test
    fun theDarkSpoilerMarkStaysVisibleOnTheCover() {
        listOf(false, true).forEach { immersive ->
            val scheme = schemeFor(PaletteMode.Dark, Accents.Violet, immersive)
            assertEquals(scheme.muted, immersiveSpoilerIconTint(scheme))
            assertTrue(contrastRatio(scheme.muted, scheme.placeholder) >= 3.0, "immersive=$immersive")
        }
    }
}
