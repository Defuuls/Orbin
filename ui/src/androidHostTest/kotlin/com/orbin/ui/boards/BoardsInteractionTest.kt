package com.orbin.ui.boards

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.boards.BoardRow
import com.orbin.presentation.boards.BoardSection
import com.orbin.presentation.boards.BoardSectionKind
import com.orbin.presentation.boards.BoardsData
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class BoardsInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun openFavoriteAndBrowserAreButtons() {
        val intents = mutableListOf<BoardsIntent>()
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                BoardsContent(ScreenState.Content(sample()), onIntent = { intents += it })
            }
        }
        composeRule.onNodeWithTag(BoardTags.row("fourchan", "g")).performClick()
        composeRule.onNodeWithContentDescription("Favorite").performClick()
        composeRule.onNodeWithContentDescription("Open in browser").performClick()
        assertTrue(intents.any { it is BoardsIntent.Open })
        assertIs<BoardsIntent.ToggleFavorite>(intents[1])
        assertIs<BoardsIntent.OpenInBrowser>(intents[2])
    }
}

private fun sample() =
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
                    ),
                ),
            ),
        noMatch = false,
        request = null,
    )
