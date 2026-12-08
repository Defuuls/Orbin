package com.orbin.ui.feed

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.state.ScreenState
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
            .onNodeWithTag(FeedTags.tab("recent"))
            .assertHeightIsAtLeast(OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun listMetaPiecesStayOnOneLineAtTheLargestFont() {
        showLarge(FeedLayout.Compact)
        assertMetaPiecesAreWhole()
    }

    @Test
    fun gridMetaPiecesStayOnOneLineAtTheLargestFont() {
        showLarge(FeedLayout.Grid)
        assertMetaPiecesAreWhole()
    }

    @Test
    fun largestFontTabsAreFullyVisibleAfterScroll() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                FeedScreen(
                    state = ScreenState.Content(sample(FeedLayout.Compact, sheet = false)),
                    onIntent = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        listOf("Recent", "Most replies", "Most media").forEach { label ->
            val node = composeRule.onNodeWithText(label)
            node.performScrollTo()
            node.assertIsDisplayed()
            val root = composeRule.onRoot().getBoundsInRoot()
            val bounds = node.getBoundsInRoot()
            assert(bounds.right - bounds.left > 0.dp) { "$label is clipped away" }
            assert(bounds.left >= root.left)
            assert(bounds.right <= root.right + 1.dp)
        }
    }

    @Test
    fun theTabStripStartsAtTheScreenMargin() {
        show(FeedLayout.Compact, mutableListOf())
        val left = composeRule.onNodeWithTag(FeedTags.tab("recent")).getBoundsInRoot().left
        assert(left >= (OrbinMetrics.SCREEN - 1).dp && left <= (OrbinMetrics.SCREEN + 1).dp) {
            "tab strip starts at $left"
        }
    }

    @Test
    fun theSelectedTabDrawsATwoDpVioletUnderline() {
        show(FeedLayout.Compact, mutableListOf())
        val pixels = composeRule.onNodeWithTag(FeedTags.tab("recent")).captureToImage().toPixelMap()
        val rows = violetRows(pixels)
        assert(rows in 1..4) { "selected tab underline was $rows px, expected 2 dp" }
    }

    @Test
    fun layoutAndRefreshIconsUseTextColor() {
        show(FeedLayout.Compact, mutableListOf())
        assertTextInk(composeRule.onNodeWithContentDescription("Layout").captureToImage().toPixelMap())
        assertTextInk(composeRule.onNodeWithContentDescription("Refresh").captureToImage().toPixelMap())
    }

    @Test
    fun theNewPillStaysLeftToRight() {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    FeedScreen(
                        state = ScreenState.Content(sample(FeedLayout.Compact, sheet = false)),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.onNodeWithTag(FeedTags.PILL).assertTextContains("\u206612 new", substring = true)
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

    private fun showLarge(layout: FeedLayout) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                FeedScreen(
                    state = ScreenState.Content(sample(layout, sheet = false)),
                    onIntent = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    private fun assertMetaPiecesAreWhole() {
        listOf(FeedTags.BOARD, FeedTags.REPLIES, FeedTags.AGE).forEach { tag ->
            assertSingleLine(tag)
        }
        assertSingleLine(FeedTags.NEW)
        composeRule.onNodeWithText("+12 new", substring = true, useUnmergedTree = true).assertIsDisplayed()
        assertViolet(
            composeRule.onAllNodesWithTag(FeedTags.BOARD, useUnmergedTree = true)[0].captureToImage().toPixelMap(),
        )
    }

    private fun assertSingleLine(tag: String) {
        val nodes = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
        assert(nodes.fetchSemanticsNodes().isNotEmpty()) { "$tag missing" }
        nodes.fetchSemanticsNodes().forEach { node ->
            val lines = node.config[FeedLineCount]
            assertEquals(1, lines, "$tag wrapped onto $lines lines")
        }
    }
}

private fun assertViolet(pixels: PixelMap) {
    var violet = false
    for (x in 0 until pixels.width) {
        for (y in 0 until pixels.height) {
            if (isViolet(pixels[x, y])) violet = true
        }
    }
    assert(violet) { "board tag was not violetText" }
}

private fun violetRows(pixels: PixelMap): Int {
    var run = 0
    var best = 0
    for (y in 0 until pixels.height) {
        var marked = 0
        for (x in 0 until pixels.width) {
            if (isViolet(pixels[x, y])) marked++
        }
        if (marked > pixels.width / 2) {
            run++
            if (run > best) best = run
        } else {
            run = 0
        }
    }
    return best
}

private fun assertTextInk(pixels: PixelMap) {
    var light = 0
    var violet = 0
    for (x in 0 until pixels.width) {
        for (y in 0 until pixels.height) {
            val color = pixels[x, y]
            if (color.alpha < 0.4f) continue
            if (color.red > 0.75f && color.green > 0.75f && color.blue > 0.85f) light++
            if (isViolet(color)) violet++
        }
    }
    assert(light > 8) { "icon was not color.text" }
    assertEquals(0, violet, "icon used accent.mark")
}

private fun isViolet(color: androidx.compose.ui.graphics.Color): Boolean =
    color.alpha > 0.4f && color.blue > 0.7f && color.red in 0.35f..0.75f && color.green < 0.55f
