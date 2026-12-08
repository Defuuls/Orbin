package com.orbin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.ui.theme.OrbinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsCopyTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsStringsUseApostrophesNotBackslashes() {
        val xml = File("src/commonMain/composeResources/values/strings_settings.xml").readText()
        assertFalse(xml.contains("\\"), xml.lineSequence().firstOrNull { '\\' in it } ?: "backslash")
        var resolved by mutableStateOf("")
        composeRule.setContent {
            OrbinTheme {
                resolved = settingsText(SettingsCopy.OWN_PLAYBACK)
            }
        }
        composeRule.waitForIdle()
        assertEquals("Use this scope's own playback", resolved)
        assertFalse('\\' in resolved)
    }
}
