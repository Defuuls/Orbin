package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import com.orbin.presentation.thread.ThreadAction
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.catalog.LocalCatalogDetailClose
import com.orbin.ui.chrome.OrbinTwoPaneTags
import com.orbin.ui.media.MediaTags
import com.orbin.ui.theme.DensityChoice
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadScreen
import com.orbin.ui.thread.ThreadTags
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
                        CatalogContent(
                            "/wsg/",
                            ScreenState.Content(board()),
                            onIntent = { intents += it },
                            threadPane = { OpenedThread(it) },
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.onNodeWithTag(ThreadTags.LIST).assertIsDisplayed()
        val input = DirectNavigationEventInput()
        composeRule.runOnUiThread {
            dispatcher.addInput(input)
            input.backCompleted()
        }
        composeRule.waitForIdle()
        assertTrue(intents.none { it is CatalogIntent.Back }, "first back left the board")
        composeRule.onNodeWithTag(ThreadTags.LIST).assertDoesNotExist()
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
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(board()),
                        onIntent = { intents += it },
                        threadPane = { OpenedThread(it) },
                    )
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
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(board(count = 24)),
                        onIntent = {},
                        threadPane = { OpenedThread(it) },
                    )
                }
            }
        }
        scrollGridTo(FAR_ROW)
        width = NARROW.dp
        composeRule.waitForIdle()
        assertScrolledGrid()
        width = WIDE.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.row(FAR_ROW.toLong())).performClick()
        composeRule.waitForIdle()
        width = NARROW.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.BACK).performClick()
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
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(shown),
                        onIntent = {},
                        threadPane = { OpenedThread(it) },
                    )
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.THREADS).performScrollToIndex(FAR_ROW)
        composeRule.waitForIdle()
        assertScrolledList()
        width = NARROW.dp
        composeRule.waitForIdle()
        assertScrolledList()
        width = WIDE.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.row(FAR_ROW.toLong())).performClick()
        composeRule.waitForIdle()
        width = NARROW.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ThreadTags.BACK).performClick()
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
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(board()),
                        onIntent = {},
                        threadPane = { OpenedThread(it) },
                    )
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsSelected()
        composeRule.onNodeWithTag(CatalogTags.row(2)).assertIsNotSelected()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
        composeRule.onNodeWithTag(ThreadTags.LIST).assertIsDisplayed()
        composeRule.onNodeWithText("Opening post with a wide picture.").assertIsDisplayed()

        width = NARROW.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertDoesNotExist()
        composeRule.onNodeWithText("Opening post with a wide picture.").assertIsDisplayed()

        width = WIDER.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsSelected()
        composeRule.onNodeWithTag(ThreadTags.LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.DETAIL_EMPTY).assertDoesNotExist()
    }

    @Test
    fun closingThePaneClearsTheSelectionAndAResizeDoesNot() {
        var width by mutableStateOf(WIDE.dp)
        val reported = mutableListOf<Long?>()
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(width, PANE_HEIGHT.dp)) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(board()),
                        onIntent = {},
                        threadPane = { OpenedThread(it) },
                        onDetailSelection = { reported += it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(null, 1L), reported.toList())
        width = NARROW.dp
        composeRule.waitForIdle()
        assertEquals(listOf(null, 1L), reported.toList())
        composeRule.onNodeWithTag(ThreadTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(null, 1L, null), reported.toList())
    }

    @Test
    fun listSelectionBarIsTheAccentMarkOnTheStartEdge() {
        listBar(LayoutDirection.Ltr)
    }

    @Test
    fun listSelectionBarSitsOnTheEndEdgeInRtl() {
        listBar(LayoutDirection.Rtl)
    }

    private fun listBar(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.size(WIDE.dp, PANE_HEIGHT.dp)) {
                        CatalogContent(
                            "/wsg/",
                            ScreenState.Content(board(mode = CatalogMode.LIST)),
                            onIntent = {},
                            threadPane = { OpenedThread(it) },
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        val selected = composeRule.onNodeWithTag(CatalogTags.row(1))
        val image = selected.captureToImage()
        val x = if (direction == LayoutDirection.Rtl) image.width - 2 else 1
        val mid = image.height / 2
        assertEquals(MARK, image.argb(x, mid), "the bar is scheme.accent.mark on the start edge")
        assertTrue(image.argb(x, image.height - 1) != MARK, "the bar stops above the hairline")
        assertFalse(composeRule.onNodeWithTag(CatalogTags.row(0)).captureToImage().contains(MARK))
        assertFalse(composeRule.onNodeWithTag(CatalogTags.row(2)).captureToImage().contains(MARK))
    }

    @Test
    fun chipsStayOnTheStartSideOfTheKindBadgeAt700() {
        var width by mutableStateOf(WIDE_EDGE)
        var scale by mutableStateOf(1f)
        var rtl by mutableStateOf(false)
        var media by mutableStateOf(CatalogMedia.Video)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark, density = DensityChoice.Compact, textScale = scale) {
                    Box(Modifier.size(width.dp, PANE_HEIGHT.dp)) {
                        CatalogContent(
                            "/wsg/",
                            ScreenState.Content(board(count = 1).copy(rows = listOf(chipRow(media)))),
                            onIntent = {},
                        )
                    }
                }
            }
        }
        chipCases().forEach { case ->
            width = case.width
            scale = case.scale
            rtl = case.rtl
            media = case.media
            composeRule.waitForIdle()
            assertChipsClear(case)
        }
    }

    private fun assertChipsClear(case: ChipCase) {
        if (case.media == CatalogMedia.Still) {
            composeRule.onNodeWithTag(MediaTags.KIND).assertDoesNotExist()
            return
        }
        val mark = composeRule.onNodeWithTag(MediaTags.KIND, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val where = "${case.width}dp ${case.scale}x ${if (case.rtl) "rtl" else "ltr"}"
        listOf("Sticky", "Closed").forEach { label ->
            val chip = composeRule.onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
            val clear = if (case.rtl) chip.left >= mark.right else chip.right <= mark.left
            assertTrue(clear, "$label crosses the ${case.media} mark at $where")
        }
    }

    @Test
    fun selectionMarkIsVioletAndTheDividerIsNot() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(WIDE.dp, PANE_HEIGHT.dp)) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(board()),
                        onIntent = {},
                        threadPane = { OpenedThread(it) },
                    )
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        val selected = composeRule.onNodeWithTag(CatalogTags.row(1))
        val cell = selected.getUnclippedBoundsInRoot()
        val listNode = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST)
        val list = listNode.getUnclippedBoundsInRoot()
        val image = listNode.captureToImage()
        val scale = image.width / (list.right - list.left).value
        val midY = ((cell.top + cell.bottom) / 2f - list.top).value * scale
        val outsideX = ((cell.left - list.left).value - 4f) * scale
        assertEquals(MARK, image.argb(outsideX.toInt(), midY.toInt()), "outline sits 4 dp outside the card")
        assertFalse(selected.captureToImage().contains(MARK), "outline should not sit on the card")
        val other = composeRule.onNodeWithTag(CatalogTags.row(2)).captureToImage()
        val divider = composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).captureToImage()
        assertFalse(selected.captureToImage().contains(LIVE), "selection must not use the live cyan")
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
                        CatalogContent(
                            "/wsg/",
                            ScreenState.Content(hebrewBoard()),
                            onIntent = {},
                            threadPane = { OpenedThread(it) },
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(3)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Opening post with a wide picture.").assertIsDisplayed()
        val titles = composeRule.onAllNodesWithText(">>15", substring = true, useUnmergedTree = true)
        val layout =
            (0 until titles.fetchSemanticsNodes().size)
                .map { index ->
                    val layouts = mutableListOf<TextLayoutResult>()
                    titles[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    layouts.single()
                }.first {
                    it.layoutInput.text.text
                        .contains("\u2066")
                }
        val text = layout.layoutInput.text.text
        assertEquals(TextDirection.Content, layout.layoutInput.style.textDirection)
        assertEquals(TextAlign.Start, layout.layoutInput.style.textAlign)
        assertTrue(text.contains("\u2066>>15\u2069"), text)
        assertTrue(text.contains("\u2066https://example.com/orbin\u2069"), text)
        val times = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("14:30", substring = true, useUnmergedTree = true).performSemanticsAction(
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

@Composable
private fun OpenedThread(id: Long) {
    val close = LocalCatalogDetailClose.current
    ThreadScreen(
        state = ScreenState.Content(threadFixture(id)),
        onIntent = { intent ->
            if (intent == ThreadIntent.Close) close()
        },
    )
}

private fun threadFixture(id: Long): ThreadContent =
    ThreadContent(
        title = if (id == 3L) "דיון >>15 https://example.com/orbin" else "Thread $id",
        board = "wsg",
        posts =
            listOf(
                ThreadPost(
                    id = 1,
                    opening = true,
                    author = "op",
                    time = "1970-01-01 00:00",
                    depth = 0,
                    originalPoster = true,
                    fresh = false,
                    collapsed = false,
                    hiddenChildren = 0,
                    body = listOf(ThreadRun.Words("Opening post with a wide picture.", ThreadStyle.Plain)),
                    plain = "Opening post with a wide picture.",
                    media = emptyList(),
                    actions = listOf(ThreadAction.Watch, ThreadAction.Save),
                ),
                ThreadPost(
                    id = 2,
                    opening = false,
                    author = "reader",
                    time = "1970-01-01 00:05",
                    depth = 1,
                    originalPoster = false,
                    fresh = true,
                    parentId = 1,
                    collapsed = false,
                    hiddenChildren = 0,
                    body =
                        listOf(
                            ThreadRun.Quote(postId = 1, label = ">>1", reachable = true),
                            ThreadRun.Break,
                            ThreadRun.Words("A reply under the opening post.", ThreadStyle.Plain),
                        ),
                    plain = ">>1 A reply under the opening post.",
                    media = emptyList(),
                    actions = listOf(ThreadAction.Collapse),
                ),
            ),
        newCount = 1,
        highlightId = null,
        search = "",
        textSelect = false,
        saved = false,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
    )

private fun ImageBitmap.contains(argb: Int): Boolean {
    val buffer = IntArray(width * height)
    readPixels(buffer)
    return argb in buffer
}

private fun ImageBitmap.argb(
    x: Int,
    y: Int,
): Int {
    val buffer = IntArray(1)
    readPixels(buffer, startX = x, startY = y, width = 1, height = 1)
    return buffer[0]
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

private fun chipRow(media: CatalogMedia) =
    threadRow(id = 1, title = "Chips", video = media == CatalogMedia.Video, closed = true).copy(
        media = media,
        sticky = true,
        durationLabel = if (media == CatalogMedia.Video) "0:24" else null,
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
private const val WIDE_EDGE = 700
private const val LARGEST_FONT = 2f

private data class ChipCase(
    val width: Int,
    val scale: Float,
    val rtl: Boolean,
    val media: CatalogMedia,
)

private fun chipCases(): List<ChipCase> {
    val medias = listOf(CatalogMedia.Video, CatalogMedia.Gif, CatalogMedia.Still)
    val at700 =
        listOf(1f, LARGEST_FONT).flatMap { scale ->
            listOf(false, true).flatMap { rtl ->
                medias.map { ChipCase(WIDE_EDGE, scale, rtl, it) }
            }
        }
    val at1024 =
        listOf(false, true).flatMap { rtl ->
            medias.map { ChipCase(WIDER, LARGEST_FONT, rtl, it) }
        }
    return at700 + at1024
}

private const val WIDER = 1024
private const val NARROW = 640
private const val PANE_HEIGHT = 800
private const val FAR_ROW = 12

private val MARK = Accents.Violet.mark.toArgb()

/** color.live on dark. Reserved for live, NEW, and the new-reply edge. */
private const val LIVE = 0xFF22D3EE.toInt()
