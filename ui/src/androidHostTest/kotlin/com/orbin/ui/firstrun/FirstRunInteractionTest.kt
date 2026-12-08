package com.orbin.ui.firstrun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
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
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.presentation.firstrun.FirstRunSite
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** TalkBack labels and the intents each control sends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FirstRunInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeOpensWithTheCardAndChooseBoards() {
        val intents = mutableListOf<FirstRunIntent>()
        show(ScreenState.Content(sample(FirstRunStep.Home)), intents::add)

        composeRule.onNodeWithText("Make it yours").assert(heading())
        composeRule.onNodeWithText("Your Home is empty").assert(heading())
        composeRule.onNodeWithText("A star is kept separate and does not finish setup.").assertDoesNotExist()
        composeRule.onNodeWithTag(FirstRunTags.THEME).performClick()
        composeRule.onNodeWithTag(FirstRunTags.PRIVACY).performClick()
        composeRule.onNodeWithTag(FirstRunTags.NOT_NOW).performClick()
        composeRule.onNodeWithTag(FirstRunTags.CHOOSE).performScrollTo().performClick()

        assertEquals(FirstRunIntent.OpenTheme, intents[0])
        assertEquals(FirstRunIntent.OpenPrivacy, intents[1])
        assertEquals(FirstRunIntent.DismissChoices, intents[2])
        assertEquals(FirstRunIntent.OpenBoards, intents[3])
    }

    @Test
    fun themeSheetMarksTheSelectedThemeWithACheck() {
        val intents = mutableListOf<FirstRunIntent>()
        show(
            ScreenState.Content(
                sample(FirstRunStep.Home).copy(sheet = FirstRunSheet.Theme, theme = FirstRunTheme.Dark),
            ),
            intents::add,
        )

        composeRule.onNodeWithText("Dark").assertIsSelected().assert(radio())
        composeRule.onNodeWithTag(FirstRunTags.THEME_CHECK, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Light").assert(radio()).performClick()
        assertEquals(FirstRunIntent.SetTheme(FirstRunTheme.Light), intents.single())
    }

    @Test
    fun privacySheetExposesTheTwoSwitches() {
        val intents = mutableListOf<FirstRunIntent>()
        show(
            ScreenState.Content(sample(FirstRunStep.Home).copy(sheet = FirstRunSheet.Privacy)),
            intents::add,
        )
        composeRule.onNodeWithText("Save browsing history").assertIsToggleable().performClick()
        composeRule.onNodeWithText("Strict encrypted DNS").assertIsToggleable()
        assertEquals(FirstRunIntent.SetSaveHistory(enabled = false), intents.single())
    }

    @Test
    fun aDismissedCardIsNotOfferedAgain() {
        show(ScreenState.Content(sample(FirstRunStep.Home).copy(choicesSeen = true)), {})
        composeRule.onNodeWithText("Make it yours").assertDoesNotExist()
        composeRule.onNodeWithText("Your Home is empty").assertExists()
    }

    @Test
    fun navTabSendsBrowse() {
        val intents = mutableListOf<FirstRunIntent>()
        show(ScreenState.Content(sample(FirstRunStep.Home)), intents::add)
        composeRule.onNodeWithText("Boards").performClick()
        assertEquals(FirstRunIntent.Browse, intents.last())
    }

    @Test
    fun followButtonAndRingedBackStayOnTheBoardList() {
        val intents = mutableListOf<FirstRunIntent>()
        val boards =
            FirstRunBoards.Ready(listOf(FirstRunBoard("g", "Technology", "Software", adult = false)))
        show(ScreenState.Content(sample(FirstRunStep.Boards).copy(boards = boards)), intents::add)
        composeRule.onNodeWithTag(FirstRunTags.START).assertIsNotEnabled()
        composeRule.onNodeWithText("Follow").performClick()
        assertEquals(FirstRunIntent.SetFollow("g", follow = true), intents.single())
    }

    @Test
    fun startSendsCompleteOnceABoardIsFollowed() {
        val intents = mutableListOf<FirstRunIntent>()
        show(
            ScreenState.Content(
                sample(FirstRunStep.Boards).copy(
                    boards = FirstRunBoards.Ready(listOf(FirstRunBoard("g", "Technology", "Software", adult = false))),
                    following = setOf("g"),
                    totalFollowing = 1,
                ),
            ),
            intents::add,
        )
        composeRule.onNodeWithText("Following").performClick()
        composeRule.onNodeWithTag(FirstRunTags.START).assertIsEnabled().performClick()
        composeRule.onNodeWithTag(FirstRunTags.BACK).performClick()
        assertEquals(FirstRunIntent.SetFollow("g", follow = false), intents[0])
        assertEquals(FirstRunIntent.Complete, intents[1])
        assertEquals(FirstRunIntent.CloseBoards, intents[2])
        assertFalse(intents.contains(FirstRunIntent.DismissChoices))
    }

    private fun show(
        state: ScreenState<FirstRun>,
        onIntent: (FirstRunIntent) -> Unit,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = com.orbin.ui.tokens.AppearancePreference.Dark) {
                Box(Modifier.width(390.dp).height(900.dp)) {
                    FirstRunScreen(
                        state,
                        onIntent,
                        insets =
                            WindowInsets(
                                top = OrbinMetrics.TOP_INSET_ANDROID.dp,
                                bottom = OrbinMetrics.BOTTOM_INSET_ANDROID.dp,
                            ),
                    )
                }
            }
        }
    }
}

private fun sample(step: FirstRunStep) =
    FirstRun(
        step = step,
        theme = FirstRunTheme.System,
        saveHistory = true,
        strictDns = false,
        sites = listOf(FirstRunSite("fourchan", "4chan"), FirstRunSite("lainchan", "lainchan")),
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

private fun radio(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
