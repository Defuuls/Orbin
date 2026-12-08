package com.orbin.uisync

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.theme.nonDynamicFallbackScheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Filled buttons and the checked switch read the fill role, not the text primary. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilledControlColorTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lightFilledButtonAndCheckedSwitchResolveToVioletWithWhite() {
        assertFilledControls(dark = false)
    }

    @Test
    fun darkFilledButtonAndCheckedSwitchResolveToVioletWithWhite() {
        assertFilledControls(dark = true)
    }

    private fun assertFilledControls(dark: Boolean) {
        val resolved = arrayOfNulls<Color>(5)
        composeRule.setContent {
            MaterialTheme(colorScheme = nonDynamicFallbackScheme(dark)) {
                val button =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                val switch =
                    SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        checkedIconColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                resolved[0] = button.containerColor
                resolved[1] = button.contentColor
                resolved[2] = switch.checkedTrackColor
                resolved[3] = switch.checkedThumbColor
                resolved[4] = switch.checkedIconColor
            }
        }
        assertThat(resolved[0]).isEqualTo(Color(0xFF7C3AED))
        assertThat(resolved[1]).isEqualTo(Color.White)
        assertThat(resolved[2]).isEqualTo(Color(0xFF7C3AED))
        assertThat(resolved[3]).isEqualTo(Color.White)
        assertThat(resolved[4]).isEqualTo(Color(0xFF7C3AED))
    }
}
