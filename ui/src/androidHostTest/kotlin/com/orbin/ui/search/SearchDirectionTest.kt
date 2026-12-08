package com.orbin.ui.search

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.search.SearchContent
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h2400dp-mdpi")
class SearchDirectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun searchStringsDoNotContainABackslash() {
        val file =
            listOf(
                File("src/commonMain/composeResources/values/strings_search.xml"),
                File("ui/src/commonMain/composeResources/values/strings_search.xml"),
            ).first { it.isFile }
        val text = file.readText()
        assertFalse(text.contains('\\'), text)
    }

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

    @Test
    fun hebrewUrlLeavesATrailingPeriodOutsideTheIsolate() {
        val text = "ראו https://example.com/a. אחר כך".withIsolatedEmbeds().text
        assertPunctuationOutside(text, "https://example.com/a", ".")
    }

    @Test
    fun hebrewUrlLeavesWrappingParenthesesOutsideTheIsolate() {
        val text = "ראו (https://example.com/a) אחר כך".withIsolatedEmbeds().text
        assertPunctuationOutside(text, "https://example.com/a", ")")
        assertTrue(text.contains("(\u2066https://example.com/a\u2069)"))
    }

    @Test
    fun hebrewWikipediaUrlKeepsBalancedParentheses() {
        val url = "https://en.wikipedia.org/wiki/Foo_(bar)"
        val bare = "ראו $url אחר כך".withIsolatedEmbeds().text
        assertTrue(bare.contains("\u2066$url\u2069"))
        assertFalse(bare.contains("\u2066${url.dropLast(1)}\u2069"))

        val wrapped = "ראו ($url) אחר כך".withIsolatedEmbeds().text
        assertPunctuationOutside(wrapped, url, ")")
        assertTrue(wrapped.contains("(\u2066$url\u2069)"))
    }

    @Test
    fun latinAndArabicTitlesPinToTheColumnEdgesInRtl() {
        showRtl()
        composeRule.assertRtlTitleEdges()
    }

    @Test
    fun latinQueryStartsAtTheLeftEdge() {
        showRtl()
        composeRule.assertLatinQueryAtLeftEdge()
    }

    @Test
    fun providerAndSnippetPinToTheColumnEdgesInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    SearchScreen(state = metaResults(), onIntent = {}, modifier = Modifier.width(390.dp))
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.assertLineTouchesColumn(LATIN_PROVIDER, atLeft = true)
        composeRule.assertLineTouchesColumn(LATIN_SNIPPET, atLeft = true)
        composeRule.assertLineTouchesColumn(HEBREW_SNIPPET, atLeft = false)
    }

    @Test
    fun queryTextIsVerticallyCentered() {
        show(query = "Latin")
        composeRule.assertQueryVerticallyCentered()
    }

    @Test
    fun placeholderIsVerticallyCentered() {
        show(query = "")
        composeRule.assertPlaceholderVerticallyCentered()
    }

    private fun show(query: String) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                SearchScreen(
                    state = ScreenState.Content(SearchContent(query = query)),
                    onIntent = {},
                    modifier = Modifier.width(390.dp),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertPunctuationOutside(
        text: String,
        url: String,
        trailing: String,
    ) {
        assertTrue(text.contains("\u2066$url\u2069$trailing"), text)
        assertFalse(text.contains("\u2066$url$trailing\u2069"), text)
    }

    private fun showRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    SearchScreen(state = rtlResults(), onIntent = {}, modifier = Modifier.width(390.dp))
                }
            }
        }
        composeRule.waitForIdle()
    }
}
