package com.orbin.ui.scrim

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Caption band and the 24 dp fade, over a mid-tone image, in each theme and at the largest font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h800dp-mdpi")
class CaptionScrimScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun light() = capture("light", AppearancePreference.Light, 1f)

    @Test fun dark() = capture("dark", AppearancePreference.Dark, 1f)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGEST)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGEST)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGEST)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = scale) {
                Box(Modifier.width(FRAME_WIDTH.dp).height(FRAME_HEIGHT.dp).background(MID_TONE)) {
                    CaptionScrim(
                        caption = "Caption on the media stays inside the band",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/caption_scrim_$name.png")
    }
}

private const val LARGEST = 2f
private const val FRAME_WIDTH = 340
private const val FRAME_HEIGHT = 220
private val MID_TONE = Color(0xFF808080)
