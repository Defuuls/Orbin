package com.orbin.ui.search

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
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
        assertEquals("\u2066>>123\u2069", ">>123".isolateLtr())
    }

    @Test
    fun hebrewAndArabicParagraphsIsolateOnlyTheEmbeddedRuns() {
        val hebrew = "תוצאה https://example.com/a >>15".withIsolatedEmbeds()
        assertTrue(hebrew.text.contains("\u2066https://example.com/a\u2069"))
        assertTrue(hebrew.text.contains("\u2066>>15\u2069"))
        assertFalse(hebrew.text.startsWith("\u2066"))
        assertTrue(hebrew.text.startsWith("תוצאה"))

        val arabic = "نتيجة https://example.com/b >>9".withIsolatedEmbeds()
        assertTrue(arabic.text.contains("\u2066https://example.com/b\u2069"))
        assertTrue(arabic.text.contains("\u2066>>9\u2069"))
        assertFalse(arabic.text.startsWith("\u2066"))
        assertTrue(arabic.text.startsWith("نتيجة"))
    }
}
