package com.orbin.ui.search

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.search.SavedQuery
import com.orbin.presentation.search.SearchContent
import com.orbin.presentation.search.SearchHit
import com.orbin.presentation.search.SearchResultsPhase
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Results and no-matches, in each theme and at the largest font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h2400dp-mdpi")
class SearchScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun resultsDark() = capture("results_dark", AppearancePreference.Dark, 1f, results())

    @Test
    fun resultsDarkRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    SearchScreen(state = rtlResults(), onIntent = {}, modifier = Modifier.width(390.dp))
                }
            }
        }
        composeRule.waitForIdle()
        assertContentDirection("> example greentext stays at the start")
        assertContentDirection("نتيجة بحث عربية")
        assertContentDirection("תוצאה")
        val hebrew = layout("תוצאה").layoutInput.text.text
        assertTrue(hebrew.contains("\u2066https://example.com/a\u2069"))
        assertTrue(hebrew.contains("\u2066>>15\u2069"))
        assertFalse(hebrew.startsWith("\u2066"))
        assertTrue(hebrew.contains("תוצאה"))
        assertIsolatedTime("3h")
        assertIsolatedTime("00:05")
        composeRule.assertRtlTitleEdges()
        composeRule.assertLatinQueryAtLeftEdge()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/search_results_dark_rtl.png")
    }

    @Test fun resultsAmoled() = capture("results_amoled", AppearancePreference.Amoled, 1f, results())

    @Test fun resultsLight() = capture("results_light", AppearancePreference.Light, 1f, results())

    @Test fun resultsDarkLarge() = capture("results_dark_large", AppearancePreference.Dark, LARGE_FONT, results())

    @Test fun metaDark() = capture("meta_dark", AppearancePreference.Dark, 1f, metaResults())

    @Test
    fun metaDarkRtl() {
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
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/search_meta_dark_rtl.png")
    }

    @Test fun metaDarkLarge() = capture("meta_dark_large", AppearancePreference.Dark, LARGE_FONT, metaResults())

    @Test fun fieldEmptyDark() =
        capture("field_empty_dark", AppearancePreference.Dark, 1f, ScreenState.Content(SearchContent()))

    @Test fun resultsAmoledLarge() = capture("results_amoled_large", AppearancePreference.Amoled, LARGE_FONT, results())

    @Test fun resultsLightLarge() = capture("results_light_large", AppearancePreference.Light, LARGE_FONT, results())

    @Test fun noMatchesDark() = capture("nomatch_dark", AppearancePreference.Dark, 1f, noMatches())

    @Test fun noMatchesAmoled() = capture("nomatch_amoled", AppearancePreference.Amoled, 1f, noMatches())

    @Test fun noMatchesLight() = capture("nomatch_light", AppearancePreference.Light, 1f, noMatches())

    @Test fun noMatchesDarkLarge() = capture("nomatch_dark_large", AppearancePreference.Dark, LARGE_FONT, noMatches())

    @Test fun noMatchesAmoledLarge() =
        capture(
            "nomatch_amoled_large",
            AppearancePreference.Amoled,
            LARGE_FONT,
            noMatches(),
        )

    @Test fun noMatchesLightLarge() =
        capture(
            "nomatch_light_large",
            AppearancePreference.Light,
            LARGE_FONT,
            noMatches(),
        )

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        state: ScreenState<SearchContent>,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    SearchScreen(state = state, onIntent = {}, modifier = Modifier.width(390.dp))
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/search_$name.png")
    }

    private fun assertContentDirection(sample: String) {
        val style = layout(sample).layoutInput.style
        assertEquals(TextDirection.Content, style.textDirection)
        assertEquals(TextAlign.Start, style.textAlign)
    }

    private fun assertIsolatedTime(time: String) {
        assertTrue(
            layout(time)
                .layoutInput.text.text
                .contains("\u2066$time\u2069"),
        )
    }

    private fun layout(sample: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(sample, substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private const val LARGE_FONT = 2f

internal fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertRtlTitleEdges() {
    assertLineTouchesColumn("Latin", atLeft = true)
    assertLineTouchesColumn("نتيجة بحث عربية", atLeft = false)
    assertLineTouchesColumn("תוצאה", atLeft = false)
}

internal fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertLineTouchesColumn(
    sample: String,
    atLeft: Boolean,
) {
    val column = columnOf(sample)
    val node =
        onNode(
            hasText(sample, substring = true) and hasAnyAncestor(hasTestTag(SearchTags.TEXT)),
            useUnmergedTree = true,
        )
    val bounds = node.getUnclippedBoundsInRoot()
    val textLayout = textLayout(node)
    val line =
        bounds.left +
            with(density) {
                if (atLeft) textLayout.getLineLeft(0).toDp() else textLayout.getLineRight(0).toDp()
            }
    val edge = if (atLeft) column.left else column.right
    val delta = kotlin.math.abs(line.value - edge.value)
    assertTrue(delta <= 1f, "$sample line=$line column=$edge delta=$delta")
}

private fun textLayout(node: androidx.compose.ui.test.SemanticsNodeInteraction): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.single()
}

internal fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertLatinQueryAtLeftEdge() {
    val field = onNodeWithTag(SearchTags.FIELD).getUnclippedBoundsInRoot()
    val layouts = mutableListOf<TextLayoutResult>()
    onNodeWithTag(SearchTags.FIELD).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    val textLayout = layouts.single()
    assertTrue(textLayout.getLineLeft(0) <= 1f, "query started at ${textLayout.getLineLeft(0)}")
    val layoutWidth = with(density) { textLayout.size.width.toDp() }
    val fieldWidth = field.right - field.left
    assertTrue(
        kotlin.math.abs(layoutWidth.value - fieldWidth.value) <= 2f,
        "query width $layoutWidth, field $fieldWidth",
    )
}

internal fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertQueryVerticallyCentered() {
    assertTextInkCentered(SearchTags.FIELD)
}

internal fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertPlaceholderVerticallyCentered() {
    val placeholder = onNodeWithText("Search followed boards", useUnmergedTree = true)
    val layouts = mutableListOf<TextLayoutResult>()
    placeholder.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    assertInkCentered(
        onNodeWithTag(SearchTags.FIELD).captureToImage().toPixelMap(),
        layouts
            .single()
            .layoutInput.style.color,
    )
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertTextInkCentered(tag: String) {
    val node = onNodeWithTag(tag)
    val layouts = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    assertInkCentered(
        node.captureToImage().toPixelMap(),
        layouts
            .single()
            .layoutInput.style.color,
    )
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertInkCentered(
    image: androidx.compose.ui.graphics.PixelMap,
    ink: Color,
) {
    val rows = image.inkRows(ink)
    assertTrue(rows != null, "text ink was not drawn")
    val textCenter = (rows.first + rows.last) / 2f
    val fieldCenter = (image.height - 1) / 2f
    val delta = with(density) { kotlin.math.abs(textCenter - fieldCenter).toDp() }
    assertTrue(delta.value <= 1f, "textCenter=$textCenter fieldCenter=$fieldCenter delta=${delta.value}")
}

private fun androidx.compose.ui.graphics.PixelMap.inkRows(ink: Color): IntRange? {
    var top = height
    var bottom = -1
    for (y in 0 until height) {
        if (rowHasInk(y, ink)) {
            if (y < top) top = y
            bottom = y
        }
    }
    return if (top <= bottom) top..bottom else null
}

private fun androidx.compose.ui.graphics.PixelMap.rowHasInk(
    y: Int,
    ink: Color,
): Boolean {
    for (x in 0 until width) {
        if (this[x, y].near(ink)) return true
    }
    return false
}

private fun Color.near(ink: Color): Boolean {
    val dr = red - ink.red
    val dg = green - ink.green
    val db = blue - ink.blue
    return dr * dr + dg * dg + db * db < 0.08f
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.columnOf(sample: String) =
    onNode(
        hasTestTag(SearchTags.TEXT) and hasAnyDescendant(hasText(sample, substring = true)),
        useUnmergedTree = true,
    ).getUnclippedBoundsInRoot()

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.boundsOf(sample: String) =
    onNodeWithText(sample, substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()

private fun results(): ScreenState<SearchContent> {
    val rows =
        listOf(
            hit("g", "3h", "Example search result for the query", 64, 12),
            hit(
                "wsg",
                "6h",
                "Another example result with a longer title that wraps",
                120,
                30,
                fresh = 4,
                covered = false,
                video = false,
            ),
            hit(
                "a",
                "9h",
                "Spoiler result: no thumbnail is requested",
                21,
                3,
                fresh = null,
                covered = true,
                video = false,
            ),
            hit("v", "1d", "Example result four", 9, 2, fresh = null, covered = false, video = true),
        )
    return ScreenState.Content(
        SearchContent(
            query = "example",
            matches = rows,
            rows = rows,
            phase = SearchResultsPhase.HITS,
            saved =
                listOf(
                    SavedQuery(1, "example saved search"),
                    SavedQuery(2, "another saved search"),
                ),
        ),
    )
}

internal fun rtlResults(): ScreenState<SearchContent> {
    val rows =
        listOf(
            hit("x", "1h", "Latin", 2, 1),
            hit("g", "3h", "> example greentext stays at the start", 12, 2),
            hit("a", "9h", "نتيجة بحث عربية", 4, 1),
            hit("b", "00:05", "תוצאה https://example.com/a >>15", 1, 1),
        )
    return ScreenState.Content(
        SearchContent(
            query = "example",
            matches = rows,
            rows = rows,
            phase = SearchResultsPhase.HITS,
            saved = listOf(SavedQuery(1, "example"), SavedQuery(2, "بحث")),
        ),
    )
}

internal const val LATIN_PROVIDER = "Latin provider"
internal const val LATIN_SNIPPET = "Latin snippet stays on the line"
internal const val HEBREW_SNIPPET = "קטע בעברית"

internal fun metaResults(): ScreenState<SearchContent> {
    val rows =
        listOf(
            SearchHit(
                id = "provider",
                providerId = "fourchan",
                providerLabel = LATIN_PROVIDER,
                board = "g",
                thread = 1,
                post = 1,
                title = "Provider row",
                snippet = "",
                thumbnailUrl = null,
                time = "",
                replies = 2,
                files = 1,
            ),
            SearchHit(
                id = "latin-snippet",
                providerId = "fourchan",
                providerLabel = "4chan",
                board = "wsg",
                thread = 2,
                post = 1,
                title = "Snippet row",
                snippet = LATIN_SNIPPET,
                thumbnailUrl = null,
                time = "3h",
                replies = null,
                files = null,
            ),
            SearchHit(
                id = "hebrew-snippet",
                providerId = "fourchan",
                providerLabel = "4chan",
                board = "a",
                thread = 3,
                post = 1,
                title = "שורה",
                snippet = HEBREW_SNIPPET,
                thumbnailUrl = null,
                time = "9h",
                replies = null,
                files = null,
            ),
        )
    return ScreenState.Content(
        SearchContent(query = "example", matches = rows, rows = rows, phase = SearchResultsPhase.HITS),
    )
}

private fun noMatches() =
    ScreenState.Content(
        SearchContent(query = "example", phase = SearchResultsPhase.NO_MATCHES),
    )

private fun hit(
    board: String,
    time: String,
    title: String,
    replies: Int,
    files: Int,
    fresh: Int? = null,
    covered: Boolean = false,
    video: Boolean = false,
) = SearchHit(
    id = "$board/$title",
    providerId = "fourchan",
    providerLabel = "4chan",
    board = board,
    thread = 1,
    post = 1,
    title = title,
    snippet = "",
    thumbnailUrl = if (covered) null else "https://example.test/$board.jpg",
    time = time,
    replies = replies,
    files = files,
    freshCount = fresh,
    covered = covered,
    video = video,
)
