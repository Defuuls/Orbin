package com.orbin.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.DpRect
import com.orbin.core.model.AppSettings
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.library.LibraryIntent
import com.orbin.presentation.search.SearchIntent
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadAction
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.boards.BoardTags
import com.orbin.ui.boards.BoardsContent
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.feed.FeedTags
import com.orbin.ui.feed.sample
import com.orbin.ui.library.LibraryScreen
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.post.PostTags
import com.orbin.ui.search.SearchScreen
import com.orbin.ui.search.SearchTags
import com.orbin.ui.settings.DraftField
import com.orbin.ui.settings.SETTINGS_FIELD
import com.orbin.ui.settings.SettingsScreen
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadScreen
import com.orbin.ui.thread.ThreadTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Boards, Library, Search, and Settings do not move a row on j or k. Refresh, search, and
 * Escape still run. Library has no search field, so Command or Ctrl+L does not move focus.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyboardScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun boardsIgnoreMovementAndKeepRefreshSearchAndEscape() {
        exercise(refresh = "refresh", focus = { boardSearchFocused() }) { log, back ->
            BoardsContent(
                state = ScreenState.Loading,
                onIntent = { if (it == BoardsIntent.Refresh) log("refresh") },
                onBack = back,
            )
        }
    }

    @Test
    fun libraryIgnoreMovementAndKeepsRefreshAndEscape() {
        exercise(refresh = "refresh", focus = null) { log, back ->
            LibraryScreen(
                state = ScreenState.Loading,
                onIntent = { if (it == LibraryIntent.Refresh) log("refresh") },
                onBack = back,
            )
        }
    }

    @Test
    fun searchIgnoresMovementAndKeepsRefreshSearchAndEscape() {
        exercise(refresh = "refresh", focus = { searchFieldFocused() }) { log, back ->
            SearchScreen(
                state = ScreenState.Loading,
                onIntent = { if (it == SearchIntent.Submit) log("refresh") },
                onBack = back,
            )
        }
    }

    @Test
    fun settingsIgnoresMovementAndKeepsRefreshSearchAndEscape() {
        val page = settingsPage()
        exercise(
            refresh = "refresh",
            focus = { settingsSearchFocused() },
        ) { log, back ->
            SettingsScreen(
                state = ScreenState.Content(page),
                onIntent = { if (it == SettingsIntent.Retry) log("refresh") },
                onBack = back,
            )
        }
    }

    @Test
    fun aSettingsDraftFieldBlocksShortcutsWhileFocused() {
        val seen = mutableListOf<String>()
        composeRule.setContent {
            OrbinTheme {
                KeyboardShortcuts(onShortcut = { seen += it.name }) {
                    DraftField(label = "Theme name", text = "") {}
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SETTINGS_FIELD, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput {
            press(Key.J)
            press(Key.K)
            press(Key.Escape)
        }
        assertTrue(seen.isEmpty(), "draft field: $seen")
    }

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h360dp-mdpi")
    fun threadJKScrollsTheSelectedRowIntoView() {
        var content by mutableStateOf(threadPage())
        composeRule.setContent {
            OrbinTheme(reduceMotion = true) {
                ThreadScreen(
                    state = ScreenState.Content(content),
                    onIntent = { intent ->
                        val move = intent as? ThreadIntent.SelectAdjacent ?: return@ThreadScreen
                        content = content.copy(highlightId = adjacent(content, move.forward))
                    },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(ThreadTags.post(FAR.toLong())).assertCountEquals(0)
        repeat(FAR) {
            composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(Key.J) }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag(ThreadTags.post(FAR.toLong())).assertIsDisplayed()
    }

    @Test
    fun theRingDoesNotMoveTheRowOrItsContent() {
        val page =
            sample(FeedLayout.Compact, sheet = false).let { base ->
                base.copy(focusId = base.posts.first().id, focusToken = 1, newCount = 0)
            }
        composeRule.setContent {
            OrbinTheme {
                FeedScreen(
                    state = ScreenState.Content(page),
                    onIntent = {},
                    renderer = swatch,
                )
            }
        }
        composeRule.waitForIdle()
        val off = feedGeometry()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(Key.MoveEnd) }
        composeRule.waitForIdle()
        val on = feedGeometry()
        assertEquals(off.row.left, on.row.left)
        assertEquals(off.row.top, on.row.top)
        assertEquals(off.row.right, on.row.right)
        assertEquals(off.row.bottom, on.row.bottom)
        assertEquals(off.thumb.left, on.thumb.left)
        assertEquals(off.thumb.top, on.thumb.top)
        assertEquals(off.title.left, on.title.left)
        assertEquals(off.title.top, on.title.top)
        assertEquals(on.thumb.left, on.neighbourThumb.left)
        assertEquals(on.title.left, on.neighbourTitle.left)
    }

    @Test
    fun theRingDoesNotMoveAThreadReplyOrItsContent() {
        val first = reply(1).copy(opening = false, originalPoster = false, depth = 1)
        val page = threadPage().copy(posts = listOf(first, reply(2)), highlightId = 1L)
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(state = ScreenState.Content(page), onIntent = {})
            }
        }
        composeRule.waitForIdle()
        val off = threadGeometry()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(Key.MoveEnd) }
        composeRule.waitForIdle()
        val on = threadGeometry()
        assertEquals(off.row.left, on.row.left)
        assertEquals(off.row.top, on.row.top)
        assertEquals(off.row.right, on.row.right)
        assertEquals(off.row.bottom, on.row.bottom)
        assertEquals(off.body.left, on.body.left)
        assertEquals(off.body.top, on.body.top)
        assertEquals(on.body.left, on.neighbourBody.left)
    }

    private fun feedGeometry(): FeedGeometry {
        val rows = composeRule.onAllNodesWithTag(PostTags.ROW, useUnmergedTree = true)
        val thumbs = composeRule.onAllNodesWithTag(PostTags.THUMB, useUnmergedTree = true)
        val titles = composeRule.onAllNodesWithTag(FeedTags.TITLE, useUnmergedTree = true)
        return FeedGeometry(
            row = rows[0].getUnclippedBoundsInRoot(),
            thumb = thumbs[0].getUnclippedBoundsInRoot(),
            title = titles[0].getUnclippedBoundsInRoot(),
            neighbourThumb = thumbs[1].getUnclippedBoundsInRoot(),
            neighbourTitle = titles[1].getUnclippedBoundsInRoot(),
        )
    }

    private fun threadGeometry(): ThreadGeometry {
        val body = composeRule.onNodeWithText("Reply 1", substring = false).getUnclippedBoundsInRoot()
        val neighbour = composeRule.onNodeWithText("Reply 2", substring = false).getUnclippedBoundsInRoot()
        val row = composeRule.onNodeWithTag(ThreadTags.post(1), useUnmergedTree = true).getUnclippedBoundsInRoot()
        return ThreadGeometry(row, body, neighbour)
    }

    private fun exercise(
        refresh: String,
        focus: (() -> Unit)?,
        content: @Composable (log: (String) -> Unit, back: () -> Unit) -> Unit,
    ) {
        val log = mutableListOf<String>()
        composeRule.setContent {
            OrbinTheme {
                content({ log += it }, { log += "back" })
            }
        }
        composeRule.waitForIdle()
        val root = composeRule.onNodeWithTag(ShortcutTags.ROOT)
        root.performKeyInput {
            press(Key.J)
            press(Key.K)
        }
        composeRule.waitForIdle()
        assertEquals(emptyList(), log)
        root.performKeyInput { chord(Key.CtrlLeft, Key.R) }
        composeRule.waitForIdle()
        assertEquals(listOf(refresh), log)
        root.performKeyInput { press(Key.Escape) }
        composeRule.waitForIdle()
        assertEquals(listOf(refresh, "back"), log)
        root.performKeyInput { chord(Key.CtrlLeft, Key.L) }
        composeRule.waitForIdle()
        assertEquals(listOf(refresh, "back"), log)
        focus?.invoke()
    }

    private fun boardSearchFocused() {
        composeRule.onNodeWithTag(BoardTags.SEARCH).assertIsFocused()
    }

    private fun searchFieldFocused() {
        composeRule.onNodeWithTag(SearchTags.FIELD).assertIsFocused()
    }

    private fun settingsSearchFocused() {
        composeRule.onNodeWithContentDescription("Search settings").assertIsFocused()
    }
}

private data class ThreadGeometry(
    val row: DpRect,
    val body: DpRect,
    val neighbourBody: DpRect,
)

private data class FeedGeometry(
    val row: DpRect,
    val thumb: DpRect,
    val title: DpRect,
    val neighbourThumb: DpRect,
    val neighbourTitle: DpRect,
)

private val swatch =
    MediaRenderer { _, _ ->
        Box(Modifier.fillMaxSize().background(Color(0xFF7C3AED)))
    }

private fun settingsPage(): SettingsPage {
    val snapshot =
        SettingsSnapshot(
            settings = AppSettings(),
            device = SettingPlatform.ANDROID,
        )
    return SettingsPage(snapshot = snapshot, rows = SettingsCatalog.rows(snapshot))
}

private fun threadPage(): ThreadContent =
    ThreadContent(
        title = "A long thread",
        board = "g",
        posts = List(POSTS) { reply(it + 1L) },
        newCount = 0,
        highlightId = null,
        search = "",
        textSelect = false,
        saved = false,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
    )

private fun reply(id: Long): ThreadPost =
    ThreadPost(
        id = id,
        opening = id == 1L,
        author = "reader",
        time = "1970-01-01 00:00",
        depth = if (id == 1L) 0 else 1,
        originalPoster = id == 1L,
        fresh = false,
        collapsed = false,
        hiddenChildren = 0,
        body = listOf(ThreadRun.Words("Reply $id", ThreadStyle.Plain)),
        plain = "Reply $id",
        media = emptyList(),
        actions = emptyList<ThreadAction>(),
    )

private fun adjacent(
    content: ThreadContent,
    forward: Boolean,
): Long {
    val rows = content.posts
    val index = rows.indexOfFirst { it.id == content.highlightId }
    val next =
        when {
            index < 0 && forward -> 0
            index < 0 -> rows.lastIndex
            forward -> index + 1
            else -> index - 1
        }
    return rows[next].id
}

private const val POSTS = 16
private const val FAR = 12

@OptIn(ExperimentalTestApi::class)
private fun ScreenKeyInjection.press(key: Key) {
    keyDown(key)
    keyUp(key)
}

@OptIn(ExperimentalTestApi::class)
private fun ScreenKeyInjection.chord(
    modifier: Key,
    key: Key,
) {
    keyDown(modifier)
    keyDown(key)
    keyUp(key)
    keyUp(modifier)
}

private typealias ScreenKeyInjection = androidx.compose.ui.test.KeyInjectionScope
