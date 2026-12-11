package com.orbin.ui.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.INLINE_VIDEO_SETTLE_MILLIS
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadFileKindFilter
import com.orbin.presentation.thread.ThreadFileTile
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadMedia
import com.orbin.presentation.thread.ThreadMediaKind
import com.orbin.presentation.thread.ThreadPane
import com.orbin.presentation.thread.ThreadPlayback
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.inlineVideoId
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
class ThreadWiringTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun filesReplacesTheReplyListAndACoveredFileDoesNotRequestItsImage() {
        val opened = mutableListOf<ThreadIntent.OpenMedia>()
        var content by mutableStateOf(filesContent())
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(content), onIntent = { intent ->
                    when (intent) {
                        is ThreadIntent.SetPane -> content = content.copy(pane = intent.pane)
                        is ThreadIntent.SetFileFilter -> content = content.copy(fileFilter = intent.filter)
                        is ThreadIntent.RevealMedia ->
                            content =
                                content.copy(
                                    files =
                                        content.files.map { tile ->
                                            if (tile.viewerIndex == intent.viewerIndex) {
                                                tile.copy(revealed = true)
                                            } else {
                                                tile
                                            }
                                        },
                                )
                        is ThreadIntent.OpenMedia -> opened += intent
                        else -> Unit
                    }
                })
            }
        }
        composeRule.onNodeWithTag(ThreadTags.LIST).assertExists()
        composeRule.onNodeWithContentDescription("More").performClick()
        composeRule.onNodeWithText("Files").performClick()
        composeRule.onNodeWithTag(ThreadTags.FILES).assertExists()
        composeRule.onNodeWithTag(ThreadTags.LIST).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.file(0)).assertExists()
        composeRule.onNodeWithTag(ThreadTags.file(1)).assertExists()
        val filters = composeRule.onNodeWithTag(ThreadTags.FILE_FILTERS).getUnclippedBoundsInRoot()
        val tile = composeRule.onNodeWithTag(ThreadTags.file(0)).getUnclippedBoundsInRoot()
        assertTrue(filters.bottom <= tile.top, "filters sit above the thumbnails")
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(2)
        composeRule.onNodeWithTag(ThreadTags.file(1)).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(3)
        composeRule.onNodeWithTag(ThreadTags.filter(ThreadFileKindFilter.Video.name)).performClick()
        composeRule.onNodeWithTag(ThreadTags.file(0)).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.file(1)).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.file(2)).assertExists().performClick()
        assertEquals(ThreadIntent.OpenMedia(1, 2), opened.single())
        composeRule.onNodeWithContentDescription("More").performClick()
        composeRule.onNodeWithText("Posts").performClick()
        composeRule.onNodeWithTag(ThreadTags.LIST).assertExists()
    }

    @Test
    fun anEmptyFilterSaysThereAreNoFiles() {
        val onlyStill = listOf(tile(0, ThreadMediaKind.Still, spoiler = false))
        var content by mutableStateOf(filesContent().copy(pane = ThreadPane.Files, files = onlyStill))
        composeRule.setContent {
            OrbinTheme {
                ThreadScreen(ScreenState.Content(content), onIntent = { intent ->
                    if (intent is ThreadIntent.SetFileFilter) content = content.copy(fileFilter = intent.filter)
                })
            }
        }
        composeRule.onNodeWithTag(ThreadTags.filter(ThreadFileKindFilter.Gif.name)).performClick()
        composeRule.onNodeWithText("No files").assertExists()
    }

    @Test
    fun oneHttpsVideoPlaysAfterItSettlesAndASpoilerDoesNotUntilItIsRevealed() {
        var revealed by mutableStateOf(false)
        composeRule.setContent {
            OrbinTheme {
                CompositionLocalProvider(LocalInlineVideo provides recordingPlayer()) {
                    ThreadScreen(
                        ScreenState.Content(
                            postsContent(
                                video(id = 1, index = 0, spoiler = false, revealed = true),
                                video(id = 2, index = 1, spoiler = true, revealed = revealed),
                            ),
                        ),
                        onIntent = { intent ->
                            if (intent is ThreadIntent.RevealMedia) revealed = true
                        },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(INLINE_VIDEO_SETTLE_MILLIS)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(ThreadTags.PLAYER).assertCountEquals(1)
        composeRule.onNodeWithTag(ThreadTags.play(inlineVideoId(2, 1))).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.media(2, 1)).assertExists()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag(ThreadTags.media(2, 1)).performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(INLINE_VIDEO_SETTLE_MILLIS)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(ThreadTags.PLAYER).assertCountEquals(1)
    }

    @Test
    fun autoplayOffWaitsForPlayAndAnHttpVideoNeverStartsInline() {
        val opened = mutableListOf<ThreadIntent>()
        composeRule.setContent {
            OrbinTheme {
                CompositionLocalProvider(LocalInlineVideo provides recordingPlayer()) {
                    ThreadScreen(
                        ScreenState.Content(
                            postsContent(
                                video(id = 1, index = 0, spoiler = false, revealed = true),
                                video(
                                    id = 3,
                                    index = 1,
                                    spoiler = false,
                                    revealed = true,
                                    url = "http://example.test/clip.webm",
                                ),
                                playback = ThreadPlayback(autoplay = false),
                            ),
                        ),
                        onIntent = { opened += it },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(INLINE_VIDEO_SETTLE_MILLIS)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ThreadTags.PLAYER).assertDoesNotExist()
        composeRule.onNodeWithTag(ThreadTags.play(inlineVideoId(1, 0))).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(ThreadTags.PLAYER).assertCountEquals(1)
        composeRule.onNodeWithTag(ThreadTags.media(3, 1)).performClick()
        assertTrue(opened.any { it == ThreadIntent.OpenMedia(3, 1) })
        composeRule.onAllNodesWithTag(ThreadTags.PLAYER).assertCountEquals(1)
    }

    private fun recordingPlayer(): InlineVideoSurface =
        InlineVideoSurface {
            Box(Modifier.fillMaxSize().testTag("inline-surface"))
        }
}

private fun filesContent(): ThreadContent =
    postsContent(
        video(id = 1, index = 0, spoiler = false, revealed = true, kind = ThreadMediaKind.Still),
    ).copy(
        files =
            listOf(
                tile(0, ThreadMediaKind.Still, spoiler = false),
                tile(1, ThreadMediaKind.Gif, spoiler = true),
                tile(2, ThreadMediaKind.Video, spoiler = false),
            ),
    )

private fun postsContent(
    first: ThreadPost,
    second: ThreadPost? = null,
    playback: ThreadPlayback = ThreadPlayback(),
): ThreadContent =
    ThreadContent(
        title = "Kettles",
        board = "g",
        posts = listOfNotNull(first, second),
        newCount = 0,
        highlightId = null,
        search = "",
        textSelect = false,
        saved = false,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
        playback = playback,
    )

private fun video(
    id: Long,
    index: Int,
    spoiler: Boolean,
    revealed: Boolean,
    url: String = "https://example.test/$index.webm",
    kind: ThreadMediaKind = ThreadMediaKind.Video,
): ThreadPost =
    ThreadPost(
        id = id,
        opening = id == 1L,
        author = "op",
        time = "1970-01-01 00:00",
        depth = if (id == 1L) 0 else 1,
        originalPoster = id == 1L,
        fresh = false,
        collapsed = false,
        hiddenChildren = 0,
        body = emptyList(),
        plain = "",
        media =
            listOf(
                ThreadMedia(
                    viewerIndex = index,
                    width = 64,
                    height = 64,
                    kind = kind,
                    spoiler = spoiler,
                    revealed = revealed,
                    description = "clip",
                    url = url,
                ),
            ),
        actions = emptyList(),
    )

private fun tile(
    index: Int,
    kind: ThreadMediaKind,
    spoiler: Boolean,
) = ThreadFileTile(
    postId = 1,
    viewerIndex = index,
    width = 80,
    height = 80,
    kind = kind,
    spoiler = spoiler,
    revealed = !spoiler,
    description = "file",
    url = "https://example.test/$index",
)
