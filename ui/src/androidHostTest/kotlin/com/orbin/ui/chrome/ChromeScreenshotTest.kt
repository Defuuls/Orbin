package com.orbin.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.nav.RootTab
import com.orbin.ui.state.StateIcon
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Top bar, nav, tabs, and sheet in dark, light, AMOLED, and at the largest font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1600dp-mdpi")
class ChromeScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark() = capture("dark", AppearancePreference.Dark, 1f)

    @Test fun light() = capture("light", AppearancePreference.Light, 1f)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGEST)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGEST)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGEST)

    @Test
    fun darkRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    OrbinTopBar(
                        title = "Thread",
                        back = BarAction(OrbinIcons.Back, "Back") {},
                        insets = WindowInsets(top = OrbinMetrics.TOP_INSET_ANDROID.dp),
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/chrome_dark_rtl.png")
    }

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = scale) {
                ChromeSample()
            }
        }
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/chrome_$name.png")
    }
}

@Composable
private fun ChromeSample() {
    val scheme = LocalScheme.current
    Column(Modifier.width(390.dp).background(scheme.ground)) {
        OrbinTopBar(
            title = "A title long enough that it must ellipsize beside the icon buttons",
            back = BarAction(OrbinIcons.Back, "Back") {},
            actions =
                listOf(
                    BarAction(OrbinIcons.Search, "Search") {},
                    BarAction(OrbinIcons.Refresh, "Refresh", secondary = true) {},
                ),
            overflow = listOf(BarAction(OrbinIcons.Sort, "Sort") {}),
            insets = WindowInsets(top = OrbinMetrics.TOP_INSET_ANDROID.dp),
        )
        OrbinTabs(
            tabs =
                listOf(
                    OrbinTabSpec("posts", "Posts"),
                    OrbinTabSpec("catalog", "Catalog"),
                    OrbinTabSpec("archive", "Archive"),
                    OrbinTabSpec("long", "A very long board name"),
                ),
            selectedId = "catalog",
            onSelect = {},
            modifier = Modifier.fillMaxWidth(),
        )
        OrbinSheet(onDismiss = {}, reserveIconSlot = true) {
            OrbinSheetRow(label = "Dark", selected = true, onClick = {}, icon = OrbinIcons.Layout)
            OrbinSheetRow(label = "Light", selected = false, onClick = {})
            OrbinSheetRow(label = "AMOLED", selected = false, onClick = {}, icon = OrbinIcons.Watch)
        }
        Row {
            OrbinIconButton(icon = OrbinIcons.Previous, label = "Previous", onClick = {})
            OrbinIconButton(icon = OrbinIcons.Share, label = "Share", onClick = {})
            OrbinIconButton(icon = OrbinIcons.OpenExternal, label = "Open", onClick = {})
            OrbinIconButton(icon = OrbinIcons.Image, label = "Image", onClick = {})
            OrbinIconButton(icon = OrbinIcons.Chat, label = "Chat", onClick = {})
            Box(Modifier.size(OrbinMetrics.ICON_BUTTON.dp), contentAlignment = Alignment.Center) {
                Image(
                    imageVector = OrbinIcons.Chat,
                    contentDescription = "Chat at 16",
                    modifier = Modifier.size(OrbinMetrics.ICON.dp),
                    colorFilter = ColorFilter.tint(scheme.text),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StateIcon(OrbinIcons.HomeEmpty, Modifier.padding(OrbinMetrics.SCREEN.dp))
            StateIcon(OrbinIcons.Boards, Modifier.padding(OrbinMetrics.SCREEN.dp))
            StateIcon(OrbinIcons.NoConnection, Modifier.padding(OrbinMetrics.SCREEN.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(
                OrbinIcons.NoConnection to "No connection",
                OrbinIcons.Boards to "Boards",
                OrbinIcons.EyeOff to "Hidden",
                OrbinIcons.Refresh to "Refresh",
                OrbinIcons.Sort to "Sort",
                OrbinIcons.Library to "Library",
            ).forEach { (glyph, name) ->
                Glyph(glyph, name, OrbinMetrics.ICON_DEFAULT.dp)
                Glyph(glyph, name, OrbinMetrics.ICON.dp)
            }
        }
        OrbinBottomNav(selected = RootTab.Home, onSelect = {}, insets = WindowInsets(0.dp))
    }
}

@Composable
private fun Glyph(
    icon: ImageVector,
    name: String,
    size: androidx.compose.ui.unit.Dp,
) {
    val scheme = LocalScheme.current
    Box(Modifier.size(OrbinMetrics.ICON_BUTTON.dp), contentAlignment = Alignment.Center) {
        Image(
            imageVector = icon,
            contentDescription = "$name at ${size.value.toInt()}",
            modifier = Modifier.size(size),
            colorFilter = ColorFilter.tint(scheme.text),
        )
    }
}

private const val LARGEST = 2f
