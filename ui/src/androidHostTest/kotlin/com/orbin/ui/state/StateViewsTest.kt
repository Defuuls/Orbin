package com.orbin.ui.state

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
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
import kotlin.test.assertTrue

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

    @Test
    fun rtlKeepsAnEnglishPeriodAfterTheSentence() {
        val layout = errorLayout("This did not load.", rtl = true)
        val text = layout.layoutInput.text.text
        val first = layout.getBoundingBox(text.indexOf('T'))
        val period = layout.getBoundingBox(text.lastIndexOf('.'))
        assertTrue(text.contains("\u200E."), text)
        assertTrue(period.left > first.left, "period sat at ${period.left}, the sentence started at ${first.left}")
    }

    @Test
    fun rtlLeavesAHebrewPeriodAtTheEndOfTheSentence() {
        val sentence = "שגיאה."
        val layout = errorLayout(sentence, rtl = true)
        val text = layout.layoutInput.text.text
        assertEquals(sentence, text)
        val first = layout.getBoundingBox(0)
        val period = layout.getBoundingBox(text.lastIndexOf('.'))
        assertTrue(period.left < first.left, "period sat at ${period.left}, the sentence started at ${first.left}")
    }

    private fun errorLayout(
        message: String,
        rtl: Boolean,
    ): TextLayoutResult {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    ErrorState(message = message, onRetry = {})
                }
            }
        }
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(message.substringBefore('.'), substring = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) { it(results) }
        return results.single()
    }
}
