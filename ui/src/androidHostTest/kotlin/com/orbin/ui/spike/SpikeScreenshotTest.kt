package com.orbin.ui.spike

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The spike's screens on fixtures, so a layout change in the tokens shows up in review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi")
class SpikeScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = SpikeState(live = null)

    private fun launch() {
        val host = fixtureHost(ApplicationProvider.getApplicationContext())
        composeRule.setContent { SpikeApp(host = host, state = state, onClose = {}) }
        composeRule.waitForIdle()
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/$name.png")
    }

    @Test
    fun feed() {
        launch()
        capture("spike_feed")
    }

    @Test
    fun thread() {
        launch()
        composeRule.onNodeWithText("Fixture thread 1").performClick()
        capture("spike_thread")
    }

    @Test
    fun menu() {
        launch()
        composeRule.onNodeWithText("Menu").performClick()
        capture("spike_menu")
    }
}
