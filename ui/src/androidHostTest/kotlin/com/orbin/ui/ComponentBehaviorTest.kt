package com.orbin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.media.MediaTags
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.post.ReplyRow
import com.orbin.ui.post.ReplySummary
import com.orbin.ui.post.ReplyTags
import com.orbin.ui.theme.OrbinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS")
class MediaImageRequestTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun spoilerIssuesNoImageRequestBeforeTap() {
        var revealed by mutableStateOf(false)
        var requests = 0
        val renderer =
            MediaRenderer {
                requests += 1
                Box(Modifier.fillMaxSize())
            }
        composeRule.setContent {
            OrbinTheme {
                MediaImage(
                    media =
                        MediaVisual(
                            width = 16,
                            height = 9,
                            kind = MediaKind.Still,
                            spoiler = true,
                            description = "hidden",
                        ),
                    revealed = revealed,
                    onReveal = { revealed = true },
                    onRetry = {},
                    modifier = Modifier.width(120.dp),
                    renderer = renderer,
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, requests)
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue(requests > 0)
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(1)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS")
class ReplyRowLabelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun newLabelIsVisibleText() {
        composeRule.setContent {
            OrbinTheme {
                ReplyRow(
                    ReplySummary(
                        author = "anon",
                        body = "hello",
                        time = "1h",
                        depth = 1,
                        originalPoster = true,
                        fresh = true,
                    ),
                )
            }
        }
        composeRule.onNodeWithText("NEW").assertIsDisplayed()
        composeRule.onNodeWithText("OP").assertIsDisplayed()
        composeRule.onNodeWithTag(ReplyTags.FRESH).assertIsDisplayed()
    }
}
