package com.orbin.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoard
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunProblem
import com.orbin.presentation.firstrun.FirstRunSaveError
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.presentation.firstrun.FirstRunSite
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.state.StateTags
import com.orbin.ui.text.userText
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

        composeRule.onNodeWithText("Dark").assert(radio())
        composeRule.onNodeWithTag(ChromeTags.SHEET_CHECK, useUnmergedTree = true).assertExists()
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

    @Test
    fun hebrewBoardIsolatesTheLinkAndUsesContentDirection() {
        val boards =
            FirstRunBoards.Ready(listOf(FirstRunBoard("g", "שלום", "ראו >>12", adult = false)))
        show(ScreenState.Content(sample(FirstRunStep.Boards).copy(boards = boards)), {})
        val text =
            composeRule
                .onNodeWithText("ראו", substring = true)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString { it.text }
        val link = text.indexOf(">>12")
        assertTrue(link > 0)
        assertTrue(text.any { it in '\u0590'..'\u05FF' })
        assertEquals('\u2066', text[link - 1])
        assertEquals('\u2069', text[link + ">>12".length])
        assertEquals(TextDirection.Content, TextStyle().userText().textDirection)
        assertEquals(TextAlign.Start, TextStyle().userText().textAlign)
    }

    @Test
    fun themeSaveFailureStaysInTheSheetAndOffersRetry() {
        val intents = mutableListOf<FirstRunIntent>()
        show(
            ScreenState.Content(
                sample(FirstRunStep.Home).copy(
                    sheet = FirstRunSheet.Theme,
                    theme = FirstRunTheme.Dark,
                    saveError = FirstRunSaveError.Theme,
                ),
            ),
            intents::add,
        )
        composeRule.onNodeWithText("Couldn't save your theme. Try again.").assertExists()
        composeRule.onNodeWithText("Dark").assertExists()
        val retry = composeRule.onNodeWithTag(FirstRunTags.SAVE_RETRY).getUnclippedBoundsInRoot()
        assertTrue(retry.right - retry.left >= OrbinMetrics.TOUCH_ANDROID.dp)
        assertTrue(retry.bottom - retry.top >= OrbinMetrics.TOUCH_ANDROID.dp)
        composeRule.onNodeWithTag(FirstRunTags.SAVE_RETRY).performClick()
        assertEquals(FirstRunIntent.RetrySave, intents.single())
    }

    @Test
    fun homeSaveNoticeDismisses() {
        val intents = mutableListOf<FirstRunIntent>()
        show(
            ScreenState.Content(
                sample(FirstRunStep.Home).copy(saveError = FirstRunSaveError.Theme),
            ),
            intents::add,
        )
        composeRule.onNodeWithText("Couldn't save your theme. Try again.").assertExists()
        composeRule.onNodeWithTag(FirstRunTags.SAVE_DISMISS).performClick()
        assertEquals(FirstRunIntent.DismissSaveNotice, intents.single())
    }

    @Test
    fun adultTagSharesTheDescriptionLine() {
        val boards =
            FirstRunBoards.Ready(
                listOf(FirstRunBoard("g", "Technology", "Software", adult = true)),
            )
        show(ScreenState.Content(sample(FirstRunStep.Boards).copy(boards = boards)), {})
        val description =
            composeRule.onNodeWithTag(FirstRunTags.boardMeta("g"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val adult = composeRule.onNodeWithTag(FirstRunTags.ADULT, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(adult.top < description.bottom, "Adult tag dropped below the description")
        assertTrue(adult.left > description.left, "Adult tag did not follow the description")
    }

    @Test
    fun emptyBoardsIconSharesTheTitleStart() {
        show(emptyBoardList(), {})
        assertEmptyIcon(FirstRunTags.BOARDS_EMPTY, "No boards to follow", startOnLeft = true)
    }

    @Test
    fun emptyBoardsIconSharesTheTitleStartInRtl() {
        show(emptyBoardList(), {}, LayoutDirection.Rtl)
        assertEmptyIcon(FirstRunTags.BOARDS_EMPTY, "No boards to follow", startOnLeft = false)
    }

    @Test
    fun noSitesIconSharesTheTitleStart() {
        show(ScreenState.Empty(MessageKey.EMPTY_NO_SITES), {})
        assertEmptyIcon(FirstRunTags.NO_SITES, "Your Home is empty", startOnLeft = true)
    }

    @Test
    fun noSitesIconSharesTheTitleStartInRtl() {
        show(ScreenState.Empty(MessageKey.EMPTY_NO_SITES), {}, LayoutDirection.Rtl)
        assertEmptyIcon(FirstRunTags.NO_SITES, "Your Home is empty", startOnLeft = false)
    }

    @Test
    fun aFailedNotNowShowsOnHome() {
        val home =
            sample(FirstRunStep.Home).copy(problem = FirstRunProblem.Finish, choicesSeen = true)
        show(ScreenState.Content(home), {})
        composeRule.onNodeWithText("Couldn't finish setup. Try again.").assertExists()
    }

    @Test
    fun aFailedNotNowShowsOnTheBoardList() {
        val boards =
            sample(FirstRunStep.Boards).copy(
                problem = FirstRunProblem.Finish,
                boards = FirstRunBoards.Ready(listOf(FirstRunBoard("g", "Technology", "Software", adult = false))),
            )
        show(ScreenState.Content(boards), {})
        composeRule.onNodeWithText("Couldn't finish setup. Try again.").assertExists()
    }

    private fun assertEmptyIcon(
        columnTag: String,
        title: String,
        startOnLeft: Boolean,
    ) {
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val icon = composeRule.onNodeWithTag(StateTags.ICON).getUnclippedBoundsInRoot()
        val heading = composeRule.onNodeWithText(title).getUnclippedBoundsInRoot()
        val column = composeRule.onNodeWithTag(columnTag).getUnclippedBoundsInRoot()
        val inset = OrbinMetrics.SECTION.dp
        if (startOnLeft) {
            assertEquals(heading.left, icon.left)
            assertEquals(root.left + inset, icon.left)
        } else {
            assertEquals(heading.right, icon.right)
            assertEquals(root.right - inset, icon.right)
        }
        assertEquals(column.top + inset, icon.top)
    }

    private fun show(
        state: ScreenState<FirstRun>,
        onIntent: (FirstRunIntent) -> Unit,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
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
}

private fun emptyBoardList() =
    ScreenState.Content(sample(FirstRunStep.Boards).copy(boards = FirstRunBoards.Ready(emptyList())))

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
