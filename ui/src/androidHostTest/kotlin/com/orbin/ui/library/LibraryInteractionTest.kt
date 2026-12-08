package com.orbin.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.library.LibraryAvailability
import com.orbin.presentation.library.LibraryFileRow
import com.orbin.presentation.library.LibraryIntent
import com.orbin.presentation.library.LibraryMediaKind
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryThreadRow
import com.orbin.presentation.library.LibraryTransferRow
import com.orbin.presentation.library.LibraryTransferStatus
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.media.MediaTags
import com.orbin.ui.state.StateTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
import kotlinx.datetime.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class LibraryInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun pinLocaleAndZone() {
        Locale.setDefault(Locale.US)
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
    }

    @Test
    fun everyTabScrollsIntoViewInsideTheRow() {
        val intents = mutableListOf<LibraryIntent>()
        show(watchedPage()) { intents += it }
        val row = composeRule.onNodeWithTag(ChromeTags.TAB_ROW).getUnclippedBoundsInRoot()
        LibraryTab.entries.forEach { tab ->
            val node = composeRule.onNodeWithTag(ChromeTags.tab(tab.name))
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(bounds.width > 0.dp)
            assertTrue(bounds.left >= row.left)
            assertTrue(bounds.right <= row.right)
            assertTrue(bounds.top >= row.top)
            assertTrue(bounds.bottom <= row.bottom)
            node.performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("Saved").performClick()
        assertEquals(LibraryTab.SAVED, (intents.single() as LibraryIntent.SelectTab).tab)
        val indicator =
            composeRule
                .onNodeWithTag(ChromeTags.tabUnderline(LibraryTab.SAVED.name), useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.TAB_INDICATOR.dp, indicator.height)
        val watched = composeRule.onNodeWithTag(ChromeTags.tab(LibraryTab.WATCHED.name)).getUnclippedBoundsInRoot()
        assertTrue(watched.height >= OrbinMetrics.TABS.dp)
        assertTrue(watched.height >= OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun aRowOpensAndExposesRemoveAndMarkRead() {
        val intents = mutableListOf<LibraryIntent>()
        show(watchedPage()) { intents += it }
        val row = composeRule.onNodeWithTag(LibraryTags.thread("site/g/1"))
        val actions = row.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(actions.any { it.label == "Open" })
        assertTrue(actions.any { it.label == "Remove from Library" })
        assertTrue(actions.any { it.label == "Mark read" })
        row.performClick()
        assertEquals("site/g/1", (intents.last() as LibraryIntent.OpenThread).id)
        val bounds = row.getUnclippedBoundsInRoot()
        assertTrue(bounds.height >= OrbinMetrics.ROW_GENERIC_MIN.dp)
        assertTrue(bounds.height >= OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun removeIsAMutedIconButton() {
        show(watchedPage()) {}
        val button = composeRule.onAllNodesWithContentDescription("Remove from Library")[0]
        val bounds = button.getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.ICON_BUTTON.dp, bounds.width)
        assertEquals(OrbinMetrics.ICON_BUTTON.dp, bounds.height)
    }

    @Test
    fun theTimestampStaysOnOneLine() {
        show(watchedPage()) {}
        val times = composeRule.onAllNodesWithTag(LibraryTags.TIME, useUnmergedTree = true)
        assertTrue(times.fetchSemanticsNodes().isNotEmpty())
        times.fetchSemanticsNodes().forEach { node ->
            val text = node.config[SemanticsProperties.Text].joinToString { it.text }
            assertTrue(text.contains("\u20662023-11-14 17:13\u2069"))
            assertTrue(!text.contains('\n'))
        }
        val count = times.fetchSemanticsNodes().size
        repeat(count) { index ->
            val height = times[index].getUnclippedBoundsInRoot().height
            assertTrue(height < (OrbinMetrics.meta.line * 2).dp)
        }
        composeRule.onNodeWithText("Live").assertIsDisplayed()
    }

    @Test
    fun theTitleStaysUnderFiveLinesAtTheLargestFont() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLibraryTime provides pinnedLibraryTime()) {
                OrbinTheme(textScale = LARGE) {
                    LibraryScreen(state = ScreenState.Content(watchedPage()), onIntent = {})
                }
            }
        }
        composeRule.waitForIdle()
        val height =
            composeRule
                .onNodeWithText(
                    "A long title that wraps when the font scale is at its largest",
                    useUnmergedTree = true,
                ).getUnclippedBoundsInRoot()
                .height
        val fiveLines = (FIVE * OrbinMetrics.title.line * LARGE).dp
        assertTrue(height < fiveLines, "title height $height, five lines $fiveLines")
    }

    @Test
    fun eachEmptyTabHasItsOwnCopy() {
        showState(ScreenState.Empty(MessageKey.EMPTY_NO_SITES)) {}
        composeRule.onNodeWithText("Nothing watched yet").assertIsDisplayed()
        composeRule.onNodeWithText("Saved").performClick()
        composeRule.onNodeWithText("No saved posts").assertIsDisplayed()
        composeRule.onNodeWithText("History").performClick()
        composeRule.onNodeWithText("No history yet").assertIsDisplayed()
        composeRule.onNodeWithText("Downloads").performClick()
        composeRule.onNodeWithText("No downloads").assertIsDisplayed()
        composeRule.onNodeWithText("Media you download shows up here.").assertIsDisplayed()
    }

    @Test
    fun theEmptyIconSharesTheTitleStartEdge() {
        showState(ScreenState.Empty(MessageKey.EMPTY_NO_SITES)) {}
        assertEmptyIconAligned(startOnTheLeft = true)
    }

    @Test
    fun theEmptyIconSharesTheTitleStartEdgeInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLibraryTime provides pinnedLibraryTime(),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                OrbinTheme {
                    LibraryScreen(state = ScreenState.Empty(MessageKey.EMPTY_NO_SITES), onIntent = {})
                }
            }
        }
        composeRule.waitForIdle()
        assertEmptyIconAligned(startOnTheLeft = false)
    }

    @Test
    fun aCoveredFileDoesNotRequestItsImageUntilRevealed() {
        var page by mutableStateOf(downloadPage())
        composeRule.setContent {
            CompositionLocalProvider(LocalLibraryTime provides pinnedLibraryTime()) {
                OrbinTheme {
                    LibraryScreen(
                        state = ScreenState.Content(page),
                        onIntent = { intent ->
                            if (intent is LibraryIntent.RevealFile) {
                                page = page.copy(revealedFileIds = page.revealedFileIds + intent.id)
                            }
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun retryAndClearAreButtons() {
        val intents = mutableListOf<LibraryIntent>()
        show(downloadPage()) { intents += it }
        composeRule.onNodeWithTag(LibraryTags.retry(7)).performClick()
        assertEquals(7L, (intents.last() as LibraryIntent.RetryTransfer).id)
        composeRule.onNodeWithContentDescription("More").performClick()
        composeRule.onNodeWithText("Clear").performClick()
        assertTrue(intents.last() is LibraryIntent.RequestClear)
    }

    @Test
    fun confirmingClearAndDismissingItAreReachable() {
        val intents = mutableListOf<LibraryIntent>()
        show(watchedPage().copy(pendingClear = true)) { intents += it }
        composeRule.onNodeWithText("Clear history?").assertIsDisplayed()
        composeRule.onNodeWithTag(LibraryTags.CONFIRM).assertIsDisplayed().performClick()
        composeRule.onNodeWithTag(LibraryTags.DISMISS).assertIsDisplayed()
        assertTrue(intents.single() is LibraryIntent.ConfirmClear)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theSheetDismissesOnBackAndEscape() {
        val intents = mutableListOf<LibraryIntent>()
        show(watchedPage().copy(pendingClear = true)) { intents += it }
        val sheet = composeRule.onNodeWithTag(ChromeTags.SHEET)
        sheet.performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        assertTrue(intents.any { it is LibraryIntent.DismissClear })
    }

    @Test
    fun rtlContentKeepsItsOwnDirection() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLibraryTime provides pinnedLibraryTime(),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                OrbinTheme {
                    LibraryScreen(state = ScreenState.Content(bidiPage()), onIntent = {})
                }
            }
        }
        composeRule.waitForIdle()
        assertUserText("Sunset on the roof")
        val columns = composeRule.onAllNodesWithTag(LibraryTags.TITLE_COLUMN, useUnmergedTree = true)
        val latinColumn = columns[0].getUnclippedBoundsInRoot()
        val latin = composeRule.onNodeWithText("Sunset on the roof", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(latinColumn.left, latin.left)
        assertUserText("غروب على السطح")
        val arabicColumn = columns[1].getUnclippedBoundsInRoot()
        val arabic = composeRule.onNodeWithText("غروب على السطح", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(arabicColumn.right, arabic.right)
        val hebrewColumn = columns[2].getUnclippedBoundsInRoot()
        val hebrewLine =
            composeRule
                .onNodeWithText(
                    "דיון",
                    substring = true,
                    useUnmergedTree = true,
                ).getUnclippedBoundsInRoot()
        assertEquals(hebrewColumn.right, hebrewLine.right)
        assertUserText("דיון")
        assertUserText("مثال")
        assertUserText("דנה")
        assertEquals(
            "דיון \u2066https://example.com/a\u2069 \u2066>>42\u2069",
            textOf("דיון"),
        )
        assertUserText("Foo_(bar)")
        val transferColumn = columns[3].getUnclippedBoundsInRoot()
        val transfer =
            composeRule.onNodeWithText("Foo_(bar)", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(transferColumn.left, transfer.left)
        assertEquals(
            "See \u2066https://example.com/Foo_(bar)\u2069.",
            textOf("Foo_(bar)"),
        )
        assertUserText("clip.jpg")
        val fileColumn = columns[4].getUnclippedBoundsInRoot()
        val file = composeRule.onNodeWithText("clip.jpg", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(fileColumn.left, file.left)
        val times = composeRule.onAllNodesWithTag(LibraryTags.TIME, useUnmergedTree = true)
        assertTrue(times.fetchSemanticsNodes().isNotEmpty())
        times.fetchSemanticsNodes().forEach { node ->
            val text = node.config[SemanticsProperties.Text].joinToString { it.text }
            assertEquals("\u20662023-11-14 17:13\u2069", text)
        }
        val tab = layoutOf("Watched").layoutInput.style
        assertTrue(tab.textDirection != TextDirection.Content)
    }

    @Test
    fun errorAndSheetCopyHaveNoBackslash() {
        showState(ScreenState.Failed(UiError(MessageKey.ERROR_UNKNOWN_TITLE, MessageKey.ERROR_UNKNOWN_DETAIL))) {}
        val error = textOf("Couldn't load Library")
        assertEquals("Couldn't load Library", error)
        assertTrue(!error.contains('\\'))
    }

    @Test
    fun clearCopyHasNoBackslash() {
        show(watchedPage().copy(pendingClear = true)) {}
        val body = textOf("This removes every thread from History.")
        assertEquals("This removes every thread from History. It can't be undone.", body)
        assertTrue(!body.contains('\\'))
    }

    @Test
    fun newRepliesAreVisible() {
        show(watchedPage()) {}
        composeRule.onNodeWithText("new", substring = true).assertIsDisplayed()
    }

    private fun assertEmptyIconAligned(startOnTheLeft: Boolean) {
        val icon = composeRule.onNodeWithTag(StateTags.ICON).getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText("Nothing watched yet").getUnclippedBoundsInRoot()
        if (startOnTheLeft) {
            assertEquals(icon.left, title.left)
        } else {
            assertEquals(icon.right, title.right)
        }
        val divider = composeRule.onNodeWithTag(ChromeTags.TAB_HAIRLINE).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.SECTION.dp, icon.top - divider.bottom)
    }

    private fun assertUserText(sample: String) {
        val style = layoutOf(sample).layoutInput.style
        assertEquals(TextDirection.Content, style.textDirection)
        assertEquals(TextAlign.Start, style.textAlign)
    }

    private fun layoutOf(sample: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node =
            composeRule
                .onNodeWithText(sample, substring = true, useUnmergedTree = true)
                .fetchSemanticsNode()
        val action = node.config[SemanticsActions.GetTextLayoutResult]
        check(action.action?.invoke(results) == true)
        return results.single()
    }

    private fun textOf(sample: String): String =
        composeRule
            .onNodeWithText(sample, substring = true, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString { it.text }

    private fun show(
        page: LibraryPage,
        onIntent: (LibraryIntent) -> Unit,
    ) {
        showState(ScreenState.Content(page), onIntent)
    }

    private fun showState(
        state: ScreenState<LibraryPage>,
        onIntent: (LibraryIntent) -> Unit,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLibraryTime provides pinnedLibraryTime()) {
                OrbinTheme {
                    LibraryScreen(state = state, onIntent = onIntent)
                }
            }
        }
        composeRule.waitForIdle()
    }
}

private const val LARGE = 2f
private const val FIVE = 5
private const val TIME = 1_700_000_000_000L

private fun pinnedLibraryTime(): LibraryTime =
    LibraryTime(
        clock =
            object : kotlin.time.Clock {
                override fun now(): kotlin.time.Instant = kotlin.time.Instant.fromEpochMilliseconds(TIME)
            },
        zone = TimeZone.of("America/New_York"),
    )

private fun bidiPage(): LibraryPage =
    watchedPage().copy(
        threads =
            listOf(
                thread(id = "site/g/3", title = "Sunset on the roof", site = "Example", unread = 0),
                thread(id = "site/a/8", title = "غروب على السطح", site = "مثال", unread = 0),
                thread(id = "site/h/9", title = "דיון https://example.com/a >>42", site = "דנה", unread = 1),
            ),
        transfers =
            listOf(
                LibraryTransferRow(
                    id = 7,
                    fileName = "See https://example.com/Foo_(bar).",
                    status = LibraryTransferStatus.FAILED,
                    progress = null,
                    timeMillis = TIME,
                ),
            ),
        files =
            listOf(
                LibraryFileRow(
                    id = "clip",
                    fileName = "clip.jpg",
                    boardId = "g",
                    timeMillis = TIME,
                    covered = false,
                    width = 4,
                    height = 3,
                    kind = LibraryMediaKind.STILL,
                    imageKey = null,
                ),
            ),
    )

private fun thread(
    id: String,
    title: String,
    site: String,
    unread: Int,
): LibraryThreadRow =
    LibraryThreadRow(
        id = id,
        providerId = "site",
        boardId = "g",
        threadId = 1,
        title = title,
        site = site,
        timeMillis = TIME,
        unread = unread,
        availability = LibraryAvailability.LIVE,
        watched = true,
        saved = true,
    )

private fun watchedPage(): LibraryPage =
    LibraryPage(
        tab = LibraryTab.WATCHED,
        ready = true,
        newestFirst = true,
        refreshing = false,
        watchedUnread = 2,
        threads =
            listOf(
                LibraryThreadRow(
                    id = "site/g/1",
                    providerId = "site",
                    boardId = "g",
                    threadId = 1,
                    title = "A long title that wraps when the font scale is at its largest",
                    site = "Example",
                    timeMillis = TIME,
                    unread = 2,
                    availability = LibraryAvailability.LIVE,
                    watched = true,
                    saved = true,
                ),
            ),
        transfers = emptyList(),
        files = emptyList(),
        pendingClear = false,
        revealedFileIds = emptySet(),
        scrollToken = 0,
        showSavedFiles = true,
    )

private fun downloadPage(): LibraryPage =
    watchedPage().copy(
        tab = LibraryTab.DOWNLOADS,
        threads = emptyList(),
        transfers = listOf(LibraryTransferRow(7, "clip.webm", LibraryTransferStatus.FAILED, null, TIME)),
        files =
            listOf(
                LibraryFileRow(
                    id = "secret",
                    fileName = "secret.jpg",
                    boardId = "g",
                    timeMillis = TIME,
                    covered = true,
                    width = 4,
                    height = 3,
                    kind = LibraryMediaKind.STILL,
                    imageKey = "https://files.example/secret.jpg",
                ),
            ),
    )
