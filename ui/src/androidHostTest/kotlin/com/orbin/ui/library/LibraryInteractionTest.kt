package com.orbin.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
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
import com.orbin.ui.media.MediaTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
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
    fun tabsSwitchAndTheUnderlineIsTwoDp() {
        val intents = mutableListOf<LibraryIntent>()
        show(watchedPage()) { intents += it }
        composeRule.onNodeWithText("Saved").performClick()
        assertEquals(LibraryTab.SAVED, (intents.single() as LibraryIntent.SelectTab).tab)
        val indicator =
            composeRule.onNodeWithTag(LibraryTags.INDICATOR, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.TAB_INDICATOR.dp, indicator.height)
        val tab = composeRule.onNodeWithTag(LibraryTags.tab(LibraryTab.WATCHED)).getUnclippedBoundsInRoot()
        assertTrue(tab.height >= OrbinMetrics.TABS.dp)
        assertTrue(tab.height >= OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun aRowOpensAndExposesRemoveAndMarkRead() {
        val intents = mutableListOf<LibraryIntent>()
        show(watchedPage()) { intents += it }
        val row = composeRule.onNodeWithTag(LibraryTags.thread("site/g/1"))
        val actions = row.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(actions.any { it.label == "Open" })
        assertTrue(actions.any { it.label == "Remove" })
        assertTrue(actions.any { it.label == "Mark read" })
        row.performClick()
        assertEquals("site/g/1", (intents.last() as LibraryIntent.OpenThread).id)
        val bounds = row.getUnclippedBoundsInRoot()
        assertTrue(bounds.height >= OrbinMetrics.ROW_GENERIC_MIN.dp)
        assertTrue(bounds.height >= OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun aCoveredFileDoesNotRequestItsImageUntilRevealed() {
        var page by mutableStateOf(downloadPage())
        composeRule.setContent {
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
        composeRule.onNodeWithTag(LibraryTags.CONFIRM).assertIsDisplayed().performClick()
        composeRule.onNodeWithTag(LibraryTags.DISMISS).assertIsDisplayed()
        assertTrue(intents.single() is LibraryIntent.ConfirmClear)
    }

    @Test
    fun newRepliesAreVisible() {
        show(watchedPage()) {}
        composeRule.onNodeWithText("NEW").assertIsDisplayed()
    }

    private fun show(
        page: LibraryPage,
        onIntent: (LibraryIntent) -> Unit,
    ) {
        composeRule.setContent {
            OrbinTheme {
                LibraryScreen(state = ScreenState.Content(page), onIntent = onIntent)
            }
        }
        composeRule.waitForIdle()
    }
}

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
                    title = "Sunset",
                    site = "Example",
                    timeMillis = 1_700_000_000_000,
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
        transfers = listOf(LibraryTransferRow(7, "clip.webm", LibraryTransferStatus.FAILED, null, 1_700_000_000_000)),
        files =
            listOf(
                LibraryFileRow(
                    id = "secret",
                    fileName = "secret.jpg",
                    boardId = "g",
                    timeMillis = 1_700_000_000_000,
                    covered = true,
                    width = 4,
                    height = 3,
                    kind = LibraryMediaKind.STILL,
                    imageKey = "https://files.example/secret.jpg",
                ),
            ),
    )
