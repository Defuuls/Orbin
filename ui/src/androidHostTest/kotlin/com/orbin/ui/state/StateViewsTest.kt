package com.orbin.ui.state

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.orbin.ui.chrome.OrbinIcons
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
@Config(sdk = [35], qualifiers = "en-rUS-mdpi")
class StateViewsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stateIconIsA56CircleAroundA28Glyph() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                StateIcon(OrbinIcons.HomeEmpty)
            }
        }
        val circle = composeRule.onNodeWithTag(StateTags.ICON).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.STATE_ICON.toFloat(), (circle.bottom - circle.top).value, 0.5f)
        assertEquals(OrbinMetrics.STATE_ICON.toFloat(), (circle.right - circle.left).value, 0.5f)
        val glyph = composeRule.onNodeWithTag(StateTags.GLYPH, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.ICON_STATE_MIN.toFloat(), (glyph.bottom - glyph.top).value, 0.5f)
        assertEquals(OrbinMetrics.ICON_STATE_MIN.toFloat(), (glyph.right - glyph.left).value, 0.5f)
        composeRule.onNodeWithTag(StateTags.ICON).assertIsDisplayed()
    }

    @Test
    fun errorStateShowsTheTitleAndTheBody() {
        var retries = 0
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                ErrorState(
                    title = "Couldn't load",
                    body = "This did not load.",
                    onRetry = { retries += 1 },
                    icon = OrbinIcons.HomeEmpty,
                )
            }
        }
        composeRule.onNodeWithText("Couldn't load").assertIsDisplayed()
        composeRule.onNodeWithText("This did not load.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
        val circle = composeRule.onNodeWithTag(StateTags.ICON).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.STATE_ICON.toFloat(), (circle.bottom - circle.top).value, 0.5f)
    }
}
