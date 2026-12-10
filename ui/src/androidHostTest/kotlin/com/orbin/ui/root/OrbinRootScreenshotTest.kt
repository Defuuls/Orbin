package com.orbin.ui.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabFlags
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The root's tab bar under each theme, right to left, and at the largest font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h300dp-mdpi")
class OrbinRootScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dark() = capture("dark", AppearancePreference.Dark)

    @Test
    fun amoled() = capture("amoled", AppearancePreference.Amoled)

    @Test
    fun light() = capture("light", AppearancePreference.Light)

    @Test
    fun darkRtl() = capture("dark_rtl", AppearancePreference.Dark, rtl = true)

    @Test
    fun darkLargestFont() = capture("dark_largest", AppearancePreference.Dark, textScale = LARGEST)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        rtl: Boolean = false,
        textScale: Float = 1f,
    ) {
        val state = RootTabsState(RootTab.Library, setOf(RootTab.Library), existingTab = RootTab.Library)
        composeRule.setContent {
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    OrbinRoot(
                        state = state,
                        onSelect = {},
                        existing = { tab -> Placeholder("Existing ${tab.name}") },
                        redesigned = { tab -> Placeholder("Redesigned ${tab.name}") },
                        flags = TabFlags(feed = false, boards = false, library = false, settings = false),
                        insets = WindowInsets(0.dp),
                    )
                }
            }
        }
        composeRule.onNodeWithTag(RootTags.ROOT).captureRoboImage("src/androidHostTest/screenshots/root_$name.png")
    }
}

@androidx.compose.runtime.Composable
private fun Placeholder(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(text, style = LocalTextRoles.current.body.copy(color = LocalScheme.current.text))
    }
}

private const val LARGEST = 2f
