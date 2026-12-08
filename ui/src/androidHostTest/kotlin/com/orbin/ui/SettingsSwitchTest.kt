package com.orbin.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.orbin.ui.settings.SettingsSwitchRow
import com.orbin.ui.settings.SettingsSwitchTags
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
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-mdpi")
class SettingsSwitchTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun offSwitchUsesTheDimTrackAndLeavesTheRowEnabled() {
        var checked = false
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Light) {
                SettingsSwitchRow(label = "Show previews", checked = false, onCheckedChange = { checked = it })
            }
        }
        val switch =
            composeRule.onAllNodesWithTag(SettingsSwitchTags.SWITCH, useUnmergedTree = true).apply {
                assertCountEquals(1)
            }[0]
        switch.assertWidthIsEqualTo(OrbinMetrics.SWITCH_TRACK_WIDTH.dp)
        switch.assertHeightIsEqualTo(OrbinMetrics.SWITCH_TRACK_HEIGHT.dp)
        val pixels = switch.captureToImage()
        assertEquals(LIGHT_OFF_THUMB, pixels.argb(THUMB_X, TRACK_MID))
        assertEquals(LIGHT_OFF_TRACK, pixels.argb(OFF_TRACK_X, TRACK_MID))
        composeRule.onNodeWithText("Show previews").performClick()
        assertEquals(true, checked)
    }

    @Test
    fun onSwitchKeepsTheVioletTrackAndWhiteThumb() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                SettingsSwitchRow(label = "Show previews", checked = true, onCheckedChange = {})
            }
        }
        val pixels =
            composeRule
                .onAllNodesWithTag(SettingsSwitchTags.SWITCH, useUnmergedTree = true)[0]
                .captureToImage()
        assertEquals(VIOLET_ICON, pixels.argb(TRACK_SAMPLE_X, TRACK_MID))
        assertEquals(WHITE, pixels.argb(ON_THUMB_X, TRACK_MID))
    }

    @Test
    fun disabledRowIsNotASecondOffState() {
        var checked = false
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Light) {
                SettingsSwitchRow(
                    label = "Show previews",
                    checked = false,
                    onCheckedChange = { checked = it },
                    enabled = false,
                )
            }
        }
        composeRule.onNodeWithText("Show previews").assertIsNotEnabled()
        assertFalse(checked)
    }
}

private fun ImageBitmap.argb(
    x: Int,
    y: Int,
): Int {
    val buffer = IntArray(1)
    readPixels(buffer, startX = x, startY = y, width = 1, height = 1)
    return buffer[0]
}

private const val THUMB_X = 14
private const val ON_THUMB_X = 34
private const val TRACK_MID = 14
private const val TRACK_SAMPLE_X = 8
private const val OFF_TRACK_X = 40
private const val LIGHT_OFF_THUMB = 0xFF8F89AD.toInt()
private const val LIGHT_OFF_TRACK = 0xFFFFFFFF.toInt()
private const val VIOLET_ICON = 0xFF8B5CF6.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
