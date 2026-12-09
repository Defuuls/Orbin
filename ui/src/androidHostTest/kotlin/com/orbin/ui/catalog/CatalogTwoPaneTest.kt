package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.OrbinTwoPaneTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.Accents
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

/**
 * Catalog list and open thread. Scroll state is owned by the screen, and back leaves the board
 * only after the detail has closed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
class CatalogTwoPaneTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun backClosesTheDetailBeforeLeavingTheBoard() {
        val dispatcher = NavigationEventDispatcher()
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        val intents = mutableListOf<CatalogIntent>()
        composeRule.setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.size(WIDE.dp, PANE_HEIGHT.dp)) {
                        CatalogContent("/wsg/", ScreenState.Content(board()), onIntent = { intents += it })
                    }
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.onNodeWithTag(CatalogTags.THREAD).assertIsDisplayed()
        val input = DirectNavigationEventInput()
        composeRule.runOnUiThread {
            dispatcher.addInput(input)
            input.backCompleted()
        }
        composeRule.waitForIdle()
        assertTrue(intents.none { it is CatalogIntent.Back }, "first back left the board")
        composeRule.onNodeWithTag(CatalogTags.THREAD).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.DETAIL_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertIsDisplayed()
        composeRule.runOnUiThread { input.backCompleted() }
        composeRule.waitForIdle()
        assertEquals(listOf<CatalogIntent>(CatalogIntent.Back), intents)
        composeRule.runOnUiThread { dispatcher.removeInput(input) }
    }

    @Test
    fun catalogBackClosesTheDetailBeforeLeavingTheBoard() {
        val intents = mutableListOf<CatalogIntent>()
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(WIDE.dp, PANE_HEIGHT.dp)) {
                    CatalogContent("/wsg/", ScreenState.Content(board()), onIntent = { intents += it })
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.onNodeWithTag(CatalogTags.BACK).performClick()
        composeRule.waitForIdle()
        assertTrue(intents.none { it is CatalogIntent.Back }, "closing the thread left the board")
        composeRule.onNodeWithTag(CatalogTags.DETAIL_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<CatalogIntent>(CatalogIntent.Back), intents)
    }

    @Test
    fun scrollStateSurvivesClosingTheDetailAndAResizeAcross700dp() {
        var width by mutableStateOf(WIDE.dp)
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(width, PANE_HEIGHT.dp)) {
                    CatalogContent("/wsg/", ScreenState.Content(board(count = 24)), onIntent = {})
                }
            }
        }
        scrollGridTo(FAR_ROW)
        width = NARROW.dp
        composeRule.waitForIdle()
        assertScrolledGrid()
        composeRule.onNodeWithTag(CatalogTags.row(FAR_ROW.toLong())).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.THREAD_BACK).performClick()
        composeRule.waitForIdle()
        assertScrolledGrid()
        width = WIDER.dp
        composeRule.waitForIdle()
        assertScrolledGrid()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
    }

    @Test
    fun listScrollStateSurvivesClosingTheDetailAndAResizeAcross700dp() {
        var width by mutableStateOf(WIDE.dp)
        var shown by mutableStateOf(board(count = 24, mode = CatalogMode.LIST))
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(width, PANE_HEIGHT.dp)) {
                    CatalogContent("/wsg/", ScreenState.Content(shown), onIntent = {})
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.THREADS).performScrollToIndex(FAR_ROW)
        composeRule.waitForIdle()
        assertScrolledList()
        width = NARROW.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.row(FAR_ROW.toLong())).performClick()
        composeRule.onNodeWithTag(CatalogTags.THREAD_BACK).performClick()
        composeRule.waitForIdle()
        assertScrolledList()
        width = WIDER.dp
        composeRule.waitForIdle()
        assertScrolledList()
        shown = shown.copy(mode = CatalogMode.GRID)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.THREADS).assertDoesNotExist()
    }

    @Test
    fun selectionSurvivesAResizeAcross700dp() {
        var width by mutableStateOf(WIDE.dp)
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(width, PANE_HEIGHT.dp)) {
                    CatalogContent("/wsg/", ScreenState.Content(board()), onIntent = {})
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsSelected()
        composeRule.onNodeWithTag(CatalogTags.row(2)).assertIsNotSelected()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.THREAD).assertIsDisplayed()

        width = NARROW.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.THREAD_TITLE).assertIsDisplayed()

        width = WIDER.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsSelected()
        composeRule.onNodeWithTag(CatalogTags.THREAD).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.DETAIL_EMPTY).assertDoesNotExist()
    }

    @Test
    fun selectionMarkIsVioletAndTheDividerIsNot() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(WIDE.dp, PANE_HEIGHT.dp)) {
                    CatalogContent("/wsg/", ScreenState.Content(board()), onIntent = {})
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        val selected = composeRule.onNodeWithTag(CatalogTags.row(1)).captureToImage()
        val other = composeRule.onNodeWithTag(CatalogTags.row(2)).captureToImage()
        val divider = composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).captureToImage()
        assertTrue(selected.contains(MARK), "selected row should use the violet mark")
        assertFalse(selected.contains(LIVE), "selection must not use the live cyan")
        assertFalse(other.contains(MARK), "an unselected row should not wear the mark")
        assertFalse(divider.contains(MARK), "the chrome divider should not wear the accent")
        assertFalse(divider.contains(LIVE), "the chrome divider should not wear the live cyan")
    }

    @Test
    fun openThreadIsolatesEmbeds() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.size(WIDE.dp, PANE_HEIGHT.dp)) {
                        CatalogContent("/wsg/", ScreenState.Content(hebrewBoard()), onIntent = {})
                    }
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(3)).performClick()
        composeRule.waitForIdle()
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(CatalogTags.THREAD_TITLE).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) { it(layouts) }
        val layout = layouts.single()
        val text = layout.layoutInput.text.text
        assertEquals(TextDirection.Content, layout.layoutInput.style.textDirection)
        assertEquals(TextAlign.Start, layout.layoutInput.style.textAlign)
        assertTrue(text.contains("\u2066>>15\u2069"), text)
        assertTrue(text.contains("\u2066https://example.com/orbin\u2069"), text)
        val times = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(CatalogTags.THREAD_TIME).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) { it(times) }
        assertEquals(
            "\u206614:30 8 Dec 2026\u2069",
            times
                .single()
                .layoutInput.text.text,
        )
        composeRule.onNodeWithTag(CatalogTags.row(3)).assertIsSelected()
    }

    private fun scrollGridTo(index: Int) {
        composeRule.onNodeWithTag(CatalogTags.GRID).performScrollToIndex(index)
        composeRule.waitForIdle()
        assertScrolledGrid()
    }

    private fun assertScrolledGrid() {
        composeRule.onNodeWithTag(CatalogTags.row(FAR_ROW.toLong())).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.row(0L)).assertDoesNotExist()
    }

    private fun assertScrolledList() {
        composeRule.onNodeWithTag(CatalogTags.row(FAR_ROW.toLong())).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.row(0L)).assertDoesNotExist()
    }
}

private fun ImageBitmap.contains(argb: Int): Boolean {
    val buffer = IntArray(width * height)
    readPixels(buffer)
    return argb in buffer
}

private fun board(
    count: Int = 4,
    mode: CatalogMode = CatalogMode.GRID,
) = CatalogData(
    providerId = ProviderId("fourchan"),
    boardId = BoardId("wsg"),
    title = "Example board",
    siteName = "4chan",
    threadCount = count,
    description = "",
    bumpLimit = null,
    imageLimit = null,
    pageCount = null,
    sort = CatalogSort.BUMP_ORDER,
    mode = mode,
    query = "",
    favorite = false,
    rows = List(count) { index -> threadRow(index.toLong(), "Thread $index") },
    noMatch = false,
    searching = false,
    sortOpen = false,
    aboutOpen = false,
    refreshError = null,
    request = null,
)

private fun hebrewBoard() =
    board(count = 4).copy(
        rows =
            listOf(
                threadRow(1, "Example thread"),
                threadRow(2, "موضوع عربي"),
                threadRow(3, "דיון >>15 https://example.com/orbin", video = true),
                threadRow(4, "Closed example", closed = true),
            ),
    )

private fun threadRow(
    id: Long,
    title: String,
    video: Boolean = false,
    closed: Boolean = false,
) = CatalogRow(
    threadId = id,
    title = title,
    boardCode = "wsg",
    replies = 12,
    files = 2,
    durationLabel = if (video) "14:30 8 Dec 2026" else null,
    createdAtMillis = 0L,
    media = if (video) CatalogMedia.Video else CatalogMedia.Still,
    mediaWidth = 4,
    mediaHeight = 5,
    spoiler = false,
    sticky = id == 1L,
    closed = closed,
    archived = false,
    thumbnailUrl = "https://example.org/thumb/$id",
)

private const val WIDE = 840
private const val WIDER = 1024
private const val NARROW = 640
private const val PANE_HEIGHT = 800
private const val FAR_ROW = 12

private val MARK = Accents.Violet.mark.toArgb()

/** color.live on dark. Reserved for live, NEW, and the new-reply edge. */
private const val LIVE = 0xFF22D3EE.toInt()
