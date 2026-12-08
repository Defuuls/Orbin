package com.orbin.ui.chrome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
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
                OrbinNewCountPill(count = 0, onClick = {})
            }
        }
        composeRule.onAllNodesWithTag(NewCountTags.PILL).assertCountEquals(0)
        composeRule.onAllNodesWithTag(NewCountTags.LABEL).assertCountEquals(0)
    }

    @Test
    fun pillIsAVioletButtonWithWhiteTextAndA48Hit() {
        var clicks = 0
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinNewCountPill(count = 12, onClick = { clicks += 1 })
            }
        }
        val pill = composeRule.onNodeWithTag(NewCountTags.PILL)
        val bounds = pill.getUnclippedBoundsInRoot()
        assertTrue((bounds.bottom - bounds.top).value >= OrbinMetrics.ICON_BUTTON - 0.5f)
        assertTrue((bounds.right - bounds.left).value >= OrbinMetrics.ICON_BUTTON - 0.5f)
        pill.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        pill.assertContentDescriptionEquals("12 new")
        pill.performClick()
        assertEquals(1, clicks)
        val capsule = composeRule.onNodeWithTag(NewCountTags.CAPSULE, useUnmergedTree = true)
        val capsuleBounds = capsule.getUnclippedBoundsInRoot()
        assertTrue((capsuleBounds.bottom - capsuleBounds.top).value >= OrbinMetrics.CHIP - 0.5f)
        capsule.captureToImage().hasFill(VIOLET_MARK)
        val label = composeRule.onNodeWithTag(NewCountTags.LABEL, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.INSET.toFloat(), (label.left - capsuleBounds.left).value, 1f)
        assertEquals(OrbinMetrics.INSET.toFloat(), (capsuleBounds.right - label.right).value, 1f)
        val layout = textLayout(NewCountTags.LABEL)
        assertEquals(1, layout.lineCount)
        assertEquals(Color.White, layout.layoutInput.style.color)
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
        assertTrue(
            layout.layoutInput.text.text
                .contains("\u206612\u2069"),
        )
    }

    @Test
    fun metaIsCyanAndIsolatesTheCount() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinNewCount(12)
            }
        }
        val layout = textLayout(NewCountTags.META)
        assertEquals(CYAN, layout.layoutInput.style.color)
        assertEquals("\u2066+12\u2069 new", layout.layoutInput.text.text)
        val text = layout.layoutInput.text.text
        val plus = text.indexOf('+')
        val lastDigit = text.indexOf('2')
        assertTrue(layout.getBoundingBox(plus).left < layout.getBoundingBox(lastDigit).left)
    }

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private fun ImageBitmap.hasFill(color: Int) {
    val buffer = IntArray(width * height)
    readPixels(buffer)
    assertTrue(buffer.any { it == color }, "fill $color was not drawn")
}

private const val LARGEST = 2f
private const val VIOLET_MARK = 0xFF8B5CF6.toInt()
private val CYAN = Color(0xFF22D3EE)
