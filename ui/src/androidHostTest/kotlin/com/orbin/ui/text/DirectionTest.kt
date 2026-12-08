package com.orbin.ui.text

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * In a right-to-left layout, a line sits on the side its first strong character asks for.
 * The text fills the column, so that edge is the column's edge and not the glyph's own width.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h800dp-mdpi")
class DirectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rtlPinsALatinLineToTheLeftAndAnArabicOrHebrewLineToTheRight() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Column(Modifier.width(COLUMN_WIDTH.dp).testTag(COLUMN)) {
                        OrbinUserText(LATIN, Modifier.fillMaxWidth().testTag(LATIN_TAG))
                        OrbinUserText(ARABIC, Modifier.fillMaxWidth().testTag(ARABIC_TAG))
                        OrbinUserText(HEBREW, Modifier.fillMaxWidth().testTag(HEBREW_TAG))
                    }
                }
            }
        }
        val column = composeRule.onNodeWithTag(COLUMN).getUnclippedBoundsInRoot()
        val latin = composeRule.onNodeWithTag(LATIN_TAG).getUnclippedBoundsInRoot()
        val latinLine = layout(LATIN_TAG)
        assertEquals(column.left.value, latin.left.value + latinLine.getLineLeft(0), EDGE)
        val arabic = composeRule.onNodeWithTag(ARABIC_TAG).getUnclippedBoundsInRoot()
        val arabicLine = layout(ARABIC_TAG)
        assertEquals(column.right.value, arabic.left.value + arabicLine.getLineRight(0), EDGE)
        val hebrew = composeRule.onNodeWithTag(HEBREW_TAG).getUnclippedBoundsInRoot()
        val hebrewLine = layout(HEBREW_TAG)
        assertEquals(column.right.value, hebrew.left.value + hebrewLine.getLineRight(0), EDGE)
    }

    @Test
    fun rtlLatinFieldTextSitsOnTheDecoratorLeftEdge() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    val state = rememberTextFieldState(LATIN)
                    val roles = LocalTextRoles.current
                    val scheme = LocalScheme.current
                    BasicTextField(
                        state = state,
                        textStyle = roles.body.userText().copy(color = scheme.text),
                        modifier = Modifier.width(COLUMN_WIDTH.dp).testTag(FIELD),
                        decorator =
                            TextFieldDecorator { inner ->
                                UserTextFieldBox(Modifier.testTag(DECORATOR)) { inner() }
                            },
                    )
                }
            }
        }
        val box = composeRule.onNodeWithTag(DECORATOR, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithTag(FIELD).getUnclippedBoundsInRoot()
        val line = layout(FIELD)
        assertEquals(box.left.value, text.left.value + line.getLineLeft(0), EDGE)
    }

    private fun layout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private const val COLUMN = "direction-column"
private const val LATIN_TAG = "direction-latin"
private const val ARABIC_TAG = "direction-arabic"
private const val HEBREW_TAG = "direction-hebrew"
private const val DECORATOR = "direction-decorator"
private const val FIELD = "direction-field"
private const val LATIN = "example.org"
private const val ARABIC = "ملاحظة عربية"
private const val HEBREW = "שלום עולם"
private const val COLUMN_WIDTH = 320
private const val EDGE = 1f
