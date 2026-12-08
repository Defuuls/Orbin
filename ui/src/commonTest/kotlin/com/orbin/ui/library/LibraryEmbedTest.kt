package com.orbin.ui.library

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryEmbedTest {
    @Test
    fun aBalancedParentheticalStaysInsideAndTheTrailingStopStaysOutside() {
        assertEquals(
            "See \u2066https://example.com/Foo_(bar)\u2069.",
            userParagraph("See https://example.com/Foo_(bar).").text,
        )
    }

    @Test
    fun trailingPunctuationStaysOutsideTheIsolate() {
        val trailing = ".,;:!?]}" + '"' + "'"
        trailing.forEach { mark ->
            assertEquals(
                "\u2066https://example.com/a\u2069$mark",
                userParagraph("https://example.com/a$mark").text,
                "mark $mark",
            )
        }
    }

    @Test
    fun boardQuotesStayIsolated() {
        assertEquals(
            "\u2066>>>/g/123\u2069",
            userParagraph(">>>/g/123").text,
        )
        assertEquals(
            "\u2066>>42\u2069.",
            userParagraph(">>42.").text,
        )
    }
}
