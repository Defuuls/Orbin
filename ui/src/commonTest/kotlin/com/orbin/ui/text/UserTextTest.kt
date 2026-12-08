package com.orbin.ui.text

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class UserTextTest {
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
    fun isolateLtrWrapsTheRun() {
        val isolated = ">>12".isolateLtr()
        assertEquals(LTR_ISOLATE, isolated.first())
        assertEquals(POP_ISOLATE, isolated.last())
        assertEquals(">>12", isolated.substring(1, isolated.lastIndex))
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
}

private const val LTR_ISOLATE = '\u2066'
private const val POP_ISOLATE = '\u2069'
