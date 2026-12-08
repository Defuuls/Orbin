package com.orbin.ui.search

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchDirectionTest {
    @Test
    fun userTextFollowsItsOwnDirectionAndStartsAtTheStart() {
        val style = TextStyle.Default.userText()
        assertEquals(TextDirection.Content, style.textDirection)
        assertEquals(TextAlign.Start, style.textAlign)
    }

    @Test
    fun timesCountsAndQuoteLinksKeepAnLtrIsolate() {
        assertEquals("\u20663h\u2069", "3h".isolateLtr())
        assertEquals("\u206600:05 1970-01-01\u2069", "00:05 1970-01-01".isolateLtr())
        assertEquals("\u206612 replies\u2069", "12 replies".isolateLtr())
        val quote = "\u2066>>123\u2069"
        assertEquals(quote, quote.isolateLtr())
    }

    @Test
    fun aHebrewParagraphIsolatesOnlyItsUrl() {
        val text = "תוצאה https://example.com/a >>15".isolatingEmbeds()
        assertEquals(
            TextDirection.Content,
            text.paragraphStyles
                .first()
                .item.textDirection,
        )
        assertEquals(
            TextAlign.Start,
            text.paragraphStyles
                .first()
                .item.textAlign,
        )
        assertTrue(text.text.contains("\u2066https://example.com/a\u2069"))
        assertTrue(text.text.contains("\u2066>>15\u2069"))
        assertFalse(text.text.startsWith("\u2066"))
    }
}
