package com.orbin.ui.boards

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
