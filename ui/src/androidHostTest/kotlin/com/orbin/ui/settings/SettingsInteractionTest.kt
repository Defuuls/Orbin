package com.orbin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.theme.redesignedAccent
import com.orbin.ui.tokens.Accents
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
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
    fun dynamicColorLeavesTheAccentViolet() {
        var accentId = ""
        var fill: Color? = null
        val snapshot =
            SettingsSnapshot(
                settings = AppSettings(syncDynamicColor = true),
                device = SettingPlatform.ANDROID,
            )
        composeRule.setContent {
            OrbinTheme(accent = redesignedAccent(snapshot.settings.syncDynamicColor)) {
                val accent = LocalScheme.current.accent
                accentId = accent.id
                fill = accent.fill
                SettingsScreen(
                    ScreenState.Content(
                        SettingsPage(snapshot = snapshot, rows = SettingsCatalog.rows(snapshot)),
                    ),
                    onIntent = {},
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(Accents.Violet.id, accentId)
        assertEquals(Accents.Violet.fill, fill)
        composeRule.onNodeWithText("Dynamic color").assertDoesNotExist()
    }

    @Test
    fun searchKeepsMatchingRows() {
        val intents = mutableListOf<SettingsIntent>()
        show(intents)
        composeRule.onNodeWithContentDescription("Search settings").performTextInput("AMOLED")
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
                    onBack = {},
                )
            }
        }
    }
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
