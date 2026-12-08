package com.orbin.ui.thread

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadAction
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadMedia
import com.orbin.presentation.thread.ThreadMediaKind
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.media.MediaTags
import com.orbin.ui.theme.OrbinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1200dp-mdpi")
class ThreadInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun quoteJumpButtonSwipeAndActionsAreReachable() {
        val intents = mutableListOf<ThreadIntent>()
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(fixture()), onIntent = { intents += it })
            }
        }
        composeRule.onNodeWithText("OP").assertExists()
        composeRule.onNodeWithText("NEW").assertExists()
        composeRule.onNodeWithTag(ThreadTags.rail(2)).assertWidthIsEqualTo(2.dp)
        composeRule.onNodeWithTag(ThreadTags.fresh(2)).assertWidthIsEqualTo(2.dp)
        composeRule.onNodeWithTag(ThreadTags.quote(2, 1)).performClick()
        composeRule.onNodeWithTag(ThreadTags.JUMP_NEXT).performClick()
        composeRule.onNodeWithTag(ThreadTags.JUMP_PREVIOUS).performClick()
        composeRule.onNodeWithTag(ThreadTags.action(2, ThreadAction.Collapse.name)).performClick()
        composeRule.onNodeWithTag(ThreadTags.media(1, 0)).performClick()
        composeRule.onNodeWithTag(ThreadTags.BACK).performClick()
        composeRule.onNodeWithTag(ThreadTags.post(2)).performTouchInput { swipeLeft() }
        val custom =
            composeRule
                .onNodeWithTag(ThreadTags.post(2))
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
        assertTrue(custom.any { it.label == "Collapse" && it.action() })
        assertEquals(ThreadIntent.JumpTo(1), intents[0])
        assertEquals(ThreadIntent.JumpNext, intents[1])
        assertEquals(ThreadIntent.JumpPrevious, intents[2])
        assertEquals(ThreadIntent.SetCollapsed(2, collapsed = true), intents[3])
        assertEquals(ThreadIntent.OpenMedia(1, 0), intents[4])
        assertEquals(ThreadIntent.Close, intents[5])
        assertTrue(intents.any { it is ThreadIntent.Drag })
    }

    @Test
    fun aCoveredThumbnailDoesNotRequestItsImageUntilRevealed() {
        var revealed by mutableStateOf(false)
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(
                    ScreenState.Content(fixture(spoilerRevealed = revealed)),
                    onIntent = { intent ->
                        if (intent is ThreadIntent.RevealMedia) revealed = true
                    },
                )
            }
        }
        composeRule.onNodeWithTag(MediaTags.REQUEST).assertDoesNotExist()
        composeRule.onNodeWithTag(MediaTags.SPOILER).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(MediaTags.REQUEST).assertExists()
    }
}

private fun fixture(spoilerRevealed: Boolean = false): ThreadContent =
    ThreadContent(
        title = "Kettles",
        board = "g",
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
                    body = listOf(ThreadRun.Words("Opening.", ThreadStyle.Plain)),
                    plain = "Opening.",
                    media =
                        listOf(
                            ThreadMedia(
                                viewerIndex = 0,
                                width = 64,
                                height = 64,
                                kind = ThreadMediaKind.Video,
                                spoiler = false,
                                revealed = true,
                                description = "clip",
                                url = "https://example.test/clip",
                            ),
                        ),
                    actions = listOf(ThreadAction.Save),
                ),
                ThreadPost(
                    id = 2,
                    opening = false,
                    author = "reader",
                    time = "1970-01-01 00:05",
                    depth = 1,
                    originalPoster = false,
                    fresh = true,
                    collapsed = false,
                    hiddenChildren = 0,
                    body = listOf(ThreadRun.Quote(1, ">>1", reachable = true)),
                    plain = ">>1",
                    media =
                        listOf(
                            ThreadMedia(
                                viewerIndex = 1,
                                width = 64,
                                height = 64,
                                kind = ThreadMediaKind.Still,
                                spoiler = true,
                                revealed = spoilerRevealed,
                                description = "covered",
                                url = "https://example.test/covered",
                            ),
                        ),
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
