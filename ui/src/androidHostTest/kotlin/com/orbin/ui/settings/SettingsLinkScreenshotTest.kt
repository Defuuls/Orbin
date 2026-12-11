package com.orbin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.settings.LinkDestination
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsSection
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Link rows only. The goldens are not recorded here; Design records them.
 * Missing files: settings_link_rows_dark.png, settings_link_rows_dark_rtl.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h400dp-mdpi")
class SettingsLinkScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark() = capture(LayoutDirection.Ltr, "src/androidHostTest/screenshots/settings_link_rows_dark.png")

    @Test fun darkRtl() =
        capture(
            LayoutDirection.Rtl,
            "src/androidHostTest/screenshots/settings_link_rows_dark_rtl.png",
        )

    private fun capture(
        direction: LayoutDirection,
        golden: String,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp)) {
                        Column {
                            link("history", "History", LinkDestination.IN_APP, SettingsCopy.HISTORY)
                            link("help", "Help", LinkDestination.EXTERNAL, SettingsCopy.HELP)
                            link("github", "GitHub", LinkDestination.EXTERNAL, SettingsCopy.GITHUB)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(golden)
    }
}

@androidx.compose.runtime.Composable
private fun link(
    id: String,
    label: String,
    destination: LinkDestination,
    copy: SettingsCopy,
) {
    SettingsRows(
        SettingRow(
            id = id,
            section = SettingsSection.ABOUT,
            label = copy,
            value = SettingValue.Link(destination),
        ),
        label,
        null,
        {},
        "",
        "",
    )
}
