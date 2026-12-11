package com.orbin.ui.chrome

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.nav.RootTab
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Bottom nav at 2x on a 360 dp screen. Settings stays on one line. A long label ellipsizes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h240dp-mdpi")
class BottomNavScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun darkLarge360() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                OrbinBottomNav(selected = RootTab.Settings, onSelect = {}, insets = WindowInsets(0.dp))
            }
        }
        composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).captureRoboImage(
            "src/androidHostTest/screenshots/bottom_nav_2x_360.png",
        )
    }

    @Test
    fun darkLarge360LongLabel() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                OrbinBottomNav(
                    selected = RootTab.Settings,
                    onSelect = {},
                    insets = WindowInsets(0.dp),
                    labelOf = { tab ->
                        if (tab == RootTab.Settings) "Settings and preferences" else tab.name
                    },
                )
            }
        }
        composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).captureRoboImage(
            "src/androidHostTest/screenshots/bottom_nav_2x_long_label.png",
        )
    }
}
