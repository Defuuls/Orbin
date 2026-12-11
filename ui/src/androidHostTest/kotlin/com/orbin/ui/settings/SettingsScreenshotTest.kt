package com.orbin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSection
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.settings.SiteRow
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h12000dp-mdpi")
class SettingsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark() = capture("dark", AppearancePreference.Dark, 1f)

    @Test fun darkRtl() = capture("dark_rtl", AppearancePreference.Dark, 1f, LayoutDirection.Rtl)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f)

    @Test fun light() = capture("light", AppearancePreference.Light, 1f)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGE)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGE)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGE)

    @Test fun switchDark() = captureSwitches("switch_dark", AppearancePreference.Dark)

    @Test fun switchAmoled() = captureSwitches("switch_amoled", AppearancePreference.Amoled)

    @Test fun switchLight() = captureSwitches("switch_light", AppearancePreference.Light)

    @Test fun disabledDark() = captureDisabled("disabled_dark")

    @Test fun loadingDark() = captureState("loading_dark", ScreenState.Loading)

    @Test fun emptyDark() = captureState("empty_dark", ScreenState.Empty(MessageKey.EMPTY_NO_SITES))

    @Test fun emptyDarkRtl() =
        captureState(
            "empty_dark_rtl",
            ScreenState.Empty(MessageKey.EMPTY_NO_SITES),
            LayoutDirection.Rtl,
        )

    @Test fun darkRtlHebrew() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(WIDTH.dp)) {
                        SettingsSites(
                            previewPage().copy(siteDraft = "שלום", sites = emptyList(), removedHosts = emptyList()),
                            onIntent = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_dark_rtl_hebrew.png")
    }

    @Test fun errorDark() =
        captureState(
            "error_dark",
            ScreenState.Failed(UiError(MessageKey.ERROR_OFFLINE_TITLE, MessageKey.ERROR_OFFLINE_DETAIL)),
        )

    @Test fun typedDark() =
        capture("typed_dark", AppearancePreference.Dark, 1f, page = previewPage().copy(query = "example.org"))

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h120dp-mdpi")
    fun postFiltersDark600() {
        val row =
            SettingRow(
                id = "postFilterRules",
                section = SettingsSection.READING,
                label = SettingsCopy.FILTER_RULES,
                value = SettingValue.Action(""),
            )
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.width(600.dp)) {
                    SettingsRows(row, "Post filters", null, {}, "", "")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_post_filters_dark_600.png")
    }

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        direction: LayoutDirection = LayoutDirection.Ltr,
        page: SettingsPage = previewPage(),
    ) {
        val blocks = page.rows.size + page.sites.size + page.removedHosts.size + SECTIONS
        val row = if (textScale > 1f) LARGE_ROW else ROW
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    Box(Modifier.size(WIDTH.dp, (CHROME + blocks * row).dp)) {
                        SettingsScreen(ScreenState.Content(page), onIntent = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_$name.png")
    }

    private fun captureState(
        name: String,
        state: ScreenState<SettingsPage>,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(WIDTH.dp)) {
                        SettingsScreen(state, onIntent = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onNodeWithTag(
                SETTINGS_CONTENT,
            ).captureRoboImage("src/androidHostTest/screenshots/settings_$name.png")
    }

    private fun captureSwitches(
        name: String,
        preference: AppearancePreference,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference) {
                Column(Modifier.width(WIDTH.dp)) {
                    SettingsRows(switchRow("off", on = false), "AMOLED black", "Black ground", { _ -> }, "", "")
                    SettingsRows(switchRow("on", on = true), "Peek media", "Hold a thumbnail", { _ -> }, "", "")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_$name.png")
    }

    private fun captureDisabled(name: String) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Column(Modifier.width(WIDTH.dp)) {
                    SettingsRows(
                        switchRow("disabled", on = false, enabled = false),
                        "Mark read on scroll",
                        "Turn on browsing history to mark threads read as you scroll.",
                        { _ -> },
                        "",
                        "",
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/settings_$name.png")
    }
}

private fun switchRow(
    id: String,
    on: Boolean,
    enabled: Boolean = true,
) = SettingRow(
    id = id,
    section = SettingsSection.APPEARANCE,
    label = SettingsCopy.AMOLED,
    enabled = enabled,
    value = SettingValue.Switch(on),
)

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
        // Link rows have their own capture. This page stays the one the recorded goldens show.
        rows = SettingsCatalog.rows(snapshot).filter { it.value !is SettingValue.Link },
        sites = listOf(SiteRow("site:example.org", "example.org", readable = true)),
        removedHosts = listOf("gone.example"),
    )
}

private const val LARGE = 2f
private const val WIDTH = 390
private const val CHROME = 160
private const val ROW = 54
private const val LARGE_ROW = 66
private const val SECTIONS = 14
