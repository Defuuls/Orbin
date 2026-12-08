package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Jump pill and inline "+N new" in light, dark, and AMOLED, at the largest font, and in RTL. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h400dp-mdpi")
class NewCountPillScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun light() = capture("light", AppearancePreference.Light, 1f, LayoutDirection.Ltr)

    @Test fun dark() = capture("dark", AppearancePreference.Dark, 1f, LayoutDirection.Ltr)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f, LayoutDirection.Ltr)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGEST, LayoutDirection.Ltr)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGEST, LayoutDirection.Ltr)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGEST, LayoutDirection.Ltr)

    @Test fun lightRtl() = capture("light_rtl", AppearancePreference.Light, 1f, LayoutDirection.Rtl)

    @Test fun darkRtl() = capture("dark_rtl", AppearancePreference.Dark, 1f, LayoutDirection.Rtl)

    @Test fun amoledRtl() = capture("amoled_rtl", AppearancePreference.Amoled, 1f, LayoutDirection.Rtl)

    @Test fun lightLargeRtl() = capture("light_large_rtl", AppearancePreference.Light, LARGEST, LayoutDirection.Rtl)

    @Test fun darkLargeRtl() = capture("dark_large_rtl", AppearancePreference.Dark, LARGEST, LayoutDirection.Rtl)

    @Test fun amoledLargeRtl() = capture("amoled_large_rtl", AppearancePreference.Amoled, LARGEST, LayoutDirection.Rtl)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        direction: LayoutDirection,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = scale) {
                    val scheme = LocalScheme.current
                    Column(
                        Modifier
                            .width(FRAME_WIDTH.dp)
                            .height(FRAME_HEIGHT.dp)
                            .background(scheme.ground),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.Start,
                    ) {
                        OrbinNewCountPill(count = 12, onClick = {})
                        OrbinNewCount(12)
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/new_count_$name.png")
    }
}

private const val LARGEST = 2f
private const val FRAME_WIDTH = 280
private const val FRAME_HEIGHT = 140
