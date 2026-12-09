package com.orbin.ui.keyboard

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Focus-ring goldens. 600 dp is the phone layout: one column, no detail pane. Wider windows
 * stay one column here, because this screen does not own a second pane.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class KeyboardFocusScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun dark600() = capture("dark_600", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun light600() = capture("light_600", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun dark700() = capture("dark_700", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun light700() = capture("light_700", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun dark840() = capture("dark_840", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun light840() = capture("light_840", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun dark1024() = capture("dark_1024", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun light1024() = capture("light_1024", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun rtl840() = capture("rtl_840", AppearancePreference.Dark, 1f, rtl = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h800dp-mdpi")
    fun large1024() = capture("large_1024", AppearancePreference.Dark, LARGE, rtl = false)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
    ) {
        val titles =
            if (rtl) {
                listOf(keyboardRtlTitle(), keyboardRtlTitle(), "Latin title")
            } else {
                listOf("First thread", "Second thread", "Third thread")
            }
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                OrbinTheme(preference = preference, textScale = scale) {
                    KeyboardFocusSample(titles, Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/keyboard_focus_$name.png")
    }

    private companion object {
        const val LARGE = 2f
    }
}
