package com.orbin.ui.onboarding

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.orbin.ui.text.userText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FirstRunTextTest {
    @Test
    fun hebrewKeepsContentDirectionAndIsolatesTheLink() {
        val text = isolateEmbeddedLtr("ראו >>12 וגם https://orbin.example/g").text
        val link = text.indexOf(">>12")
        val url = text.indexOf("https://orbin.example/g")
        assertTrue(text.any { it in '\u0590'..'\u05FF' })
        assertEquals('\u2066', text[link - 1])
        assertEquals('\u2069', text[link + ">>12".length])
        assertEquals('\u2066', text[url - 1])
        assertEquals('\u2069', text[url + "https://orbin.example/g".length])
        val style = TextStyle().userText()
        assertEquals(TextDirection.Content, style.textDirection)
        assertEquals(TextAlign.Start, style.textAlign)
    }

    @Test
    fun arabicCountStaysInAnLtrIsolate() {
        val text = isolateEmbeddedLtr("متابعة 3").text
        assertTrue(text.any { it in '\u0600'..'\u06FF' })
        val count = text.indexOf("3")
        assertEquals('\u2066', text[count - 1])
        assertEquals('\u2069', text[count + 1])
    }

    @Test
    fun hebrewKeepsTrailingPunctuationOutsideTheIsolate() {
        val url = "https://orbin.example/g"
        val text = isolateEmbeddedLtr("ראו $url.").text
        val at = text.indexOf(url)
        assertTrue(text.any { it in '\u0590'..'\u05FF' })
        assertEquals('\u2066', text[at - 1])
        assertEquals('\u2069', text[at + url.length])
        assertEquals('.', text[at + url.length + 1])
        val link = isolateEmbeddedLtr("ראו >>12,").text
        val mark = link.indexOf(">>12")
        assertEquals('\u2069', link[mark + ">>12".length])
        assertEquals(',', link[mark + ">>12".length + 1])
    }

    @Test
    fun hebrewDoesNotIsolateADigitInsideAWord() {
        val text = isolateEmbeddedLtr("שלום3").text
        assertTrue(text.any { it in '\u0590'..'\u05FF' })
        assertFalse(text.contains('\u2066'))
        assertEquals("שלום3", text)
    }
}
