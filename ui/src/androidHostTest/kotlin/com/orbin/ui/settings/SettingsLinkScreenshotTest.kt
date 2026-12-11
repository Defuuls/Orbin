package com.orbin.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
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
 * History beside Help and GitHub, at the window widths Design records.
 * The PNG goldens are not recorded here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsLinkScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun dark600() = capture("dark_600", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun dark700() = capture("dark_700", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun dark840() = capture("dark_840", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun dark1024() = capture("dark_1024", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun light600() = capture("light_600", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun light700() = capture("light_700", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun light840() = capture("light_840", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun light1024() = capture("light_1024", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun rtl840() = capture("rtl_840", AppearancePreference.Dark, 1f, rtl = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
    fun large1024() = capture("large_1024", AppearancePreference.Dark, LARGEST, rtl = false)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        rtl: Boolean,
    ) {
        val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    Column(Modifier.fillMaxWidth()) {
                        link("history", "History", LinkDestination.IN_APP, SettingsCopy.HISTORY)
                        link("help", "Help", LinkDestination.EXTERNAL, SettingsCopy.HELP)
                        link("github", "GitHub", LinkDestination.EXTERNAL, SettingsCopy.GITHUB)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_links_$name.png")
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

private const val LARGEST = 2f
