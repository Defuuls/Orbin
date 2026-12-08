package com.orbin.ui.text

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UserTextTest {
    @Test
    fun defaultUserTextUsesContentDirectionAndStartAlign() {
        val style = TextStyle().userText()
        assertEquals(TextDirection.Content, style.textDirection)
        assertEquals(TextAlign.Start, style.textAlign)
    }

    @Test
    fun userTextFollowsContentDirectionAndAlignsToStart() {
        val style =
            TextStyle(
                textDirection = TextDirection.Rtl,
                textAlign = TextAlign.End,
            ).userText()
        assertEquals(TextDirection.Content, style.textDirection)
        assertEquals(TextAlign.Start, style.textAlign)
    }

    @Test
    fun isolateLtrWrapsAUrlInTheLtrIsolates() {
        assertEquals("\u2066https://x.y\u2069", "https://x.y".isolateLtr())
    }

    @Test
    fun isolateLtrWrapsTheRun() {
        val isolated = ">>12".isolateLtr()
        assertEquals(LTR_ISOLATE, isolated.first())
        assertEquals(POP_ISOLATE, isolated.last())
        assertEquals(">>12", isolated.substring(1, isolated.lastIndex))
    }

    @Test
    fun hebrewSentenceIsolatesOnlyTheLink() {
        val text =
            buildAnnotatedString {
                append("שלום ")
                appendLtrIsolated(">>123")
            }.text
        val link = text.indexOf(">>123")
        assertTrue(link > 0)
        assertEquals('\u2066', text[link - 1])
        assertEquals('\u2069', text[link + ">>123".length])
        assertEquals(1, text.count { it == '\u2066' })
        assertEquals(1, text.count { it == '\u2069' })
        assertEquals("שלום ", text.substring(0, link - 1))
    }

    @Test
    fun annotatedBuilderIsolatesOneRunInsideTheSentence() {
        val text =
            buildAnnotatedString {
                append("ראו ")
                appendLtrIsolated("https://orbin.example/post")
                append(" ")
                appendLtrIsolated(">>12")
            }
        assertEquals(
            "ראו ${"https://orbin.example/post".isolateLtr()} ${">>12".isolateLtr()}",
            text.text,
        )
    }

    @Test
    fun hebrewParagraphIsolatesTheUrlAndTheQuoteLink() {
        val text = "תוצאה https://example.com/a >>15".isolateEmbeds()
        assertEquals("תוצאה \u2066https://example.com/a\u2069 \u2066>>15\u2069", text)
        assertEmbeds(text, "https://example.com/a", ">>15")
        assertEquals("תוצאה ", text.substring(0, "תוצאה ".length))
    }

    @Test
    fun arabicParagraphIsolatesTheUrlAndTheQuoteLink() {
        val text = "نتيجة https://example.com/b >>9".isolateEmbeds()
        assertEquals("نتيجة \u2066https://example.com/b\u2069 \u2066>>9\u2069", text)
        assertEmbeds(text, "https://example.com/b", ">>9")
        assertEquals("نتيجة ", text.substring(0, "نتيجة ".length))
    }

    @Test
    fun hebrewCrossBoardQuoteIsOneIsolate() {
        val text = "תוצאה >>15 >>>/g/123".isolateEmbeds()
        assertEquals("תוצאה \u2066>>15\u2069 \u2066>>>/g/123\u2069", text)
        assertEmbeds(text, ">>15", ">>>/g/123")
        assertEquals('\u2066', text[text.indexOf(">>>/g/123") - 1])
        assertEquals('\u2069', text[text.indexOf(">>>/g/123") + ">>>/g/123".length])
    }

    @Test
    fun arabicCrossBoardQuoteIsOneIsolate() {
        val text = "نتيجة >>9 >>>/g/123".isolateEmbeds()
        assertEquals("نتيجة \u2066>>9\u2069 \u2066>>>/g/123\u2069", text)
        assertEmbeds(text, ">>9", ">>>/g/123")
        assertEquals('\u2066', text[text.indexOf(">>>/g/123") - 1])
        assertEquals('\u2069', text[text.indexOf(">>>/g/123") + ">>>/g/123".length])
    }

    @Test
    fun hebrewSentencePeriodStaysOutsideTheUrlIsolate() {
        val text = "ראה https://example.com/a.".isolateEmbeds()
        assertEquals("ראה \u2066https://example.com/a\u2069.", text)
        assertEmbeds(text, "https://example.com/a")
        assertEquals('.', text.last())
    }

    @Test
    fun hebrewParenthesesStayOutsideTheUrlIsolate() {
        val text = "ראה (https://example.com/b) כאן".isolateEmbeds()
        assertEquals("ראה (\u2066https://example.com/b\u2069) כאן", text)
        assertEmbeds(text, "https://example.com/b")
        val close = text.indexOf('\u2069')
        assertEquals(')', text[close + 1])
    }

    @Test
    fun emptyInputStaysEmpty() {
        assertEquals("", "".isolateEmbeds())
    }

    @Test
    fun alreadyIsolatedInputIsNotWrappedAgain() {
        val url = "https://example.com/a".isolateLtr()
        val quote = ">>15".isolateLtr()
        val input = "ראה $url וגם $quote."
        val isolated = input.isolateEmbeds()
        assertEquals(input, isolated)
        assertEquals(2, isolated.count { it == '\u2066' })
        assertEquals(2, isolated.count { it == '\u2069' })
    }

    @Test
    fun schemeMatchIgnoresCase() {
        assertEquals("\u2066HTTP://example.com/a\u2069", "HTTP://example.com/a".isolateEmbeds())
        assertEquals("\u2066Https://example.com/b\u2069,", "Https://example.com/b,".isolateEmbeds())
    }

    @Test
    fun hebrewCommaStaysOutsideTheUrlIsolate() {
        val text = "ראה https://example.com/a,".isolateEmbeds()
        assertEquals("ראה \u2066https://example.com/a\u2069,", text)
        assertEmbeds(text, "https://example.com/a")
        assertEquals(',', text.last())
    }

    @Test
    fun hebrewWikipediaUrlKeepsTheBalancedParenthesis() {
        val url = "https://en.wikipedia.org/wiki/Foo_(bar)"
        val bare = "ראה $url.".isolateEmbeds()
        assertEquals("ראה \u2066$url\u2069.", bare)
        assertEmbeds(bare, url)
        assertEquals(')', bare[bare.indexOf('\u2069') - 1])
        assertEquals('.', bare.last())

        val wrapped = "ראה ($url) כאן".isolateEmbeds()
        assertEquals("ראה (\u2066$url\u2069) כאן", wrapped)
        assertEmbeds(wrapped, url)
        val close = wrapped.indexOf('\u2069')
        assertEquals(')', wrapped[close - 1])
        assertEquals(')', wrapped[close + 1])
    }
}

private fun assertEmbeds(
    text: String,
    vararg embeds: String,
) {
    var from = 0
    for (embed in embeds) {
        val at = text.indexOf(embed, from)
        assertTrue(at > 0, embed)
        assertEquals('\u2066', text[at - 1])
        assertEquals('\u2069', text[at + embed.length])
        from = at + embed.length + 1
    }
    assertEquals(embeds.size, text.count { it == '\u2066' })
    assertEquals(embeds.size, text.count { it == '\u2069' })
}

private const val LTR_ISOLATE = '\u2066'
private const val POP_ISOLATE = '\u2069'
