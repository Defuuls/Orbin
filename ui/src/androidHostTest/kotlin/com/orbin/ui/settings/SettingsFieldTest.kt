package com.orbin.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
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
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-mdpi")
class SettingsFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aLatinValueSitsOnTheVerticalCentreOfTheField() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    DraftField(label = "Address", text = "example.org", onChange = {})
                }
            }
        }
        val field = composeRule.onNodeWithTag(SETTINGS_FIELD, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithTag(SETTINGS_FIELD_TEXT, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val fieldMid = (field.top.value + field.bottom.value) / 2f
        val textMid = (text.top.value + text.bottom.value) / 2f
        assertTrue(field.bottom.value - field.top.value > text.bottom.value - text.top.value + 4f)
        assertTrue(abs(fieldMid - textMid) <= 1f)
    }
}
