package com.orbin.ui.firstrun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoard
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunSite
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** TalkBack labels and the intents each control sends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FirstRunInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun choicesExposeThemeRadiosHistorySwitchesAndAWayOut() {
        val intents = mutableListOf<FirstRunIntent>()
        show(ScreenState.Content(sample(FirstRunStep.Choices).copy(theme = FirstRunTheme.Amoled)), intents::add)

        composeRule.onNodeWithText("Choose how Orbin looks").assert(heading())
        composeRule.onNodeWithText("AMOLED").assertIsSelected()
        composeRule.onNodeWithText("Light").performScrollTo().performClick()
        composeRule
            .onNodeWithText("Save browsing history")
            .performScrollTo()
            .assertIsToggleable()
            .performClick()
        composeRule.onNodeWithText("Strict encrypted DNS").assertIsToggleable()
        composeRule
            .onNodeWithTag(FirstRunTags.NOT_NOW)
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithTag(FirstRunTags.CONTINUE).performScrollTo().performClick()

        assertEquals(FirstRunIntent.SetTheme(FirstRunTheme.Light), intents[0])
        assertEquals(FirstRunIntent.SetSaveHistory(enabled = false), intents[1])
        assertEquals(FirstRunIntent.DismissChoices, intents[2])
        assertEquals(FirstRunIntent.DismissChoices, intents[3])
    }

    @Test
    fun homeOffersChooseBoardsAndBrowseWithoutAFollow() {
        val intents = mutableListOf<FirstRunIntent>()
        show(ScreenState.Content(sample(FirstRunStep.Home)), intents::add)

        composeRule.onNodeWithText("Home").assert(heading())
        composeRule.onNodeWithTag(FirstRunTags.CHOOSE).assert(button()).performClick()
        composeRule.onNodeWithTag(FirstRunTags.BROWSE).assert(button()).performClick()

        assertEquals(listOf(FirstRunIntent.OpenBoards, FirstRunIntent.Browse), intents)
    }

    @Test
    fun aBoardSwitchFollowsAndStartStaysOffUntilSomethingIsFollowed() {
        val intents = mutableListOf<FirstRunIntent>()
        val followed =
            sample(FirstRunStep.Boards).copy(
                boards = FirstRunBoards.Ready(listOf(FirstRunBoard("g", "Technology", "Software", adult = false))),
                following = setOf("g"),
                totalFollowing = 1,
            )
        show(ScreenState.Content(sample(FirstRunStep.Boards).copy(boards = followed.boards)), intents::add)
        composeRule.onNodeWithTag(FirstRunTags.START).assertIsNotEnabled()
        composeRule.onNodeWithText("Technology").assertIsToggleable().performClick()
        assertEquals(FirstRunIntent.SetFollow("g", follow = true), intents.single())
    }

    @Test
    fun startSendsCompleteOnceABoardIsFollowed() {
        val intents = mutableListOf<FirstRunIntent>()
        val followed =
            sample(FirstRunStep.Boards).copy(
                boards = FirstRunBoards.Ready(listOf(FirstRunBoard("g", "Technology", "Software", adult = false))),
                following = setOf("g"),
                totalFollowing = 1,
            )
        show(ScreenState.Content(followed), intents::add)
        composeRule.onNodeWithText("Technology").assertIsToggleable()
        composeRule.onNodeWithTag(FirstRunTags.START).assertIsEnabled().performClick()
        composeRule.onNodeWithTag(FirstRunTags.BACK).performClick()
        assertEquals(FirstRunIntent.Complete, intents[0])
        assertEquals(FirstRunIntent.CloseBoards, intents[1])
    }

    @Test
    fun aFailedBoardListRetries() {
        val intents = mutableListOf<FirstRunIntent>()
        show(
            ScreenState.Content(
                sample(FirstRunStep.Boards).copy(
                    boards =
                        FirstRunBoards.Failed(
                            com.orbin.presentation.state.UiError(
                                com.orbin.presentation.copy.MessageKey.ERROR_OFFLINE_TITLE,
                                com.orbin.presentation.copy.MessageKey.ERROR_OFFLINE_DETAIL,
                            ),
                        ),
                ),
            ),
            intents::add,
        )
        composeRule.onNodeWithText("Try again").assert(button()).performClick()
        assertEquals(FirstRunIntent.RetryBoards, intents.single())
    }

    private fun show(
        state: ScreenState<FirstRun>,
        onIntent: (FirstRunIntent) -> Unit,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreferenceSafe) {
                Box(Modifier.width(390.dp).height(1400.dp)) {
                    FirstRunScreen(state, onIntent)
                }
            }
        }
    }
}

private val AppearancePreferenceSafe = com.orbin.ui.tokens.AppearancePreference.Dark

private fun sample(step: FirstRunStep) =
    FirstRun(
        step = step,
        theme = FirstRunTheme.System,
        saveHistory = true,
        strictDns = false,
        sites = listOf(FirstRunSite("fourchan", "4chan")),
        selectedSiteId = "fourchan",
        boards = FirstRunBoards.Loading,
        following = emptySet(),
        totalFollowing = 0,
        saving = false,
        problem = null,
        completed = false,
        browsing = false,
    )

private fun heading(): SemanticsMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

private fun button(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
