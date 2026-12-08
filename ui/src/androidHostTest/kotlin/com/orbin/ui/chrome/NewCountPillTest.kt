package com.orbin.ui.chrome

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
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
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-mdpi")
class NewCountPillTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hiddenAtZero() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinNewCountPill(0)
            }
        }
        composeRule.onAllNodesWithTag(NewCountTags.PILL).assertCountEquals(0)
        composeRule.onAllNodesWithTag(NewCountTags.LABEL).assertCountEquals(0)
    }

    @Test
    fun meetsThePillMetricsAndDoesNotSplitAtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinNewCountPill(128)
            }
        }
        val pill = composeRule.onNodeWithTag(NewCountTags.PILL).getUnclippedBoundsInRoot()
        val label = composeRule.onNodeWithTag(NewCountTags.LABEL, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue((pill.bottom - pill.top).value >= OrbinMetrics.CHIP.toFloat() - 0.5f)
        assertEquals(OrbinMetrics.INSET.toFloat(), (label.left - pill.left).value, 1f)
        assertEquals(OrbinMetrics.INSET.toFloat(), (pill.right - label.right).value, 1f)
        val layout = textLayout()
        assertEquals(1, layout.lineCount)
        assertEquals(FontWeight.Bold, layout.layoutInput.style.fontWeight)
        assertEquals(
            OrbinMetrics.label.size,
            layout.layoutInput.style.fontSize.value
                .toInt(),
        )
        assertEquals(
            OrbinMetrics.label.line,
            layout.layoutInput.style.lineHeight.value
                .toInt(),
        )
        assertEquals(LIVE, layout.layoutInput.style.color)
    }

    @Test
    fun rtlKeepsTheNumberBeforeNew() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    OrbinNewCountPill(12)
                }
            }
        }
        val layout = textLayout()
        val text = layout.layoutInput.text.text
        val number = text.indexOf('1')
        val word = text.indexOf('n')
        assertTrue(number >= 0 && word > number)
        assertTrue(layout.getBoundingBox(number).left < layout.getBoundingBox(word).left)
        assertTrue(text.contains("\u2066"))
        assertEquals(1, layout.lineCount)
    }

    private fun textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithTag(NewCountTags.LABEL, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private const val LARGEST = 2f
private val LIVE =
    androidx.compose.ui.graphics
        .Color(0xFF22D3EE)
