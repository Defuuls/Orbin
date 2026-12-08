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
