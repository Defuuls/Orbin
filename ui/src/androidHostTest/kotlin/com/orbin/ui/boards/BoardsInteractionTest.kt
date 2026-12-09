package com.orbin.ui.boards

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.boards.BoardRow
import com.orbin.presentation.boards.BoardSection
import com.orbin.presentation.boards.BoardSectionKind
import com.orbin.presentation.boards.BoardsData
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.state.StateTags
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
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class BoardsInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun openFavoriteAndFollowAreButtons() {
        val intents = mutableListOf<BoardsIntent>()
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(ScreenState.Content(sample()), onIntent = { intents += it })
            }
        }
        composeRule.onNodeWithTag(BoardTags.row("fourchan", "g")).performClick()
        composeRule.onNodeWithContentDescription("Favorite").performClick()
        composeRule.onNodeWithContentDescription("Follow").performClick()
        assertTrue(intents.any { it is BoardsIntent.Open })
        assertIs<BoardsIntent.ToggleFavorite>(intents[1])
        assertIs<BoardsIntent.ToggleFollow>(intents[2])
    }

    @Test
    fun followAndFollowingAreTheButtonLabels() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(ScreenState.Content(sample(followed = true)), onIntent = {})
            }
        }
        composeRule.onNodeWithContentDescription("Follow").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Following").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithText("Follow").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithText("Following").fetchSemanticsNodes().size)
        val follow = composeRule.onNodeWithContentDescription("Follow").getUnclippedBoundsInRoot()
        val following = composeRule.onNodeWithContentDescription("Following").getUnclippedBoundsInRoot()
        assertEquals(following.right.value - following.left.value, follow.right.value - follow.left.value, 0.5f)
    }

    @Test
    fun boardTitleStaysOneLineBelowLargeText() {
        showTitle(LONG_TITLE, scale = 1.2f)
        assertEquals(1, lineCount(LONG_TITLE))
    }

    @Test
    fun technologyStaysOneWordWhenTextIsJustLarge() {
        showTitle(SINGLE_WORD, scale = 1.3f)
        assertWholeWord(SINGLE_WORD)
        assertActionsSitUnder(SINGLE_WORD)
    }

    @Test
    fun technologyStaysOneWordAtTwiceTheFontScale() {
        showTitle(SINGLE_WORD, scale = 2f)
        assertWholeWord(SINGLE_WORD)
        assertActionsSitUnder(SINGLE_WORD)
    }

    @Test
    fun fontScaleOnePointThreeWrapsAndStacks() {
        showTitle(LONG_TITLE, scale = 1.3f)
        assertEquals(2, lineCount(LONG_TITLE))
        assertActionsSitUnder(LONG_TITLE)
    }

    @Test
    fun belowLargeTextTheActionsStayBesideTheTitle() {
        showTitle(SINGLE_WORD, scale = 1.2f)
        val title = composeRule.onNodeWithText(SINGLE_WORD, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val star = composeRule.onNodeWithContentDescription("Favorite").getUnclippedBoundsInRoot()
        assertTrue(star.left.value + 0.5f >= title.right.value)
        assertTrue(star.top.value < title.bottom.value)
    }

    @Test
    fun boardTitleUsesTwoLinesFromLargeTextAndKeepsTheCodeOnOne() {
        showTitle(LONG_TITLE, scale = 1.3f, nsfw = true)
        assertEquals(2, lineCount(LONG_TITLE))
        assertEquals(1, lineCount("/g/"))
        val title = composeRule.onNodeWithText(LONG_TITLE, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val nsfw = composeRule.onNodeWithText("NSFW", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(title.top.value, nsfw.top.value, 0.5f)
    }

    @Test
    fun codeTileInitialsAreDecorative() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(ScreenState.Content(sample()), onIntent = {})
            }
        }
        assertEquals(0, composeRule.onAllNodesWithText("g").fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription("Open /g/, Technology, 4chan", substring = true).assertIsDisplayed()
    }

    @Test
    fun emptyCopyIsATitleOverADifferentBody() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(ScreenState.Empty(MessageKey.EMPTY_NO_BOARDS), onIntent = {})
            }
        }
        composeRule.onNodeWithText("No boards to show").assertIsDisplayed()
        composeRule.onNodeWithText("This site isn't listing any boards right now.").assertIsDisplayed()
        assertIconLinesUpWith("No boards to show")
    }

    @Test
    fun noMatchIconLinesUpWithTheTitle() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(
                    ScreenState.Content(sample().copy(query = "zzzz", noMatch = true, sections = emptyList())),
                    onIntent = {},
                )
            }
        }
        composeRule.onNodeWithText("No boards match that search.").assertIsDisplayed()
        assertIconLinesUpWith("No boards match that search.")
    }

    @Test
    fun errorCopyIsATitleOverTheDetail() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(
                    ScreenState.Failed(
                        UiError(MessageKey.ERROR_OFFLINE_TITLE, MessageKey.ERROR_OFFLINE_DETAIL),
                    ),
                    onIntent = {},
                )
            }
        }
        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("Orbin couldn't reach the site.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
    }
}

private fun BoardsInteractionTest.showTitle(
    title: String,
    scale: Float,
    nsfw: Boolean = false,
) {
    composeRule.setContent {
        OrbinTheme(preference = AppearancePreference.Dark, textScale = scale) {
            BoardsContent(
                ScreenState.Content(
                    BoardsData(
                        query = "",
                        sections =
                            listOf(
                                BoardSection(
                                    BoardSectionKind.Site,
                                    "4chan",
                                    listOf(
                                        BoardRow(
                                            providerId = ProviderId("fourchan"),
                                            siteName = "4chan",
                                            baseUrl = "https://boards.4chan.org",
                                            board = Board(BoardId("g"), title, isNsfw = nsfw),
                                            favorite = false,
                                            followed = false,
                                        ),
                                    ),
                                ),
                            ),
                        noMatch = false,
                        request = null,
                    ),
                ),
                onIntent = {},
            )
        }
    }
}

private fun BoardsInteractionTest.lineCount(label: String): Int = textLayout(label).lineCount

private fun BoardsInteractionTest.textLayout(label: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    composeRule
        .onNodeWithText(label, useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.single()
}

private fun BoardsInteractionTest.assertWholeWord(label: String) {
    val layout = textLayout(label)
    assertEquals(label, layout.layoutInput.text.text)
    assertEquals(1, layout.lineCount)
    assertEquals(label.length, layout.getLineEnd(0))
}

private fun BoardsInteractionTest.assertActionsSitUnder(title: String) {
    val label = composeRule.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
    val star = composeRule.onNodeWithContentDescription("Favorite").getUnclippedBoundsInRoot()
    val follow = composeRule.onNodeWithContentDescription("Follow").getUnclippedBoundsInRoot()
    assertTrue(star.top.value + 0.5f >= label.bottom.value, title)
    assertTrue(follow.top.value + 0.5f >= label.bottom.value, title)
    assertEquals(label.left.value, star.left.value, 0.5f, title)
    assertEquals(OrbinMetrics.TIGHT.toFloat(), follow.left.value - star.right.value, 0.5f, title)
}

private fun BoardsInteractionTest.assertIconLinesUpWith(title: String) {
    val icon = composeRule.onNodeWithTag(StateTags.ICON, useUnmergedTree = true).getUnclippedBoundsInRoot()
    val label = composeRule.onNodeWithText(title).getUnclippedBoundsInRoot()
    assertEquals(label.left.value, icon.left.value, 0.5f, title)
}

private fun sample(followed: Boolean = false) =
    BoardsData(
        query = "",
        sections =
            listOf(
                BoardSection(
                    BoardSectionKind.Site,
                    "4chan",
                    listOf(
                        BoardRow(
                            providerId = ProviderId("fourchan"),
                            siteName = "4chan",
                            baseUrl = "https://boards.4chan.org",
                            board = Board(BoardId("g"), "Technology"),
                            favorite = false,
                            followed = false,
                        ),
                    ) +
                        if (followed) {
                            listOf(
                                BoardRow(
                                    providerId = ProviderId("fourchan"),
                                    siteName = "4chan",
                                    baseUrl = "https://boards.4chan.org",
                                    board = Board(BoardId("wsg"), "Worksafe GIF"),
                                    favorite = false,
                                    followed = true,
                                ),
                            )
                        } else {
                            emptyList()
                        },
                ),
            ),
        noMatch = false,
        request = null,
    )

private const val LONG_TITLE = "Favorites example title that wraps onto a second line"
private const val SINGLE_WORD = "Technology"
