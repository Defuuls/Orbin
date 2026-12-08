package com.orbin.uinext

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.uinext.components.NextAccentTheme
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.components.OrbinFilledButton
import com.orbin.uinext.components.canonicalNextPalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lime is a built-in palette and is not a violet. The filled control uses that fill. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w200dp-h120dp-xhdpi")
class LimePaletteScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun darkLimeFilledButton() {
        composeRule.setContent {
            NextTheme(
                darkTheme = true,
                palette = canonicalNextPalette(dark = true, amoled = false, accentTheme = NextAccentTheme.LIME),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    OrbinFilledButton(label = "Retry", onClick = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/lime_filled_button_dark.png")
    }
}
