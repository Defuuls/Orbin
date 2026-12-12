package com.orbin.ui.feed

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.chrome.NewCountTags
import com.orbin.ui.chrome.OrbinTabSpec
import com.orbin.ui.chrome.OrbinTabs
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
        composeRule
            .onAllNodesWithTag(PostTags.THUMB, useUnmergedTree = true)[0]
            .assertWidthIsEqualTo(OrbinMetrics.LIST_THUMB_SIZE.dp)
        composeRule.onAllNodesWithTag(PostTags.ROW)[0].assertHeightIsAtLeast(OrbinMetrics.ROW_LIST_MIN.dp)
        composeRule.onAllNodesWithTag(PostTags.THUMB, useUnmergedTree = true)[0].performClick()
        assert(intents.last() is FeedIntent.PlayPost)
    }

    @Test
    fun spoilerDoesNotRequestTheImageUntilRevealed() {
        val intents = mutableListOf<FeedIntent>()
        val base = sample(FeedLayout.Card, sheet = false)
        val spoilerFirst = base.copy(posts = kotlinx.collections.immutable.persistentListOf(base.posts[1]))
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                FeedScreen(
                    state = ScreenState.Content(spoilerFirst),
                    onIntent = { intents += it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true).performClick()
        assert(intents.last() is FeedIntent.RevealMedia)
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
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
    fun cardMetaPiecesDoNotOverflowAtTheLargestFont() {
        showLarge(FeedLayout.Card)
        listOf(FeedTags.BOARD, FeedTags.AGE).forEach { assertSingleLine(it) }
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
    fun theFirstLabelStartsAtTheScreenMargin() {
        show(FeedLayout.Compact, mutableListOf())
        val left = composeRule.onNodeWithText("Recent", useUnmergedTree = true).getBoundsInRoot().left
        assertNear(left, OrbinMetrics.SCREEN.dp, "first label")
    }

    @Test
    fun normalTabLabelsAreSixteenApartAndHitsMeet() {
        show(FeedLayout.Compact, mutableListOf())
        val recent = composeRule.onNodeWithText("Recent", useUnmergedTree = true).getBoundsInRoot()
        val replies = composeRule.onNodeWithText("Most replies", useUnmergedTree = true).getBoundsInRoot()
        assertNear(replies.left - recent.right, OrbinMetrics.SCREEN.dp, "label gap")
        val hitRecent = composeRule.onNodeWithTag(ChromeTags.tab("recent")).getBoundsInRoot()
        val hitReplies = composeRule.onNodeWithTag(ChromeTags.tab("replies")).getBoundsInRoot()
        val hitMedia = composeRule.onNodeWithTag(ChromeTags.tab("media")).getBoundsInRoot()
        assertNear(hitReplies.left - hitRecent.right, 0.dp, "hit join")
        assertNear(hitMedia.left - hitReplies.right, 0.dp, "hit join")
        listOf(hitRecent, hitReplies, hitMedia).forEach { hit ->
            assert(hit.right - hit.left >= OrbinMetrics.TOUCH_ANDROID.dp) { "hit was ${hit.right - hit.left}" }
        }
    }

    @Test
    fun aShortLabelHitGrowsToTheTouchTarget() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinTabs(
                    tabs = listOf(OrbinTabSpec("short", "No"), OrbinTabSpec("next", "Recent")),
                    selectedId = "next",
                    onSelect = {},
                )
            }
        }
        val label = composeRule.onNodeWithTag(ChromeTags.tabLabel("short"), useUnmergedTree = true).getBoundsInRoot()
        val hit = composeRule.onNodeWithTag(ChromeTags.tab("short"), useUnmergedTree = true).getBoundsInRoot()
        val next = composeRule.onNodeWithTag(ChromeTags.tab("next"), useUnmergedTree = true).getBoundsInRoot()
        assert(label.right - label.left < OrbinMetrics.BLOCK.dp) { "fixture label was not narrow" }
        assertNear(hit.right - hit.left, OrbinMetrics.TOUCH_ANDROID.dp, "short hit")
        assertNear(next.left - hit.right, 0.dp, "short hit join")
        val extra = ((hit.right - hit.left) - (label.right - label.left)) / 2 - OrbinMetrics.TIGHT.dp
        val nextLabel =
            composeRule
                .onNodeWithTag(ChromeTags.tabLabel("next"), useUnmergedTree = true)
                .getBoundsInRoot()
        assertNear(nextLabel.left - label.right, OrbinMetrics.SCREEN.dp + extra, "grown gap")
    }

    @Test
    fun theSelectedTabDrawsATwoDpVioletUnderline() {
        show(FeedLayout.Compact, mutableListOf())
        val label =
            composeRule
                .onNodeWithTag(ChromeTags.tabLabel("recent"), useUnmergedTree = true)
                .getBoundsInRoot()
        val line =
            composeRule
                .onNodeWithTag(
                    ChromeTags.tabUnderline("recent"),
                    useUnmergedTree = true,
                ).getBoundsInRoot()
        assertNear(line.right - line.left, label.right - label.left, "underline width")
        assertNear(line.bottom - line.top, OrbinMetrics.TAB_INDICATOR.dp, "underline height")
    }

    @Test
    fun layoutAndRefreshIconsUseTextColor() {
        show(FeedLayout.Compact, mutableListOf())
        assertTextInk(composeRule.onNodeWithContentDescription("Layout").captureToImage().toPixelMap())
        assertTextInk(composeRule.onNodeWithContentDescription("Refresh").captureToImage().toPixelMap())
    }

    @Test
    fun listNewMarksAndTimesStayLeftToRight() {
        assertMarksAndTimesStayLeftToRight(FeedLayout.Compact)
    }

    @Test
    fun gridNewMarksAndTimesStayLeftToRight() {
        assertMarksAndTimesStayLeftToRight(FeedLayout.Grid)
    }

    @Test
    fun contentUsesContentDirectionAndIsolatesEmbeds() {
        showRtlContent()
        val latin = textLayout("Latin title")
        val arabic = textLayout("موضوع")
        val hebrew = textLayout("דיון")
        listOf(latin, arabic, hebrew).forEach { layout ->
            assertTrue(layout.layoutInput.style.textDirection == TextDirection.Content)
        }
        val latinBounds =
            composeRule
                .onNodeWithText("Latin title", substring = true, useUnmergedTree = true)
                .getBoundsInRoot()
        val latinInkLeft = latinBounds.left + with(composeRule.density) { latin.getLineLeft(0).toDp() }
        val latinInkRight = latinBounds.left + with(composeRule.density) { latin.getLineRight(0).toDp() }
        assertNear(latinInkLeft, OrbinMetrics.SCREEN.dp, "Latin line left")
        assert(latinInkRight > latinInkLeft) { "Latin line right was $latinInkRight" }
        for (line in 0 until arabic.lineCount) {
            assertNearPx(arabic.getLineRight(line), arabic.size.width.toFloat(), "Arabic line $line right")
            assert(arabic.getLineLeft(line) < arabic.getLineRight(line)) {
                "Arabic line $line left was ${arabic.getLineLeft(line)}"
            }
        }
        for (line in 0 until hebrew.lineCount) {
            assertNearPx(hebrew.getLineRight(line), hebrew.size.width.toFloat(), "Hebrew line $line right")
        }
        val hebrewText = hebrew.layoutInput.text.text
        assertTrue(hebrewText.contains("\u2066https://example.com/orbin\u2069"))
        assertTrue(hebrewText.contains("\u2066>>42\u2069"))
        assertFalse(hebrewText.startsWith("\u2066"))
        val home = textLayout("Home")
        assertTrue(home.layoutInput.style.textDirection != TextDirection.Content)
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
        composeRule.onNodeWithTag(NewCountTags.PILL).assertTextContains("\u206612\u2069 new", substring = true)
    }

    @Test
    fun layoutSheetNamesHomeAndShowsImmersive() {
        show(FeedLayout.Card, mutableListOf(), sheet = true)
        composeRule.onNodeWithText("Layout for Home").assertIsDisplayed()
        composeRule.onNodeWithText("Immersive").assertIsDisplayed()
    }

    @Test
    fun layoutSheetHidesImmersiveWhenFlagIsOff() {
        show(FeedLayout.Card, mutableListOf(), sheet = true, showImmersive = false)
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
        showImmersive: Boolean = com.orbin.presentation.flags.ScreenFlags.IMMERSIVE,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                FeedScreen(
                    state = ScreenState.Content(sample(layout, sheet = sheet)),
                    onIntent = { intents += it },
                    modifier = Modifier.fillMaxSize(),
                    showImmersive = showImmersive,
                )
            }
        }
    }

    private fun assertMarksAndTimesStayLeftToRight(layout: FeedLayout) {
        showRtl(layout)
        val marks =
            composeRule
                .onAllNodesWithTag(NewCountTags.META, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .map { textOf(it) }
        val times =
            composeRule
                .onAllNodesWithTag(FeedTags.AGE, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .map { textOf(it) }
        assertTrue(marks.contains("\u2066+12\u2069 new"))
        assertTrue(times.contains("\u20662h\u2069"))
        marks.forEach { value -> assertTrue(value.contains("\u2066") && value.contains("\u2069"), value) }
        times.forEach { value ->
            assertTrue(value.startsWith("\u2066") && value.endsWith("\u2069"), value)
        }
    }

    private fun showRtl(layout: FeedLayout) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    FeedScreen(
                        state = ScreenState.Content(sample(layout, sheet = false)),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    private fun showRtlContent() {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    FeedScreen(
                        state = ScreenState.Content(rtlMixed()),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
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

    private fun textLayout(sample: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(sample, substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private fun assertMetaPiecesAreWhole() {
        listOf(FeedTags.BOARD, FeedTags.REPLIES, FeedTags.AGE).forEach { tag ->
            assertSingleLine(tag)
        }
        composeRule
            .onAllNodesWithTag(NewCountTags.META, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { textOf(it) }
            .also { marks -> assertTrue(marks.contains("\u2066+12\u2069 new")) }
        assertViolet(
            composeRule.onAllNodesWithTag(FeedTags.BOARD, useUnmergedTree = true)[0].captureToImage().toPixelMap(),
        )
    }

    private fun assertSingleLine(tag: String) {
        val nodes = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
        val count = nodes.fetchSemanticsNodes().size
        assert(count > 0) { "$tag missing" }
        for (index in 0 until count) {
            val layouts = mutableListOf<TextLayoutResult>()
            nodes[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assert(layout.lineCount == 1) { "$tag wrapped onto ${layout.lineCount} lines" }
            assert(!layout.didOverflowWidth) { "$tag is wider than its slot" }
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

private fun textOf(node: androidx.compose.ui.semantics.SemanticsNode): String =
    node.config
        .getOrNull(SemanticsProperties.Text)
        .orEmpty()
        .joinToString { it.text }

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

private fun assertNearPx(
    actual: Float,
    expected: Float,
    what: String,
) {
    assert(kotlin.math.abs(actual - expected) <= 1f) { "$what was $actual, expected $expected" }
}

private fun assertNear(
    actual: androidx.compose.ui.unit.Dp,
    expected: androidx.compose.ui.unit.Dp,
    what: String,
) {
    val delta = kotlin.math.abs(actual.value - expected.value)
    assert(delta <= 1f) { "$what was $actual, expected $expected" }
}

private fun isViolet(color: androidx.compose.ui.graphics.Color): Boolean =
    color.alpha > 0.4f && color.blue > 0.7f && color.red in 0.35f..0.75f && color.green < 0.55f
