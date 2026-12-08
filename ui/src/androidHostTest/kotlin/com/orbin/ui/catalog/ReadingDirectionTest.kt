package com.orbin.ui.catalog

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.boards.BoardRow
import com.orbin.presentation.boards.BoardSection
import com.orbin.presentation.boards.BoardSectionKind
import com.orbin.presentation.boards.BoardsData
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.boards.BoardTags
import com.orbin.ui.boards.BoardsContent
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class ReadingDirectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun catalogContentUsesContentDirectionAndIsolatesTimesAndLinks() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(rtlCatalog(searching = false, query = "")),
                        onIntent = {},
                    )
                }
            }
        }
        assertUserText("Example thread")
        assertUserText("موضوع")
        val hebrew = layout("דיון")
        assertEquals(TextDirection.Content, hebrew.layoutInput.style.textDirection)
        assertEquals(TextAlign.Start, hebrew.layoutInput.style.textAlign)
        assertNotEquals(TextDirection.Ltr, hebrew.layoutInput.style.textDirection)
        val hebrewText = hebrew.layoutInput.text.text
        assertTrue(hebrewText.contains("\u2066>>15\u2069"), hebrewText)
        assertTrue(hebrewText.contains("\u2066https://example.com/orbin\u2069"), hebrewText)
        assertTrue(!hebrewText.startsWith("\u2066"), hebrewText)
        assertEquals("\u2066$FIXTURE_STAMP\u2069", layout("8 Dec 2026").layoutInput.text.text)
        val replies = layout("12").layoutInput.text.text
        assertTrue(replies.startsWith("\u2066") && replies.endsWith("\u2069"), replies)
        assertNotEquals(TextDirection.Content, layout("Recent").layoutInput.style.textDirection)
        assertEdge("Example thread", CatalogTags.row(1), start = true)
        assertEdge("موضوع", CatalogTags.row(2), start = false)
    }

    @Test
    fun latinSearchQueryFillsTheFieldInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(rtlCatalog(searching = true, query = "Zebra")),
                        onIntent = {},
                    )
                }
            }
        }
        assertUserText("Zebra")
        val field =
            composeRule.onNodeWithTag(CatalogTags.QUERY, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val query = composeRule.onNodeWithText("Zebra", substring = true, useUnmergedTree = true)
        val queryBounds = query.getUnclippedBoundsInRoot()
        val glyphLeft =
            queryBounds.left +
                with(composeRule.density) { layout("Zebra").getBoundingBox(0).left.toDp() }
        assertEquals(field.left.value, glyphLeft.value, 0.5f)
        assertVerticallyCentered(CatalogTags.QUERY, CatalogTags.FIELD)
    }

    @Test
    fun searchInputUsesContentDirection() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(rtlCatalog(searching = true, query = "חיפוש")),
                        onIntent = {},
                    )
                }
            }
        }
        assertUserText("חיפוש")
    }

    @Test
    fun searchPlaceholderKeepsTheLayoutDirection() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(rtlCatalog(searching = true, query = "")),
                        onIntent = {},
                    )
                }
            }
        }
        assertNotEquals(TextDirection.Content, layout("Search this board").layoutInput.style.textDirection)
    }

    @Test
    fun boardTitlesUseContentDirectionAndTheScreenTitleDoesNot() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    BoardsContent(ScreenState.Content(rtlBoards()), onIntent = {})
                }
            }
        }
        assertUserText("Technology")
        val hebrew = layout("דיון")
        assertEquals(TextDirection.Content, hebrew.layoutInput.style.textDirection)
        assertEquals(TextAlign.Start, hebrew.layoutInput.style.textAlign)
        assertTrue(
            hebrew.layoutInput.text.text
                .contains("\u2066https://example.com/orbin\u2069"),
        )
        assertNotEquals(TextDirection.Content, layout("Boards").layoutInput.style.textDirection)
        assertUserText("חיפוש")
        assertEdge("Technology", BoardTags.column("fourchan", "g"), start = true)
        assertEdge("דיון", BoardTags.column("fourchan", "b"), start = false)
        assertFilledEdge("Random", BoardTags.column("fourchan", "r"), start = true)
        assertFilledEdge("ערוץ", BoardTags.column("fourchan", "h"), start = false)
    }

    @Test
    fun latinBoardQueryFillsTheFieldInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    BoardsContent(ScreenState.Content(rtlBoards().copy(query = "Zebra")), onIntent = {})
                }
            }
        }
        assertUserText("Zebra")
        val field =
            composeRule.onNodeWithTag(BoardTags.SEARCH_BOX, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val query = composeRule.onNodeWithText("Zebra", substring = true, useUnmergedTree = true)
        val queryBounds = query.getUnclippedBoundsInRoot()
        val glyphLeft =
            queryBounds.left +
                with(composeRule.density) { layout("Zebra").getBoundingBox(0).left.toDp() }
        assertEquals(field.left.value, glyphLeft.value, 0.5f)
        assertVerticallyCentered(BoardTags.SEARCH_BOX, BoardTags.SEARCH)
    }

    private fun assertVerticallyCentered(
        innerTag: String,
        outerTag: String,
    ) {
        val inner = composeRule.onNodeWithTag(innerTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val outer = composeRule.onNodeWithTag(outerTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val innerMid = (inner.top + inner.bottom) / 2
        val outerMid = (outer.top + outer.bottom) / 2
        assertEquals(outerMid.value, innerMid.value, 1f, innerTag)
    }

    private fun assertFilledEdge(
        label: String,
        columnTag: String,
        start: Boolean,
    ) {
        val column = composeRule.onNodeWithTag(columnTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val bounds =
            composeRule.onNodeWithText(label, substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        if (start) {
            val glyphLeft =
                bounds.left.value +
                    with(composeRule.density) {
                        layout(label)
                            .getBoundingBox(0)
                            .left
                            .toDp()
                            .value
                    }
            assertEquals(bounds.left.value, glyphLeft, 0.5f, label)
            assertEquals(column.right.value, bounds.right.value, 0.5f, label)
            val titleWidth = bounds.right.value - bounds.left.value
            val columnWidth = column.right.value - column.left.value
            assertTrue(titleWidth > columnWidth / 2, label)
        } else {
            assertEdge(label, columnTag, start = false)
        }
    }

    private fun assertEdge(
        label: String,
        columnTag: String,
        start: Boolean,
    ) {
        val column = composeRule.onNodeWithTag(columnTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val node = composeRule.onNodeWithText(label, substring = true, useUnmergedTree = true)
        val bounds = node.getUnclippedBoundsInRoot()
        val text = layout(label)
        val edge =
            if (start) {
                bounds.left + with(composeRule.density) { text.getBoundingBox(0).left.toDp() }
            } else {
                bounds.left + with(composeRule.density) { text.getLineRight(0).toDp() }
            }
        val expected = if (start) column.left else column.right
        assertEquals(expected.value, edge.value, 0.5f, label)
    }

    private fun assertUserText(label: String) {
        val style = layout(label).layoutInput.style
        assertEquals(TextDirection.Content, style.textDirection, label)
        assertEquals(TextAlign.Start, style.textAlign, label)
    }

    private fun layout(label: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(label, substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private fun rtlCatalog(
    searching: Boolean,
    query: String,
) = CatalogData(
    providerId = ProviderId("fourchan"),
    boardId = BoardId("wsg"),
    title = "Example board",
    siteName = "4chan",
    threadCount = 3,
    description = "",
    bumpLimit = null,
    imageLimit = null,
    pageCount = null,
    sort = CatalogSort.BUMP_ORDER,
    mode = CatalogMode.GRID,
    query = query,
    favorite = false,
    rows =
        listOf(
            thread(1, "Example thread", replies = 12, files = 2),
            thread(2, "موضوع عربي"),
            thread(3, "דיון >>15 https://example.com/orbin", video = true),
        ),
    noMatch = false,
    searching = searching,
    sortOpen = false,
    aboutOpen = false,
    refreshError = null,
    request = null,
)

private fun thread(
    id: Long,
    title: String,
    replies: Int = 1,
    files: Int = 1,
    video: Boolean = false,
) = CatalogRow(
    threadId = id,
    title = title,
    boardCode = "wsg",
    replies = replies,
    files = files,
    durationLabel = if (video) FIXTURE_STAMP else null,
    createdAtMillis = 0L,
    media = if (video) CatalogMedia.Video else CatalogMedia.Still,
    mediaWidth = 4,
    mediaHeight = 5,
    spoiler = false,
    sticky = false,
    closed = false,
    archived = false,
    thumbnailUrl = null,
)

private fun rtlBoards() =
    BoardsData(
        query = "חיפוש",
        sections =
            listOf(
                BoardSection(
                    kind = BoardSectionKind.Site,
                    siteName = "4chan",
                    rows =
                        listOf(
                            board("g", "Technology"),
                            board("b", "דיון >>15 https://example.com/orbin"),
                            board("r", "Random", nsfw = true),
                            board("h", "ערוץ", nsfw = true),
                        ),
                ),
            ),
        noMatch = false,
        request = null,
    )

private const val FIXTURE_STAMP = "14:30 8 Dec 2026"

private fun board(
    code: String,
    title: String,
    nsfw: Boolean = false,
) = BoardRow(
    providerId = ProviderId("fourchan"),
    siteName = "4chan",
    baseUrl = "https://boards.4chan.org",
    board = Board(BoardId(code), title, isNsfw = nsfw),
    favorite = false,
    followed = false,
)
