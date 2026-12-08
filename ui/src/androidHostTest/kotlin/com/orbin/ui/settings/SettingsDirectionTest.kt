package com.orbin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.core.model.AppSettings
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.settings.SiteRow
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-mdpi")
class SettingsDirectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aHostRowSitsOnTheStartEdgeInLtr() = assertHostOnTheStartEdge(LayoutDirection.Ltr)

    @Test
    fun aHostRowSitsOnTheStartEdgeInRtl() = assertHostOnTheStartEdge(LayoutDirection.Rtl)

    @Test
    fun typedLatinFieldTextSitsOnTheLeftEdgeInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    DraftField(label = "Address", text = "example.org", onChange = {})
                }
            }
        }
        val field = composeRule.onNodeWithTag(SETTINGS_FIELD, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithText("example.org", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(field.left.value, text.left.value, 1f)
    }

    private fun assertHostOnTheStartEdge(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp).testTag("host-row")) {
                        SettingsSites(
                            SettingsPage(
                                snapshot = SettingsSnapshot(AppSettings(), SettingPlatform.ANDROID),
                                rows = emptyList(),
                                sites = listOf(SiteRow("site:example.org", "example.org", readable = true)),
                            ),
                            onIntent = {},
                        )
                    }
                }
            }
        }
        val row = composeRule.onNodeWithTag("host-row").getUnclippedBoundsInRoot()
        val host =
            composeRule
                .onNodeWithText(
                    "example.org",
                    substring = true,
                    useUnmergedTree = true,
                ).getUnclippedBoundsInRoot()
        val inset = OrbinMetrics.SCREEN.toFloat()
        if (direction == LayoutDirection.Ltr) {
            assertEquals(row.left.value + inset, host.left.value, 1f)
        } else {
            assertEquals(row.right.value - inset, host.right.value, 1f)
        }
    }
}
