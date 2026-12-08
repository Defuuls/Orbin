package com.orbin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.core.model.AppSettings
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h800dp-mdpi")
class SettingsFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aLatinDraftSitsOnTheVerticalCentreOfTheField() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    DraftField(label = "Address", text = "example.org", onChange = {})
                }
            }
        }
        assertTextCentredInField("example.org")
    }

    @Test
    fun aLatinSearchValueSitsOnTheVerticalCentreOfTheField() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    SettingsScreen(
                        ScreenState.Content(
                            SettingsPage(
                                snapshot = SettingsSnapshot(AppSettings(), SettingPlatform.ANDROID),
                                rows = emptyList(),
                                query = "example.org",
                            ),
                        ),
                        onIntent = {},
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                    )
                }
            }
        }
        assertTextCentredInField("example.org")
    }

    private fun assertTextCentredInField(value: String) {
        val field =
            composeRule
                .onAllNodesWithTag(SETTINGS_FIELD, useUnmergedTree = true)[0]
                .getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithText(value, useUnmergedTree = true)
        val bounds = text.getUnclippedBoundsInRoot()
        val layout = textLayout(value)
        val line = layout.getPathForRange(0, layout.layoutInput.text.length).getBounds()
        val lineMid = bounds.top.value + (line.top + line.bottom) / 2f
        val ink = layout.glyphInk()
        val inkMid = bounds.top.value + with(composeRule.density) { ((ink.top + ink.bottom) / 2f).toDp().value }
        val fieldMid = (field.top.value + field.bottom.value) / 2f
        assertTrue(abs(lineMid - fieldMid) <= 1f, "line centre $lineMid field centre $fieldMid")
        assertTrue(abs(inkMid - lineMid) <= 2f, "ink centre $inkMid line centre $lineMid")
    }

    private fun textLayout(value: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(value, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}
