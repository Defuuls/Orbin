package com.orbin.uinext

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.orbin.uinext.components.NextAccentTheme
import com.orbin.uinext.tokens.ReaderAmoledColors
import com.orbin.uinext.tokens.ReaderColors
import com.orbin.uinext.tokens.ReaderDarkColors
import com.orbin.uinext.tokens.ReaderLightColors
import com.orbin.uinext.tokens.readerColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Orbin's violet accent, magenta errors and blue quote links read at AA on every surface in every theme. */
class ReaderTokenContrastTest {
    private val themes = mapOf("light" to ReaderLightColors, "dark" to ReaderDarkColors, "AMOLED" to ReaderAmoledColors)

    @Test
    fun theDefaultSplitsVioletIntoTextFillAndMark() {
        assertEquals(Color(0xFF6B28D0), ReaderLightColors.accent)
        assertEquals(Color(0xFFA78BFA), ReaderDarkColors.accent)
        assertEquals(Color(0xFFA78BFA), ReaderAmoledColors.accent)
        themes.values.forEach { colors ->
            assertEquals(Color(0xFF7C3AED), colors.accentFill)
            assertEquals(Color(0xFFFFFFFF), colors.onAccent)
            assertEquals(Color(0xFF8B5CF6), colors.accentMark)
        }
        assertEquals(Color(0xFFBE185D), ReaderLightColors.error)
        listOf(ReaderDarkColors, ReaderAmoledColors).forEach { colors ->
            assertEquals(Color(0xFFA78BFA), colors.author)
            assertEquals(Color(0xFF7DD3FC), colors.quoteLink)
            assertEquals(Color(0xFFF472B6), colors.error)
        }
        assertEquals(ReaderDarkColors, readerColors(dark = true, amoled = false, NextAccentTheme.ORBIN))
        assertEquals(ReaderLightColors, readerColors(dark = false, amoled = false, NextAccentTheme.ORBIN))
    }

    @Test
    fun accentTextMeetsAaOnSpecGrounds() {
        val textOnDark = Color(0xFFA78BFA)
        listOf(0xFF0E0B24, 0xFF16123A, 0xFF1E1850, 0xFF000000).forEach { ground ->
            assertRatio("text on ${ground.toString(16)}", textOnDark, Color(ground), AA)
        }
        val textOnLight = Color(0xFF6B28D0)
        listOf(0xFFF7F6FC, 0xFFFFFFFF).forEach { ground ->
            assertRatio("text on ${ground.toString(16)}", textOnLight, Color(ground), AA)
        }
    }

    @Test
    fun accentFillKeepsWhiteAtAaInEveryTheme() {
        themes.keys.forEach { name ->
            assertRatio("$name white on fill", Color.White, Color(0xFF7C3AED), AA)
        }
    }

    @Test
    fun accentMarkMeetsThreeToOne() {
        val mark = Color(0xFF8B5CF6)
        listOf(0xFF0E0B24, 0xFF16123A, 0xFF1E1850, 0xFF000000, 0xFFF7F6FC, 0xFFFFFFFF).forEach { ground ->
            assertRatio("mark on ${ground.toString(16)}", mark, Color(ground), MARK)
        }
    }

    @Test
    fun filledControlTextMeetsAa() {
        themes.forEach { (name, colors) ->
            assertRatio("$name onAccent on fill", colors.onAccent, colors.accentFill, AA)
            assertRatio("$name onError on error", colors.onError, colors.error, AA)
        }
    }

    @Test
    fun authorQuoteLinkAndErrorMeetAaOnBackgroundAndCards() {
        themes.forEach { (name, colors) ->
            textTokens(colors).forEach { (token, ink) ->
                assertRatio("$name $token on background", ink, colors.background, AA)
                assertRatio("$name $token on surfaceVariant", ink, colors.surfaceVariant, AA)
            }
        }
    }

    @Test
    fun quoteLinksAndErrorsStayDistinctFromTheAccentAuthorsAndText() {
        themes.forEach { (name, colors) ->
            assertNotEquals("$name quoteLink vs author", colors.author, colors.quoteLink)
            assertNotEquals("$name quoteLink vs body", colors.ink, colors.quoteLink)
            assertNotEquals("$name error vs accent", colors.accent, colors.error)
        }
    }

    private fun textTokens(colors: ReaderColors) =
        listOf("author" to colors.author, "quoteLink" to colors.quoteLink, "error" to colors.error)

    private fun assertRatio(
        what: String,
        foreground: Color,
        background: Color,
        minimum: Double,
    ) {
        val first = foreground.luminance()
        val second = background.luminance()
        val ratio = (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
        assertTrue("$what is $ratio:1", ratio >= minimum)
    }

    private companion object {
        const val AA = 4.5
        const val MARK = 3.0
    }
}
