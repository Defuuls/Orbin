package com.orbin.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoard
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunSite
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.test.assertTrue

/** In RTL, a Latin line starts on the left and a Hebrew line ends on the right. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DirectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rtlPinsLatinToTheLeftAndHebrewToTheRight() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp).height(900.dp)) {
                        FirstRunScreen(
                            state =
                                ScreenState.Content(
                                    sample().copy(
                                        boards =
                                            FirstRunBoards.Ready(
                                                listOf(
                                                    FirstRunBoard("g", "Technology", "Software", adult = false),
                                                    FirstRunBoard("h", "שלום", "דיון", adult = false),
                                                ),
                                            ),
                                    ),
                                ),
                            onIntent = {},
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
        assertClose(lineLeft("g"), edge("g", left = true))
        assertClose(lineRight("h"), edge("h", left = false))
    }

    private fun edge(
        id: String,
        left: Boolean,
    ): Dp {
        val bounds = composeRule.onNodeWithTag(FirstRunTags.boardText(id)).getUnclippedBoundsInRoot()
        return if (left) bounds.left else bounds.right
    }

    private fun lineLeft(id: String): Dp = lineEdge(id, left = true)

    private fun lineRight(id: String): Dp = lineEdge(id, left = false)

    private fun lineEdge(
        id: String,
        left: Boolean,
    ): Dp {
        val bounds =
            composeRule.onNodeWithTag(FirstRunTags.boardTitle(id), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val layout = layout(id)
        val inset = if (left) layout.getLineLeft(0) else layout.getLineRight(0)
        return bounds.left + with(composeRule.density) { inset.toDp() }
    }

    private fun layout(id: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithTag(FirstRunTags.boardTitle(id), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private fun assertClose(
        actual: Dp,
        expected: Dp,
    ) {
        val delta = with(composeRule.density) { abs(actual.toPx() - expected.toPx()) }
        assertTrue(delta <= 1f, "expected $expected, was $actual")
    }
}

private fun sample() =
    FirstRun(
        step = FirstRunStep.Boards,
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
