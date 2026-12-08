package com.orbin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.settings.SiteRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.theme.redesignedAccent
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class SettingsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark() = capture("dark", AppearancePreference.Dark, 1f)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f)

    @Test fun light() = capture("light", AppearancePreference.Light, 1f)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGE)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGE)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGE)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
    ) {
        val page = previewPage()
        composeRule.setContent {
            OrbinTheme(
                preference = preference,
                textScale = textScale,
                accent =
                    redesignedAccent(
                        page.snapshot.settings.syncDynamicColor,
                        page.snapshot.settings.accentTheme.name,
                        page.snapshot.settings.customColorArgb,
                    ),
            ) {
                Box(Modifier.size(390.dp, 844.dp)) {
                    SettingsScreen(ScreenState.Content(page), onIntent = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_$name.png")
    }
}

private fun previewPage(): SettingsPage {
    val snapshot =
        SettingsSnapshot(
            settings =
                AppSettings(
                    saveBrowsingHistory = false,
                    syncDynamicColor = true,
                    accentTheme = AccentTheme.TEAL,
                    customColorArgb = 0xFF1E88E5,
                ),
            device = SettingPlatform.ANDROID,
            dnsFallback = true,
            imageCacheLabel = "12 MB",
            videoCacheLabel = "1 MB",
            versionName = "1-Test",
            layoutName = "Cards",
        )
    return SettingsPage(
        snapshot = snapshot,
        rows = SettingsCatalog.rows(snapshot),
        sites = listOf(SiteRow("site:example.org", "example.org", readable = true)),
        removedHosts = listOf("gone.example"),
    )
}

private const val LARGE = 2f
