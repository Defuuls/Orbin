package com.orbin.ui.search

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.search.SavedQuery
import com.orbin.presentation.search.SearchContent
import com.orbin.presentation.search.SearchHit
import com.orbin.presentation.search.SearchIntent
import com.orbin.presentation.search.SearchResultsPhase
import com.orbin.presentation.search.SearchTab
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.media.MediaTags
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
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
@Config(sdk = [35], qualifiers = "en-rUS-mdpi")
class SearchInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fieldIs44AndItsHitAreaMeetsTheAndroidMinimum() {
        show(idle())
        val field = composeRule.onNodeWithTag(SearchTags.FIELD).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.FIELD.dp, field.bottom - field.top)
        val target = composeRule.onNodeWithTag(SearchTags.FIELD_TARGET).getUnclippedBoundsInRoot()
        assertTrue(target.tallAtLeast(OrbinMetrics.TOUCH_ANDROID.dp))
    }

    @Test
    fun tabsAre40AndTheirHitAreaMeetsTheAndroidMinimum() {
        show(idle())
        val visual =
            composeRule
                .onNodeWithTag(ChromeTags.tabVisual("RESULTS"), useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.TABS.dp, visual.bottom - visual.top)
        val tab = composeRule.onNodeWithTag(ChromeTags.tab("RESULTS")).getUnclippedBoundsInRoot()
        assertTrue(tab.tallAtLeast(OrbinMetrics.TOUCH_ANDROID.dp))
    }

    @Test
    fun typingSubmitTabAndResultSendIntents() {
        val intents = mutableListOf<SearchIntent>()
        show(withHits()) { intents += it }
        composeRule.onNodeWithTag(SearchTags.FIELD).performTextInput("cat")
        composeRule.onNodeWithTag(SearchTags.FIELD).performImeAction()
        composeRule.onNodeWithText("Saved searches").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onAllNodesWithTag(SearchTags.RESULT)[0].performClick()
        assertEquals(
            listOf("QueryChanged", "Submit", "TabSelected", "HitOpened"),
            intents.map { it::class.simpleName },
        )
    }

    @Test
    fun imeSearchRunsAndClearEmptiesTheField() {
        var query by mutableStateOf("example")
        val intents = mutableListOf<SearchIntent>()
        composeRule.setContent {
            OrbinTheme {
                SearchScreen(
                    state = ScreenState.Content(SearchContent(query = query, phase = SearchResultsPhase.IDLE)),
                    onIntent = { intent ->
                        intents += intent
                        when (intent) {
                            is SearchIntent.QueryChanged -> query = intent.text
                            SearchIntent.ClearQuery -> query = ""
                            else -> Unit
                        }
                    },
                )
            }
        }
        composeRule.onNodeWithTag(SearchTags.FIELD).performImeAction()
        assertTrue(intents.contains(SearchIntent.Submit))
        composeRule.onNodeWithTag(SearchTags.CLEAR).performClick()
        composeRule.waitForIdle()
        val text =
            composeRule
                .onNodeWithTag(SearchTags.FIELD)
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.EditableText)
                ?.text
        assertEquals("", text)
        assertTrue(composeRule.onAllNodesWithTag(SearchTags.CLEAR).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun retrySendsRetryAndTheErrorIsAnnounced() {
        val intents = mutableListOf<SearchIntent>()
        show(failed()) { intents += it }
        composeRule.onNodeWithText("Try again").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("No connection", substring = true).assertIsDisplayed()
        assertEquals(SearchIntent.Retry, intents.single())
    }

    @Test
    fun noMatchesUsesTheSheetCopy() {
        show(ScreenState.Content(SearchContent(query = "example", phase = SearchResultsPhase.NO_MATCHES)))
        composeRule.onNodeWithText("No matches").assertIsDisplayed()
        composeRule.onNodeWithText("Try another word in the boards you follow.").assertIsDisplayed()
    }

    @Test
    fun aSpoilerCoverDoesNotRequestTheImage() {
        show(withHits())
        composeRule.onNodeWithTag(SearchTags.SPOILER).assertIsDisplayed()
        val requested =
            composeRule
                .onAllNodes(hasTestTag(MediaTags.REQUEST) and hasAnyAncestor(hasTestTag(SearchTags.SPOILER)))
                .fetchSemanticsNodes()
        assertTrue(requested.isEmpty())
    }

    @Test
    fun everyTabIsDisplayedWithWidth() {
        show(idle())
        SearchTab.entries.forEach { tab ->
            val node = composeRule.onNodeWithTag(ChromeTags.tab(tab.name))
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(bounds.right - bounds.left > 0.dp)
        }
    }

    @Test
    fun everyTabIsFullyVisibleAtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(textScale = 2f) {
                SearchScreen(
                    state = ScreenState.Content(SearchContent()),
                    onIntent = {},
                    modifier = Modifier.width(390.dp),
                )
            }
        }
        val selected = composeRule.onNodeWithTag(ChromeTags.tab(SearchTab.RESULTS.name))
        assertFullyVisible(selected)
        composeRule.onNodeWithText("Results").assertIsDisplayed()
        SearchTab.entries.forEach { tab ->
            val node = composeRule.onNodeWithTag(ChromeTags.tab(tab.name))
            node.performScrollTo()
            assertFullyVisible(node)
        }
        composeRule.onNodeWithText("History").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w390dp-h800dp-mdpi")
    fun freshCountWrapsBelowTheFileCountAtTheLargestFont() {
        var live = Color.Unspecified
        composeRule.setContent {
            OrbinTheme(textScale = 2f) {
                live = LocalScheme.current.live
                SearchScreen(
                    state =
                        withHits().let { hits ->
                            val row =
                                SearchHit(
                                    id = "wrap",
                                    providerId = "fourchan",
                                    providerLabel = "4chan",
                                    board = "wsg",
                                    thread = 1,
                                    post = 1,
                                    title = "A longer title",
                                    snippet = "",
                                    thumbnailUrl = null,
                                    time = "6h",
                                    replies = 120,
                                    files = 30,
                                    freshCount = 4,
                                )
                            hits.copy(data = hits.data.copy(rows = listOf(row), matches = listOf(row)))
                        },
                    onIntent = {},
                    modifier = Modifier.width(390.dp),
                )
            }
        }
        val filesNode = composeRule.onNodeWithText("\u206630 files\u2069", useUnmergedTree = true)
        val freshNode = composeRule.onNodeWithText("\u2066+4\u2069 new", useUnmergedTree = true)
        val boardNode = composeRule.onNodeWithText("/wsg/", useUnmergedTree = true)
        listOf(filesNode, freshNode, boardNode).forEach { node ->
            val visible = node.getBoundsInRoot()
            val full = node.getUnclippedBoundsInRoot()
            assertEquals(full.right - full.left, visible.right - visible.left, "clipped: $full vs $visible")
        }
        val files = filesNode.getUnclippedBoundsInRoot()
        val fresh = freshNode.getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.TIGHT.dp, fresh.top - files.bottom, "fresh=$fresh files=$files")
        assertTrue(fresh.left <= files.left)
        val layouts = mutableListOf<TextLayoutResult>()
        freshNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(
            live,
            layouts
                .single()
                .layoutInput.style.color,
        )
        val root = composeRule.onRoot().getBoundsInRoot()
        assertTrue(fresh.right <= root.right)
        assertTrue(files.right <= root.right)
    }

    @Test
    fun clearIsAbsentWhenEmptyAndMeetsTheHitTarget() {
        var query by mutableStateOf("")
        composeRule.setContent {
            OrbinTheme {
                SearchScreen(
                    state = ScreenState.Content(SearchContent(query = query)),
                    onIntent = { intent ->
                        if (intent is SearchIntent.QueryChanged) query = intent.text
                    },
                )
            }
        }
        assertTrue(composeRule.onAllNodesWithTag(SearchTags.CLEAR).fetchSemanticsNodes().isEmpty())
        query = "cat"
        composeRule.waitForIdle()
        val clear = composeRule.onNodeWithTag(SearchTags.CLEAR)
        clear.assertIsDisplayed()
        val description =
            clear.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
        assertEquals(listOf("Clear search"), description)
        val bounds = clear.getUnclippedBoundsInRoot()
        assertTrue(bounds.right - bounds.left >= OrbinMetrics.TOUCH_ANDROID.dp)
        assertTrue((bounds.bottom - bounds.top) >= OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun openingASavedSearchSendsThatId() {
        val intents = mutableListOf<SearchIntent>()
        val state =
            ScreenState.Content(
                withHits().data.copy(saved = listOf(SavedQuery(7, "example saved search"))),
            )
        show(state) { intents += it }
        composeRule.onNodeWithText("example saved search").performClick()
        assertEquals(SearchIntent.SavedSelected(7), intents.single())
    }

    private fun show(
        state: ScreenState<SearchContent>,
        onIntent: (SearchIntent) -> Unit = {},
    ) {
        composeRule.setContent {
            OrbinTheme { SearchScreen(state = state, onIntent = onIntent) }
        }
    }
}

private fun DpRect.tallAtLeast(min: androidx.compose.ui.unit.Dp) = bottom - top >= min

private fun SearchInteractionTest.assertFullyVisible(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
    node.assertIsDisplayed()
    val visible = node.getBoundsInRoot()
    val full = node.getUnclippedBoundsInRoot()
    assertEquals(full.right - full.left, visible.right - visible.left)
    assertTrue(visible.right - visible.left > 0.dp)
}

private fun idle() = ScreenState.Content(SearchContent())

private fun withHits(): ScreenState.Content<SearchContent> {
    val plain =
        SearchHit(
            "fourchan/g/1",
            "fourchan",
            "4chan",
            "g",
            1,
            1,
            "Match",
            "snippet",
            thumbnailUrl = null,
            replies = 64,
            files = 12,
        )
    val covered =
        plain.copy(id = "fourchan/a/2", board = "a", title = "Spoiler result", covered = true, thumbnailUrl = "hidden")
    return ScreenState.Content(
        SearchContent(
            matches = listOf(plain, covered),
            rows = listOf(plain, covered),
            phase = SearchResultsPhase.HITS,
        ),
    )
}

private fun failed() =
    ScreenState.Content(
        SearchContent(
            phase = SearchResultsPhase.FAILED,
            failure =
                UiError(
                    MessageKey.ERROR_OFFLINE_TITLE,
                    MessageKey.ERROR_OFFLINE_DETAIL,
                    MessageKey.ERROR_NETWORK_DNS_HINT,
                ),
        ),
    )
