package com.orbin.uisync

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.components.SyncPostSwipe
import com.orbin.uisync.components.SyncPostSwipeRow
import com.orbin.uisync.components.SyncSwipeKind
import com.orbin.uisync.components.SyncSwipeOutcome
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Drags a real row with touch input and checks what each release does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PostSwipeRowUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    // First stop at 60dp, then a step every 50dp.
    private val stage = { dp: Float -> if (abs(dp) < 60f) 0 else 1 + ((abs(dp) - 60f) / 50f).toInt() }
    private val swipe =
        SyncPostSwipe(
            actions = persistentListOf(SyncSwipeKind.WATCH, SyncSwipeKind.SAVE),
            hideEnabled = true,
            stageAt = stage,
        )
    private val outcomes = mutableListOf<SyncSwipeOutcome>()

    private fun showRow(swipe: SyncPostSwipe) {
        composeRule.setContent {
            MaterialTheme {
                SyncPostSwipeRow(swipe = swipe, onOutcome = { outcomes += it }) {
                    Box(Modifier.testTag(ROW).fillMaxWidth().height(72.dp)) { Text("Post") }
                }
            }
        }
    }

    /** Presses the row, drags it [dragDp] sideways in small steps, and lets go when [release]. */
    private fun drag(
        dragDp: Float,
        release: Boolean = true,
    ) {
        composeRule.onNodeWithTag(ROW).performTouchInput {
            val total = dragDp.dp.toPx()
            down(center)
            repeat(STEPS) { moveBy(Offset(total / STEPS, 0f)) }
            if (release) up()
        }
        // Let the row spring back, which runs before the outcome is reported.
        composeRule.mainClock.advanceTimeBy(SETTLE_MS)
        composeRule.waitForIdle()
    }

    @Test
    fun aShortRightSwipeRunsTheFirstActionAndALongerOneTheSecond() {
        showRow(swipe)
        drag(90f)
        drag(140f)
        assertThat(outcomes)
            .containsExactly(SyncSwipeOutcome.Run(SyncSwipeKind.WATCH), SyncSwipeOutcome.Run(SyncSwipeKind.SAVE))
            .inOrder()
    }

    @Test
    fun theActionUnderTheFingerIsLabelledBeforeRelease() {
        showRow(swipe)
        drag(90f, release = false)
        composeRule.onNodeWithText(SyncSwipeKind.WATCH.label).assertExists()
        assertThat(outcomes).isEmpty()
    }

    @Test
    fun aLeftSwipeHidesAndASwipeShortOfTheFirstStopDoesNothing() {
        showRow(swipe)
        drag(-100f)
        drag(30f)
        assertThat(outcomes).containsExactly(SyncSwipeOutcome.Hide, SyncSwipeOutcome.None).inOrder()
    }

    @Test
    fun aLeftSwipeDoesNothingWhenHidingIsOff() {
        showRow(swipe.copy(hideEnabled = false))
        drag(-100f)
        assertThat(outcomes).containsExactly(SyncSwipeOutcome.None)
    }

    @Test
    fun aRowWithNoSwipeIgnoresDrags() {
        showRow(swipe.copy(actions = persistentListOf(), hideEnabled = false))
        drag(140f)
        drag(-140f)
        assertThat(outcomes).isEmpty()
    }

    private companion object {
        const val ROW = "row"
        const val STEPS = 10
        const val SETTLE_MS = 1_000L
    }
}
