package com.orbin.uinext

import androidx.compose.ui.graphics.Color
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.designsystem.theme.OrbinFlatColors
import com.orbin.uinext.tokens.ReaderAmoledColors
import com.orbin.uinext.tokens.ReaderColors
import com.orbin.uinext.tokens.ReaderDarkColors
import com.orbin.uinext.tokens.ReaderLightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shared flat tokens hold the approved values, pass contrast, and back the reader colors. */
class OrbinDesignTokensTest {
    private val themes =
        mapOf(
            "light" to OrbinDesignTokens.Light,
            "dark" to OrbinDesignTokens.Dark,
            "amoled" to OrbinDesignTokens.Amoled,
        )

    @Test
    fun lockedMockupValues() {
        assertEquals(0xFF0A1628, OrbinDesignTokens.Dark.background)
        assertEquals(0xFFFF7A1A, OrbinDesignTokens.Dark.accentFill)
        assertEquals(0xFF0A1628, OrbinDesignTokens.Dark.onAccent)
        assertEquals(0xFFF3EBDD, OrbinDesignTokens.Light.background)
        assertEquals(0xFFFBF6EC, OrbinDesignTokens.Light.card)
        assertEquals(0xFF0B1F3F, OrbinDesignTokens.Light.text)
        assertEquals(0xFFB13A08, OrbinDesignTokens.Light.accentFill)
        assertEquals(0xFFFFFFFF, OrbinDesignTokens.Light.onAccent)
        assertEquals(0xFF000000, OrbinDesignTokens.Amoled.background)
    }

    @Test
    fun everyColorIsOpaqueSoNothingIsTranslucent() {
        themes.forEach { (name, colors) ->
            colors.all().forEach { (role, argb) ->
                assertEquals("$name $role must be opaque", 0xFF, (argb shr 24) and 0xFF)
            }
        }
    }

    @Test
    fun primaryTextMeetsSevenToOneOnEverySurface() {
        themes.forEach { (name, c) ->
            listOf(c.background, c.card, c.raised).forEach { ground ->
                assertRatio("$name text", c.text, ground, OrbinDesignTokens.MIN_PRIMARY_CONTRAST)
            }
        }
    }

    @Test
    fun meaningfulColorsMeetAaOnEverySurface() {
        themes.forEach { (name, c) ->
            val inks =
                mapOf(
                    "accent" to c.accent,
                    "secondary" to c.textSecondary,
                    "link" to c.link,
                    "quote" to c.quote,
                    "op" to c.opBadge,
                    "error" to c.error,
                )
            inks.forEach { (role, ink) ->
                listOf(c.background, c.card, c.raised).forEach { ground ->
                    assertRatio("$name $role", ink, ground, OrbinDesignTokens.MIN_TEXT_CONTRAST)
                }
            }
            assertRatio("$name onAccent", c.onAccent, c.accentFill, OrbinDesignTokens.MIN_TEXT_CONTRAST)
            assertRatio("$name onError", c.onError, c.error, OrbinDesignTokens.MIN_TEXT_CONTRAST)
        }
    }

    @Test
    fun knownFailuresStayOutOfThePalette() {
        // White on the dark orange fill and navy on the light burnt orange both fail AA.
        assertTrue(OrbinDesignTokens.contrast(0xFFFFFFFF, 0xFFFF7A1A) < OrbinDesignTokens.MIN_TEXT_CONTRAST)
        assertTrue(OrbinDesignTokens.contrast(0xFF0B1F3F, 0xFFB13A08) < OrbinDesignTokens.MIN_TEXT_CONTRAST)
        // Bright orange is a fill only in the light theme, never text.
        assertTrue(OrbinDesignTokens.contrast(0xFFFF7A1A, 0xFFF3EBDD) < OrbinDesignTokens.MIN_TEXT_CONTRAST)
    }

    @Test
    fun readerColorsAreDrawnFromTheFlatTokens() {
        assertMatches(ReaderLightColors, OrbinDesignTokens.Light)
        assertMatches(ReaderDarkColors, OrbinDesignTokens.Dark)
        assertMatches(ReaderAmoledColors, OrbinDesignTokens.Amoled)
    }

    private fun assertMatches(
        reader: ReaderColors,
        flat: OrbinFlatColors,
    ) {
        assertEquals(Color(flat.background), reader.background)
        assertEquals(Color(flat.card), reader.surfaceVariant)
        assertEquals(Color(flat.text), reader.ink)
        assertEquals(Color(flat.textSecondary), reader.inkMuted)
        assertEquals(Color(flat.divider), reader.hairline)
        assertEquals(Color(flat.accent), reader.accent)
        assertEquals(Color(flat.onAccent), reader.onAccent)
        assertEquals(Color(flat.quote), reader.quote)
        assertEquals(Color(flat.link), reader.quoteLink)
        assertEquals(Color(flat.error), reader.error)
        assertEquals(Color(flat.onError), reader.onError)
    }

    private fun OrbinFlatColors.all(): Map<String, Long> =
        mapOf(
            "background" to background,
            "card" to card,
            "raised" to raised,
            "divider" to divider,
            "text" to text,
            "textSecondary" to textSecondary,
            "disabled" to disabled,
            "accent" to accent,
            "accentFill" to accentFill,
            "onAccent" to onAccent,
            "link" to link,
            "quote" to quote,
            "opBadge" to opBadge,
            "error" to error,
            "onError" to onError,
            "mediaBackdrop" to mediaBackdrop,
        )

    private fun assertRatio(
        label: String,
        fg: Long,
        bg: Long,
        min: Double,
    ) {
        val ratio = OrbinDesignTokens.contrast(fg, bg)
        assertTrue("$label ${"%.2f".format(ratio)} < $min", ratio >= min)
    }
}
