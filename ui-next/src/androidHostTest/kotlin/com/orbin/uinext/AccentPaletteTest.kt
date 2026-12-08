package com.orbin.uinext

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.orbin.uinext.components.NextAccentTheme
import com.orbin.uinext.components.canonicalNextPalette
import com.orbin.uinext.components.materialColorScheme
import com.orbin.uinext.components.withCustomAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextAccentContrastTest {
    @Test
    fun everyStableAccentHasReadableTextAndControlsInEveryAppearance() {
        assertEquals(16, NextAccentTheme.entries.size)
        assertEquals(Color(0xFF7C3AED), canonicalNextPalette(false, false, NextAccentTheme.ORBIN).accentFill)
        assertEquals(Color(0xFF6B28D0), canonicalNextPalette(false, false, NextAccentTheme.ORBIN).accent)
        assertEquals(Color(0xFF7C3AED), canonicalNextPalette(true, false, NextAccentTheme.ORBIN).accentFill)
        assertEquals(Color(0xFFA78BFA), canonicalNextPalette(true, false, NextAccentTheme.ORBIN).accent)
        assertEquals(Color(0xFF7C3AED), canonicalNextPalette(true, true, NextAccentTheme.ORBIN).accentFill)
        NextAccentTheme.entries.forEach { accent ->
            listOf(false to false, true to false, true to true).forEach { (dark, oled) ->
                assertReadablePalette(accent, dark, oled)
            }
        }
    }

    private fun assertReadablePalette(
        accent: NextAccentTheme,
        dark: Boolean,
        oled: Boolean,
    ) {
        val palette = canonicalNextPalette(dark, oled, accent)
        listOf(palette.background, palette.raised, palette.accentContainer).forEach { ground ->
            listOf(palette.ink, palette.muted).forEach { text ->
                assertTrue("$accent/$dark/$oled text contrast", contrast(text, ground) >= 4.5f)
            }
        }
        assertTrue("$accent selected control", contrast(palette.onAccent, palette.accentFill) >= 4.5f)
        if (oled) assertEquals(Color.Black, palette.background)
        assertEquals(accent, palette.accentTheme)
        assertEquals(palette, canonicalNextPalette(dark, oled, accent.name))
    }

    @Test
    fun fillInkClearsAaForEveryPaletteAndCustomColours() {
        val appearances = listOf(false to false, true to false, true to true)
        NextAccentTheme.entries.forEach { accent ->
            appearances.forEach { (dark, amoled) ->
                val palette = canonicalNextPalette(dark, amoled, accent)
                val scheme = materialColorScheme(palette, dark, amoled)
                assertTrue(
                    "$accent/$dark/$amoled container",
                    contrast(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f,
                )
                assertTrue(
                    "$accent/$dark/$amoled on-fill",
                    contrast(palette.onAccent, palette.accentFill) >= 4.5f,
                )
                if (accent == NextAccentTheme.ORBIN) {
                    assertEquals(Color.White, scheme.onPrimaryContainer)
                    assertEquals(Color.White, palette.onAccent)
                }
            }
        }
        val samples =
            listOf(
                "lime" to Color(0xFFA3E635),
                "near-white" to Color(0xFFF7F6FC),
                "violet" to Color(0xFF7C3AED),
                "blue" to Color(0xFF2563EB),
            )
        samples.forEach { (name, picked) ->
            appearances.forEach { (dark, amoled) ->
                val palette = canonicalNextPalette(dark, amoled).withCustomAccent(picked)
                val scheme = materialColorScheme(palette, dark, amoled)
                assertTrue(
                    "$name/$dark/$amoled container",
                    contrast(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f,
                )
                assertTrue(
                    "$name/$dark/$amoled on-fill",
                    contrast(palette.onAccent, palette.accentFill) >= 4.5f,
                )
            }
        }
    }

    @Test
    fun unknownFutureAccentKeepsTheExistingOrbinDefault() {
        assertEquals(canonicalNextPalette(false, false), canonicalNextPalette(false, false, "FUTURE_THEME"))
    }

    private fun contrast(
        a: Color,
        b: Color,
    ): Float = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
}
