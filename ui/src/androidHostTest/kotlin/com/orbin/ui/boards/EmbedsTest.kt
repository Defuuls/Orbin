package com.orbin.ui.boards

import kotlin.test.Test
import kotlin.test.assertEquals

class EmbedsTest {
    @Test
    fun schemeMatchIsCaseInsensitive() {
        assertEquals(
            "\u2066HTTPS://Example.COM/a\u2069",
            "HTTPS://Example.COM/a".isolateEmbeds().text,
        )
    }

    @Test
    fun trailingSentencePunctuationStaysOutsideTheUrl() {
        assertEquals(
            "see \u2066https://example.com/a\u2069.",
            "see https://example.com/a.".isolateEmbeds().text,
        )
        assertEquals(
            "\u2066https://example.com/a\u2069, next",
            "https://example.com/a, next".isolateEmbeds().text,
        )
        assertEquals(
            "\u2066https://example.com/a\u2069]",
            "https://example.com/a]".isolateEmbeds().text,
        )
    }

    @Test
    fun closingParenStaysWhenTheUrlIsBalanced() {
        val url = "https://en.wikipedia.org/wiki/A_(b)"
        assertEquals("\u2066$url\u2069", url.isolateEmbeds().text)
    }

    @Test
    fun extraClosingParenIsLeftOutsideTheUrl() {
        assertEquals(
            "\u2066https://example.com/a\u2069)",
            "https://example.com/a)".isolateEmbeds().text,
        )
    }

    @Test
    fun textAlreadyInsideAnIsolateIsLeftAlone() {
        val wrapped = "\u2066https://example.com/a\u2069"
        assertEquals(wrapped, wrapped.isolateEmbeds().text)
        val sentence = "ראו \u2066https://example.com/a\u2069 עוד"
        assertEquals(sentence, sentence.isolateEmbeds().text)
    }

    @Test
    fun hebrewLineIsolatesTheUrlAndTheQuoteLink() {
        assertEquals(
            "דיון \u2066>>15\u2069 \u2066https://example.com/orbin\u2069",
            "דיון >>15 https://example.com/orbin".isolateEmbeds().text,
        )
    }
}
