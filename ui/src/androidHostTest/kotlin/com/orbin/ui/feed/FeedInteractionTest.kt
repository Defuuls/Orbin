package com.orbin.ui.feed

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.media.MediaTags
import com.orbin.ui.post.PostTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1400dp-mdpi")
class FeedInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listThumbIsTheSpecSizeAndAVideoTapPlays() {
        val intents = mutableListOf<FeedIntent>()
        show(FeedLayout.Compact, intents)
        composeRule.onAllNodesWithTag(PostTags.THUMB)[0].assertWidthIsEqualTo(OrbinMetrics.LIST_THUMB_SIZE.dp)
        composeRule.onAllNodesWithTag(PostTags.ROW)[0].assertHeightIsAtLeast(OrbinMetrics.ROW_LIST_MIN.dp)
        composeRule.onAllNodesWithTag(PostTags.THUMB)[0].performClick()
        assert(intents.last() is FeedIntent.PlayPost)
    }

    @Test
    fun spoilerDoesNotRequestTheImageUntilRevealed() {
        val intents = mutableListOf<FeedIntent>()
        show(FeedLayout.Card, intents)
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true).performClick()
        assert(intents.last() is FeedIntent.RevealMedia)
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun tappingACardOpensThePost() {
        val intents = mutableListOf<FeedIntent>()
        show(FeedLayout.Card, intents)
        composeRule.onAllNodesWithTag(FeedTags.CARD_ITEM)[0].performClick()
        assert(intents.last() is FeedIntent.OpenPost)
    }

    @Test
    fun sortTabHitAreaIsAtLeastTheTouchTarget() {
        show(FeedLayout.Card, mutableListOf())
        composeRule
            .onNodeWithTag(ChromeTags.tab("recent"))
            .assertHeightIsAtLeast(OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun layoutSheetNamesHomeAndHidesImmersive() {
        show(FeedLayout.Card, mutableListOf(), sheet = true)
        composeRule.onNodeWithText("Layout for Home").assertIsDisplayed()
        composeRule.onAllNodesWithText("Immersive").assertCountEquals(0)
    }

    @Test
    fun refreshButtonSendsRefresh() {
        val intents = mutableListOf<FeedIntent>()
        show(FeedLayout.Compact, intents)
        composeRule.onNodeWithText("Most replies").performClick()
        composeRule.onNodeWithContentDescription("Refresh").performClick()
        assertEquals(
            listOf(
                FeedIntent.SetSort(com.orbin.presentation.feed.FeedSortChoice.Replies),
                FeedIntent.Refresh,
            ),
            intents,
        )
    }

    private fun show(
        layout: FeedLayout,
        intents: MutableList<FeedIntent>,
        sheet: Boolean = false,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                FeedScreen(
                    state = ScreenState.Content(sample(layout, sheet = sheet)),
                    onIntent = { intents += it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
