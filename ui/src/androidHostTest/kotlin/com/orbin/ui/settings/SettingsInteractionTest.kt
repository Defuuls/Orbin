package com.orbin.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsNotice
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSection
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.state.ScreenState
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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h2000dp-mdpi")
class SettingsInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun togglingAmoledSendsTheIntentAndTheSwitchIsTheSpecSize() {
        val intents = mutableListOf<SettingsIntent>()
        show(intents)
        composeRule.onNodeWithText("AMOLED black").performClick()
        assertEquals(SettingsIntent.Toggle("amoled"), intents.single())
        composeRule
            .onAllNodesWithTag(SettingsSwitchTags.SWITCH, useUnmergedTree = true)[0]
            .assertWidthIsEqualTo(OrbinMetrics.SWITCH_TRACK_WIDTH.dp)
            .assertHeightIsEqualTo(OrbinMetrics.SWITCH_TRACK_HEIGHT.dp)
    }

    @Test
    fun aDisabledRowDoesNotToggle() {
        val intents = mutableListOf<SettingsIntent>()
        show(intents)
        composeRule.onNodeWithText("Mark read on scroll").assertIsNotEnabled()
        assertTrue(intents.none { it is SettingsIntent.Toggle && it.id == "markReadOnScroll" })
    }

    @Test
    fun aChoiceOpensAndSelects() {
        val intents = mutableListOf<SettingsIntent>()
        show(intents)
        composeRule.onNodeWithText("Theme").performClick()
        composeRule.onNodeWithText("Dark").performClick()
        assertEquals(SettingsIntent.OpenChoice("themeMode"), intents[0])
        assertEquals(SettingsIntent.Choose("themeMode", AppThemeMode.DARK.ordinal), intents[1])
    }

    @Test
    fun anOffSwitchDimsTheCopyAndNotTheControl() {
        assertEquals(OFF_SWITCH_COPY_ALPHA, settingsCopyAlpha(enabled = true, switchOn = false))
        assertEquals(0.6f, OFF_SWITCH_COPY_ALPHA)
        assertEquals(OrbinMetrics.DISABLED_ROW_ALPHA, settingsCopyAlpha(enabled = false, switchOn = false))
        assertEquals(0.38f, OrbinMetrics.DISABLED_ROW_ALPHA)
        assertEquals(1f, settingsControlAlpha(enabled = true))
        assertEquals(OrbinMetrics.DISABLED_ROW_ALPHA, settingsControlAlpha(enabled = false))
        assertNotEquals(
            settingsCopyAlpha(enabled = true, switchOn = false),
            settingsCopyAlpha(enabled = false, switchOn = false),
        )
    }

    @Test
    fun anOffRowDimsTheLabelAndSummaryAndLeavesTheSwitch() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Column(Modifier.width(390.dp)) {
                    SettingsRows(switchRow("off", on = false), "AMOLED black", "Black ground", { _ -> }, "", "")
                    SettingsRows(switchRow("on", on = true), "Peek media", "Hold a thumbnail", { _ -> }, "", "")
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(
            OFF_SWITCH_COPY_ALPHA,
            composeRule.onNodeWithText("AMOLED black", useUnmergedTree = true).renderedAlpha(),
        )
        assertEquals(
            OFF_SWITCH_COPY_ALPHA,
            composeRule.onNodeWithText("Black ground", useUnmergedTree = true).renderedAlpha(),
        )
        composeRule.onNodeWithText("Peek media", useUnmergedTree = true).assertNotDimmed()
        composeRule.onNodeWithText("Hold a thumbnail", useUnmergedTree = true).assertNotDimmed()
        val switches = composeRule.onAllNodesWithTag(SettingsSwitchTags.SWITCH, useUnmergedTree = true)
        switches[0].assertNotDimmed()
        switches[1].assertNotDimmed()
    }

    @Test
    fun colorRowsStayOffTheRedesignedScreen() {
        val snapshot =
            SettingsSnapshot(
                settings = AppSettings(syncDynamicColor = true, customColorArgb = 0xFF1E88E5),
                device = SettingPlatform.ANDROID,
            )
        composeRule.setContent {
            OrbinTheme {
                SettingsScreen(
                    ScreenState.Content(
                        SettingsPage(snapshot = snapshot, rows = SettingsCatalog.rows(snapshot)),
                    ),
                    onIntent = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dynamic color").assertDoesNotExist()
        composeRule.onNodeWithText("Accent").assertDoesNotExist()
        composeRule.onNodeWithText("Custom color").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Search settings").assertExists()
    }

    @Test
    fun searchKeepsMatchingRows() {
        val intents = mutableListOf<SettingsIntent>()
        show(intents)
        composeRule.onNodeWithContentDescription("Search settings").performTextInput("AMOLED")
        composeRule.waitForIdle()
        assertTrue(intents.any { it is SettingsIntent.Query })
    }

    @Test
    fun iosOmitsTheUpdatesSection() {
        show(mutableListOf(), SettingPlatform.IOS)
        composeRule.onNodeWithText("Updates").assertDoesNotExist()
        composeRule.onNodeWithText("Save search history").assertDoesNotExist()
        composeRule.onNodeWithText("Sync with iCloud").assertIsEnabled()
    }

    @Test
    fun everyCopyKeyHasASentence() {
        assertTrue(SettingsCopyText.coversEveryKey())
    }

    @Test
    fun strictDnsTellsTheReaderWhyALinkStaysClosed() {
        val snapshot = SettingsSnapshot(AppSettings(strictDohEnabled = true), SettingPlatform.ANDROID)
        composeRule.setContent {
            OrbinTheme {
                SettingsScreen(
                    ScreenState.Content(
                        SettingsPage(
                            snapshot = snapshot,
                            rows = SettingsCatalog.rows(snapshot).filter { it.value is SettingValue.Link },
                            notice = SettingsNotice.Plain(SettingsCopy.LINK_DNS),
                        ),
                    ),
                    onIntent = {},
                )
            }
        }
        composeRule.onNodeWithText(LINK_DNS_SENTENCE).assertExists()
    }

    private fun show(
        intents: MutableList<SettingsIntent>,
        device: SettingPlatform = SettingPlatform.ANDROID,
    ) {
        val snapshot =
            SettingsSnapshot(
                settings = AppSettings(saveBrowsingHistory = false),
                device = device,
                deviceSync =
                    com.orbin.presentation.settings
                        .DeviceSyncState(available = true),
                layoutName = "Cards",
            )
        val wanted =
            setOf("amoled", "markReadOnScroll", "themeMode", "cloudSyncEnable", "saveSearchHistory", "updateOnLaunch")
        var page by mutableStateOf(
            SettingsPage(
                snapshot = snapshot,
                rows = SettingsCatalog.rows(snapshot).filter { it.id in wanted },
            ),
        )
        composeRule.setContent {
            OrbinTheme {
                SettingsScreen(
                    ScreenState.Content(page),
                    onIntent = { intent ->
                        intents += intent
                        page = reduce(page, intent)
                    },
                )
            }
        }
    }
}

private const val LINK_DNS_SENTENCE =
    "This link stays closed. Strict encrypted DNS is on, and opening it would use the device's DNS."

private fun switchRow(
    id: String,
    on: Boolean,
) = SettingRow(
    id = id,
    section = SettingsSection.APPEARANCE,
    label = SettingsCopy.AMOLED,
    enabled = true,
    value = SettingValue.Switch(on),
)

/** Opacity of the first graphics layer drawn over this node. Fails when the node is not faded. */
private fun androidx.compose.ui.test.SemanticsNodeInteraction.renderedAlpha(): Float {
    val node = fetchSemanticsNode()
    var layout: Any? = node.invokeNoArg { it.startsWith("getLayoutNode$") }
    while (layout != null) {
        val modifier = layout.javaClass.getMethod("getModifier").invoke(layout) as Modifier
        val alpha = modifier.graphicsLayerAlpha()
        if (alpha != null) return alpha
        layout = layout.invokeNoArg { it.startsWith("getParent$") }
    }
    error("No graphics-layer alpha on this node")
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertNotDimmed() {
    assertEquals(1f, renderedAlpha())
}

private fun Any.invokeNoArg(match: (String) -> Boolean): Any? =
    javaClass.methods
        .firstOrNull { it.parameterCount == 0 && match(it.name) }
        ?.invoke(this)

private fun Modifier.graphicsLayerAlpha(): Float? {
    var found: Float? = null
    foldIn(Unit) { _, element ->
        val type = element.javaClass
        val name = type.name
        if (name.endsWith("GraphicsLayerElement") || name.endsWith("SimpleGraphicsLayerModifier")) {
            val alpha = type.getMethod("getAlpha")
            alpha.isAccessible = true
            found = alpha.invoke(element) as Float
        }
    }
    return found
}

private fun reduce(
    page: SettingsPage,
    intent: SettingsIntent,
): SettingsPage =
    when (intent) {
        is SettingsIntent.OpenChoice -> page.copy(openChoiceId = intent.id)
        is SettingsIntent.CloseChoice -> page.copy(openChoiceId = null)
        is SettingsIntent.Choose -> page.copy(openChoiceId = null)
        is SettingsIntent.Query -> page.copy(query = intent.text)
        else -> page
    }
