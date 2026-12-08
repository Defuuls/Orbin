package com.orbin.ui.scrim

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
class CaptionScrimTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fadeIs24AndTheBandUsesWhiteCaption() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CaptionScrim(caption = "Hi", modifier = Modifier.width(200.dp))
            }
        }
        val scrim = composeRule.onNodeWithTag(CaptionTags.SCRIM).getUnclippedBoundsInRoot()
        val band = composeRule.onNodeWithTag(CaptionTags.BAND).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.SECTION.toFloat(), (band.top - scrim.top).value, 0.5f)
        val layout = textLayout(CaptionTags.BAND)
        assertEquals(Color.White, layout.layoutInput.style.color)
        assertEquals(FontWeight.Bold, layout.layoutInput.style.fontWeight)
        assertEquals(
            OrbinMetrics.caption.size,
            layout.layoutInput.style.fontSize.value
                .toInt(),
        )
    }

    @Test
    fun bandGrowsWithTheLargestFontAndDoesNotClip() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Light, textScale = LARGEST) {
                CaptionScrim(caption = LONG, modifier = Modifier.width(180.dp))
            }
        }
        val band = composeRule.onNodeWithTag(CaptionTags.BAND).getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithText(LONG, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(text.top.value >= band.top.value - 0.5f)
        assertTrue(text.bottom.value <= band.bottom.value + 0.5f)
        assertTrue(text.left.value >= band.left.value - 0.5f)
        assertTrue(text.right.value <= band.right.value + 0.5f)
        val oneLine = OrbinMetrics.caption.line * LARGEST + OrbinMetrics.INSET * 2
        assertTrue((band.bottom - band.top).value > oneLine, "band did not grow with the wrapped caption")
    }

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private const val LARGEST = 2f
private const val LONG =
    "Caption on the media stays fully visible when the type is at its largest and wraps onto more than one line"
