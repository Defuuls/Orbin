package com.orbin.ui.text

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.ui.theme.LocalScheme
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

/** Latin stays left, Arabic and Hebrew stay right, and embedded runs stay left to right. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h800dp-mdpi")
class UserTextScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun latinValueSharesTheColumnLeftEdgeInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Column(Modifier.width(FRAME_WIDTH.dp).testTag(COLUMN)) {
                        OrbinUserText(LATIN_TEXT, Modifier.fillMaxWidth().testTag(LATIN))
                    }
                }
            }
        }
        val column = composeRule.onNodeWithTag(COLUMN).getUnclippedBoundsInRoot()
        val value = composeRule.onNodeWithTag(LATIN).getUnclippedBoundsInRoot()
        val glyphs = layout(LATIN)
        assertEquals(column.left.value, value.left.value, 0.5f)
        assertEquals(column.left.value, value.left.value + glyphs.getLineLeft(0), 1f)
    }

    @Test
    fun rtlDarkShowsEachParagraphInItsOwnDirection() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Fixture()
                }
            }
        }
        val frame = composeRule.onNodeWithTag(FRAME).getUnclippedBoundsInRoot()
        assertPinnedToStart(LATIN, frame.left.value, frame.right.value, onTheLeft = true)
        assertPinnedToStart(ARABIC, frame.left.value, frame.right.value, onTheLeft = false)
        val hebrew = layout(HEBREW)
        assertEquals(TextDirection.Content, hebrew.layoutInput.style.textDirection)
        assertEquals(TextAlign.Start, hebrew.layoutInput.style.textAlign)
        assertTrue(hebrew.getLineRight(0) >= hebrew.size.width - 2, "Hebrew paragraph did not sit on the right")
        assertLeftToRight(hebrew, URL)
        assertLeftToRight(hebrew, LINK)
        assertLeftToRight(hebrew, TIME)
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/user_text_rtl_dark.png")
    }

    private fun assertPinnedToStart(
        tag: String,
        frameLeft: Float,
        frameRight: Float,
        onTheLeft: Boolean,
    ) {
        val result = layout(tag)
        assertEquals(TextDirection.Content, result.layoutInput.style.textDirection)
        assertEquals(TextAlign.Start, result.layoutInput.style.textAlign)
        val node = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        if (onTheLeft) {
            assertTrue(result.getLineLeft(0) <= 2f, "Latin line started at ${result.getLineLeft(0)}")
            assertTrue(node.left.value <= frameLeft + OrbinMetrics.SCREEN + 2f)
        } else {
            assertTrue(result.getLineRight(0) >= result.size.width - 2, "line did not reach the right")
            assertTrue(node.right.value >= frameRight - OrbinMetrics.SCREEN - 2f)
        }
    }

    private fun assertLeftToRight(
        layout: TextLayoutResult,
        sample: String,
    ) {
        val text = layout.layoutInput.text.text
        val start = text.indexOf(sample)
        assertTrue(start >= 0, sample)
        val first = layout.getBoundingBox(start)
        val last = layout.getBoundingBox(start + sample.length - 1)
        assertTrue(first.left < last.left, "$sample did not read left to right")
    }

    private fun layout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

@Composable
private fun Fixture() {
    val scheme = LocalScheme.current
    Column(
        Modifier
            .testTag(FRAME)
            .width(FRAME_WIDTH.dp)
            .background(scheme.ground)
            .padding(OrbinMetrics.SCREEN.dp),
    ) {
        OrbinUserText(LATIN_TEXT, Modifier.fillMaxWidth().testTag(LATIN))
        OrbinUserText(ARABIC_TEXT, Modifier.fillMaxWidth().testTag(ARABIC))
        OrbinUserText(
            buildAnnotatedString {
                append("דיון על ")
                appendLtrIsolated(URL)
                append(" וגם ")
                appendLtrIsolated(LINK)
                append(" בשעה ")
                appendLtrIsolated(TIME)
            },
            Modifier.fillMaxWidth().testTag(HEBREW),
        )
    }
}

private const val COLUMN = "user-text-column"
private const val FRAME = "user-text-frame"
private const val LATIN = "user-text-latin"
private const val ARABIC = "user-text-arabic"
private const val HEBREW = "user-text-hebrew"
private const val LATIN_TEXT = "A Latin note stays on the left."
private const val ARABIC_TEXT = "ملاحظة عربية تبقى على اليمين."
private const val URL = "https://orbin.example/post"
private const val LINK = ">>12"
private const val TIME = "14:32"
private const val FRAME_WIDTH = 320
