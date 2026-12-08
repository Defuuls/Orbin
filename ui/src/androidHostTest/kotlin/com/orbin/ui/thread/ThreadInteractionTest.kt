package com.orbin.ui.thread

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.LayoutDirection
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
import com.orbin.ui.chrome.NewCountTags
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
        composeRule.onNodeWithTag(ThreadTags.rail(2)).assertLeftPositionInRootIsEqualTo(16.dp)
        composeRule.onNodeWithTag(ThreadTags.fresh(2)).assertWidthIsEqualTo(2.dp)
        composeRule.onNodeWithTag(ThreadTags.quote(2, 1)).performClick()
        composeRule
            .onNodeWithTag(NewCountTags.PILL)
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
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
        val user = intents.filter { it !is ThreadIntent.MarkSeen && it !is ThreadIntent.SaveAnchor }
        assertEquals(ThreadIntent.JumpTo(1), user[0])
        assertEquals(ThreadIntent.JumpNext, user[1])
        assertEquals(ThreadIntent.JumpPrevious, user[2])
        assertEquals(ThreadIntent.SetCollapsed(2, collapsed = true), user[3])
        assertEquals(ThreadIntent.OpenMedia(1, 0), user[4])
        assertEquals(ThreadIntent.Close, user[5])
        assertTrue(intents.any { it is ThreadIntent.Drag })
    }

    @Test
    fun railsAndTheDragSignMirrorFromTheRight() {
        val intents = mutableListOf<ThreadIntent>()
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme {
                    ThreadScreen(ScreenState.Content(fixture()), onIntent = { intents += it })
                }
            }
        }
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val rail = composeRule.onNodeWithTag(ThreadTags.rail(2)).getUnclippedBoundsInRoot()
        val edge = composeRule.onNodeWithTag(ThreadTags.fresh(2)).getUnclippedBoundsInRoot()
        assertEquals(16.dp, root.right - rail.right)
        assertEquals(2.dp, rail.right - rail.left)
        assertEquals(26.dp, root.right - edge.right)
        assertEquals(2.dp, edge.right - edge.left)
        composeRule.onNodeWithTag(ThreadTags.post(2)).performTouchInput { swipeLeft() }
        val drag = intents.filterIsInstance<ThreadIntent.Drag>().last()
        assertTrue(drag.offsetDp > 0f, "swipe left is away from the start in RTL: ${drag.offsetDp}")
    }

    @Test
    fun railsAndTheDragSignSitOnTheLeft() {
        val intents = mutableListOf<ThreadIntent>()
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(fixture()), onIntent = { intents += it })
            }
        }
        val rail = composeRule.onNodeWithTag(ThreadTags.rail(2)).getUnclippedBoundsInRoot()
        val edge = composeRule.onNodeWithTag(ThreadTags.fresh(2)).getUnclippedBoundsInRoot()
        assertEquals(16.dp, rail.left)
        assertEquals(2.dp, rail.right - rail.left)
        assertEquals(26.dp, edge.left)
        assertEquals(2.dp, edge.right - edge.left)
        composeRule.onNodeWithTag(ThreadTags.post(2)).performTouchInput { swipeLeft() }
        val drag = intents.filterIsInstance<ThreadIntent.Drag>().last()
        assertTrue(drag.offsetDp < 0f, "swipe left is toward the start in LTR: ${drag.offsetDp}")
    }

    @Test
    fun anRtlSwipeMovesTheRowWithTheFinger() {
        val samples = mutableListOf<Float>()
        threadDragSamples = { samples += it }
        try {
            composeRule.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    OrbinTheme {
                        ThreadScreen(ScreenState.Content(fixture()), onIntent = {})
                    }
                }
            }
            composeRule.onNodeWithTag(ThreadTags.post(2)).performTouchInput { swipeLeft() }
        } finally {
            threadDragSamples = null
        }
        assertTrue(samples.isNotEmpty(), "the drag never sampled")
        assertTrue(samples.last() < 0f, "the finger moved left, so the offset moves left: ${samples.last()}")
    }

    @Test
    fun aCoveredThumbnailDoesNotRequestItsImageUntilRevealed() {
        var revealed by mutableStateOf(false)
        composeRule.setContent {
            OrbinTheme {
                val content = fixture(spoilerRevealed = revealed)
                ThreadScreen(
                    ScreenState.Content(content.copy(posts = listOf(content.posts[1]))),
                    onIntent = { intent ->
                        if (intent is ThreadIntent.RevealMedia) revealed = true
                    },
                )
            }
        }
        val thumb = composeRule.onNodeWithTag(ThreadTags.media(2, 1))
        thumb.assertExists()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        thumb.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertExists()
    }

    @Test
    fun aDeadQuoteIsNotAButtonAndADeepReplyLinksToItsParent() {
        val intents = mutableListOf<ThreadIntent>()
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(depthFixture()), onIntent = { intents += it })
            }
        }
        composeRule.onNodeWithContentDescription("Quote of post 99, not in this thread").assertExists()
        composeRule.onNodeWithTag(ThreadTags.rail(8)).assertLeftPositionInRootIsEqualTo(52.dp)
        composeRule.onNodeWithText(">>4", substring = true).performClick()
        val user = intents.filter { it !is ThreadIntent.MarkSeen && it !is ThreadIntent.SaveAnchor }
        assertEquals(ThreadIntent.JumpTo(4), user.last())
    }

    @Test
    fun theJumpPillIsAbsentOnAFirstVisit() {
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(firstVisitFixture()), onIntent = {})
            }
        }
        composeRule.onNodeWithText("0 new").assertDoesNotExist()
        composeRule.onNodeWithTag(NewCountTags.PILL).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.JUMP_PREVIOUS).assertExists()
    }

    @Test
    fun theNewCountReaderReportsUnseenReplies() {
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(fixture()), onIntent = {})
            }
        }
        assertEquals("1 new", readNewCount())
    }

    private fun readNewCount(): String =
        composeRule
            .onNodeWithTag(NewCountTags.PILL)
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .single()
}

private fun firstVisitFixture(): ThreadContent =
    fixture().copy(
        posts = fixture().posts.map { it.copy(fresh = false) },
        newCount = 0,
        highlightId = null,
    )

private fun depthFixture(): ThreadContent =
    fixture().copy(
        posts =
            listOf(
                fixture().posts.first().copy(
                    body = listOf(ThreadRun.Quote(postId = 99, label = ">>99", reachable = false)),
                    plain = ">>99",
                    media = emptyList(),
                ),
                fixture().posts[1].copy(
                    id = 8,
                    depth = 20,
                    parentId = 4,
                    fresh = false,
                    body = listOf(ThreadRun.Words("Deep.", ThreadStyle.Plain)),
                    plain = "Deep.",
                    media = emptyList(),
                ),
            ),
        newCount = 0,
    )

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
