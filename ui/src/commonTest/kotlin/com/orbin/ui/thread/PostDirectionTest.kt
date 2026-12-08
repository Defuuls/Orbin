package com.orbin.ui.thread

import androidx.compose.ui.text.style.TextDirection
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import kotlin.test.Test
import kotlin.test.assertEquals

class PostDirectionTest {
    @Test
    fun cyrillicBeforeArabicIsLeftToRight() {
        assertEquals(TextDirection.Ltr, postParagraphDirection(post("Привет مرحبا")))
    }

    @Test
    fun greekIsLeftToRight() {
        assertEquals(TextDirection.Ltr, postParagraphDirection(post("Ελλάδα")))
    }

    @Test
    fun cjkIsLeftToRight() {
        assertEquals(TextDirection.Ltr, postParagraphDirection(post("漢字")))
    }

    @Test
    fun syriacIsRightToLeft() {
        assertEquals(TextDirection.Rtl, postParagraphDirection(post("ܫܠܡܐ")))
    }

    @Test
    fun thaanaIsRightToLeft() {
        assertEquals(TextDirection.Rtl, postParagraphDirection(post("ދިވެހި")))
    }

    @Test
    fun hebrewArabicAndNkoAreRightToLeft() {
        assertEquals(TextDirection.Rtl, postParagraphDirection(post("שלום")))
        assertEquals(TextDirection.Rtl, postParagraphDirection(post("مرحبا")))
        assertEquals(TextDirection.Rtl, postParagraphDirection(post("\u07CA")))
    }

    @Test
    fun aQuoteRefAndDigitsDoNotSetTheDirection() {
        val quote = ThreadRun.Quote(postId = 1, label = ">>1", reachable = true)
        assertEquals(TextDirection.Ltr, postParagraphDirection(post(quote)))
        assertEquals(
            TextDirection.Rtl,
            postParagraphDirection(post(quote, ThreadRun.Break, ThreadRun.Words("שלום", ThreadStyle.Plain))),
        )
        assertEquals(
            TextDirection.Ltr,
            postParagraphDirection(post(quote, ThreadRun.Break, ThreadRun.Words("hello", ThreadStyle.Plain))),
        )
    }

    private fun post(text: String): ThreadPost = post(ThreadRun.Words(text, ThreadStyle.Plain))

    private fun post(vararg runs: ThreadRun): ThreadPost =
        ThreadPost(
            id = 1,
            opening = true,
            author = "a",
            time = "",
            depth = 0,
            originalPoster = false,
            fresh = false,
            collapsed = false,
            hiddenChildren = 0,
            body = runs.toList(),
            plain = "",
            media = emptyList(),
            actions = emptyList(),
        )
}
