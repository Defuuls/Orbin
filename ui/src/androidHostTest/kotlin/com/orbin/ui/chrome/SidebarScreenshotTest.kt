package com.orbin.ui.chrome

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabFlags
import com.orbin.ui.root.OrbinRoot
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rail and sidebar goldens named in the sidebar spec. PNGs are recorded later; this test does not add them.
 * Capture runs only while recording, or when a golden is already on disk, so verify stays green until Design records.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SidebarScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun sidebarDark600() = capture("sidebar_dark_600", AppearancePreference.Dark, 1f, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun sidebarLight600() = capture("sidebar_light_600", AppearancePreference.Light, 1f, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun sidebarDark840() = capture("sidebar_dark_840", AppearancePreference.Dark, 1f, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun sidebarLight840() = capture("sidebar_light_840", AppearancePreference.Light, 1f, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun sidebarDark1024() = capture("sidebar_dark_1024", AppearancePreference.Dark, 1f, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun sidebarLight1024() = capture("sidebar_light_1024", AppearancePreference.Light, 1f, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun sidebarRtl840() = capture("sidebar_rtl_840", AppearancePreference.Dark, 1f, rtl = true, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
    fun sidebarLarge1024() = capture("sidebar_large_1024", AppearancePreference.Dark, LARGE, rtl = false, rail = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun railDark700() = capture("rail_dark_700", AppearancePreference.Dark, 1f, rtl = false, rail = true)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun railLight700() = capture("rail_light_700", AppearancePreference.Light, 1f, rtl = false, rail = true)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun railRtl700() = capture("rail_rtl_700", AppearancePreference.Dark, 1f, rtl = true, rail = true)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h900dp-mdpi")
    fun railLarge700() = capture("rail_large_700", AppearancePreference.Dark, LARGE, rtl = false, rail = true)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
        rail: Boolean,
    ) {
        val state = RootTabsState(RootTab.Home, setOf(RootTab.Home), existingTab = RootTab.Home)
        val favorite = SideFavorite("fourchan", "g", "g", "Technology board with a long name")
        composeRule.setContent {
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = scale, reduceMotion = true) {
                    OrbinRoot(
                        state = state,
                        onSelect = {},
                        existing = {
                            OrbinTwoPane(
                                selected = false,
                                onCloseDetail = {},
                                onBack = {},
                                modifier = Modifier.fillMaxSize(),
                                list = { BasicText("List") },
                                detail = { BasicText("Thread") },
                                detailEmpty = { BasicText("Empty") },
                            )
                        },
                        redesigned = {},
                        flags = TabFlags(feed = false, boards = false, library = false, settings = false),
                        insets = WindowInsets(0.dp),
                        favorites = listOf(favorite),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        if (name.endsWith("_600")) {
            composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).assertIsDisplayed()
            composeRule.onNodeWithTag(ChromeTags.SIDE_COLUMN).assertDoesNotExist()
        } else {
            composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).assertDoesNotExist()
            composeRule.onNodeWithTag(ChromeTags.SIDE_COLUMN).assertIsDisplayed()
        }
        if (rail) {
            composeRule.onNodeWithTag(ChromeTags.SIDE_FAVORITES).assertDoesNotExist()
            composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
        }
        if (name.contains("840") && !rail) {
            composeRule.onNodeWithTag(ChromeTags.SIDE_FAVORITES).assertIsDisplayed()
            composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
        }
        if (name.contains("1024")) {
            composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertIsDisplayed()
        }
        val path = "src/androidHostTest/screenshots/$name.png"
        val recording = System.getProperty("roborazzi.test.record") == "true"
        if (recording || File(path).isFile) {
            composeRule.onRoot().captureRoboImage(path)
        }
    }

    private companion object {
        const val LARGE = 2f
    }
}
