package com.orbin.ui.media

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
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

/**
 * The 16 dp EyeOff cover, cropped so the glyph can be checked in each theme.
 * Recorded at 3x so the gaps between the pupil, the eye strokes, and the slash are visible.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-xxhdpi")
class SpoilerCoverScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark() = capture("dark", AppearancePreference.Dark)

    @Test fun light() = capture("light", AppearancePreference.Light)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled)

    private fun capture(
        name: String,
        preference: AppearancePreference,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference) {
                MediaImage(
                    media =
                        MediaVisual(
                            width = 1,
                            height = 1,
                            kind = MediaKind.Still,
                            spoiler = true,
                            description = "Hidden",
                        ),
                    revealed = false,
                    onReveal = {},
                    onRetry = {},
                    modifier = Modifier.size(64.dp),
                )
            }
        }
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/spoiler_cover_$name.png")
    }
}
