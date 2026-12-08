package com.orbin.ui.catalog

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogHighlightTest {
    @Test
    fun blankQueryLeavesTheTitleUnspanned() {
        val highlighted = "Example thread".highlighting("   ", MATCH)
        assertEquals("Example thread", highlighted.text)
        assertTrue(highlighted.spanStyles.isEmpty())
    }

    @Test
    fun repeatedMatchesAreEachMarked() {
        val highlighted = "example example Example".highlighting("example", MATCH)
        assertEquals(listOf(0 to 7, 8 to 15, 16 to 23), highlighted.ranges())
        assertEquals("example", highlighted.text.substring(0, 7))
        assertEquals("Example", highlighted.text.substring(16, 23))
    }

    @Test
    fun overlappingMatchesCoverEveryCharacterTheyTouch() {
        val highlighted = "aaa".highlighting("aa", MATCH)
        assertEquals(listOf(0 to 3), highlighted.ranges())
        assertEquals("aaaa", "aaaa".highlighting("aa", MATCH).text)
        assertEquals(listOf(0 to 4), "aaaa".highlighting("aa", MATCH).ranges())
    }

    @Test
    fun regexCharactersMatchLiterally() {
        val source = "aa a+ keep (a+b)* and (*+"
        val plus = source.highlighting("a+", MATCH)
        assertEquals(listOf(3 to 5, 12 to 14), plus.ranges())
        assertEquals("a+", plus.text.substring(3, 5))
        assertEquals("a+", plus.text.substring(12, 14))
        val group = source.highlighting("(a+b)*", MATCH)
        assertEquals("(a+b)*", group.slice())
        val stars = source.highlighting("(*+", MATCH)
        assertEquals("(*+", stars.slice())
        assertEquals(listOf(2 to 3), "a ( b".highlighting("(", MATCH).ranges())
        assertEquals(listOf(2 to 3), "a * b".highlighting("*", MATCH).ranges())
    }
}

private fun AnnotatedString.ranges() = spanStyles.map { it.start to it.end }

private fun AnnotatedString.slice(): String {
    val span = spanStyles.single()
    return text.substring(span.start, span.end)
}

private val MATCH = Color.Red
