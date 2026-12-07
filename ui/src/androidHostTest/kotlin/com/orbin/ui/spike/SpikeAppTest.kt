package com.orbin.ui.spike

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi")
class SpikeAppTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val metrics = SpikeMetrics()
    private val video = FakeVideo()
    private val state = SpikeState(live = null)
    private var closed = false

    private fun launch() {
        val host = fixtureHost(ApplicationProvider.getApplicationContext(), video, metrics)
        composeRule.setContent { SpikeApp(host = host, state = state, onClose = { closed = true }) }
        composeRule.waitForIdle()
    }

    @Test
    fun opensOnTheFixtureFeedAndRecordsTheOpenTimes() {
        launch()

        composeRule.onNodeWithText("Fixture thread 1").assertExists()
        assertThat(metrics.firstFrameMs).isNotNull()
        assertThat(metrics.contentReadyMs).isNotNull()
        assertThat(metrics.contentReadyMs!!).isAtLeast(metrics.firstFrameMs!!)
    }

    @Test
    fun aThreadOpensBackReturnsToTheFeedAndCloseEndsTheSpike() {
        launch()

        composeRule.onNodeWithText("Fixture thread 1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Opening post of thread 1").assertExists()

        composeRule.onNodeWithText("Back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Fixture thread 1").assertExists()

        composeRule.onNodeWithText("Close").performClick()
        assertThat(closed).isTrue()
    }

    @Test
    fun immersiveScrollPreparesVideoOnlyInTheThreadOnScreen() {
        launch()
        composeRule.runOnIdle { state.open(SpikeScreen.Immersive) }
        composeRule.waitForIdle()

        // Thread 1 is on screen and opens with a video (1000); thread 2, composed next to it,
        // also opens with one (2000) but must show only its thumbnail.
        assertThat(video.prepared).contains("https://fixture.invalid/1000/file.mp4")
        assertThat(video.activated).containsExactly("https://fixture.invalid/1000/file.mp4")
        assertThat(video.prepared).doesNotContain("https://fixture.invalid/2000/file.mp4")
    }

    @Test
    fun openingAVideoPlaysOnlyThatOneAndTimesIt() {
        launch()
        composeRule.onNodeWithText("Fixture thread 1").performClick()
        composeRule.waitForIdle()

        // The opening post's file is a video (fixture 1000).
        composeRule.onAllNodesWithText("Video").onFirst().performClick()
        composeRule.waitForIdle()

        assertThat(state.current).isInstanceOf(SpikeScreen.Viewer::class.java)
        assertThat(video.activated).containsExactly("https://fixture.invalid/1000/file.mp4")
        assertThat(video.prepared).contains("https://fixture.invalid/1000/file.mp4")
        // The fake prepares on composition, so the swipe carries a preparation split.
        val swipe = metrics.report("test", 60f).swipes.single()
        assertThat(swipe.waitMs).isNotNull()
    }

    @Test
    fun theMenuSwitchesNothingWithoutALiveBoardAndShowsTheResults() {
        launch()
        composeRule.onNodeWithText("Menu").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Use the live board").assertDoesNotExist()
        composeRule.onNodeWithText("Reading Fixtures").assertExists()
        composeRule.onNodeWithText("Results").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Orbin redesign spike: Robolectric", substring = true).assertExists()
        composeRule.onNodeWithText("Feed showing threads after opening", substring = true).assertExists()
    }
}
