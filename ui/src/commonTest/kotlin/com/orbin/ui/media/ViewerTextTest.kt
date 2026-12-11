package com.orbin.ui.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViewerTextTest {
    @Test
    fun closingIsolateSurvivesAnEllipsisInRtl() {
        val name = "תוצאה https://example.com/a/very/long/file-name.jpg"
        val shown = truncateThenIsolate(name, maxChars = 20)
        val open = shown.indexOf('\u2066')
        val ellipsis = shown.indexOf('\u2026')
        val close = shown.lastIndexOf('\u2069')
        assertTrue(open >= 0, shown)
        assertTrue(ellipsis > open, shown)
        assertTrue(close > ellipsis, shown)
        assertEquals(shown.count { it == '\u2066' }, shown.count { it == '\u2069' })
        assertTrue(shown.startsWith("תוצאה"))
    }

    @Test
    fun aShortNameIsIsolatedWithoutAnEllipsis() {
        val shown = truncateThenIsolate("ראה https://example.com/a", maxChars = 80)
        assertFalse(shown.contains('\u2026'))
        assertTrue(shown.contains("\u2066https://example.com/a\u2069"))
    }

    @Test
    fun measureThenTruncateKeepsTheEllipsisInsideTheWidth() {
        val text = "https://example.com/a/very/long/file-name.jpg"
        val fitted = maxCharsFitting(text, maxWidthPx = 16f) { sample -> sample.length.toFloat() }
        val shown = truncateThenIsolate(text, fitted)
        assertTrue(shown.contains('\u2026'))
        assertTrue(shown.indexOf('\u2026') < shown.lastIndexOf('\u2069'))
    }
}
