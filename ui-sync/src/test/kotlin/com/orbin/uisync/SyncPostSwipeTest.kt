package com.orbin.uisync

import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.components.SyncPostSwipe
import com.orbin.uisync.components.SyncSwipeKind
import com.orbin.uisync.components.SyncSwipeOutcome
import com.orbin.uisync.components.outcomeAt
import com.orbin.uisync.components.selectedAt
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import kotlin.math.abs

class SyncPostSwipeTest {
    // First stop at 60dp, then a step every 50dp, like the shared model's thresholds.
    private val stage = { dp: Float -> if (abs(dp) < 60f) 0 else 1 + ((abs(dp) - 60f) / 50f).toInt() }
    private val swipe =
        SyncPostSwipe(
            actions = persistentListOf(SyncSwipeKind.WATCH, SyncSwipeKind.SAVE, SyncSwipeKind.SHARE),
            hideEnabled = true,
            stageAt = stage,
        )

    @Test
    fun aRightSwipeStepsThroughTheActionsInOrderAndKeepsTheLast() {
        assertThat(swipe.selectedAt(30f)).isNull()
        assertThat(swipe.selectedAt(70f)).isEqualTo(SyncSwipeKind.WATCH)
        assertThat(swipe.selectedAt(120f)).isEqualTo(SyncSwipeKind.SAVE)
        assertThat(swipe.selectedAt(170f)).isEqualTo(SyncSwipeKind.SHARE)
        assertThat(swipe.selectedAt(400f)).isEqualTo(SyncSwipeKind.SHARE)
        assertThat(swipe.outcomeAt(120f)).isEqualTo(SyncSwipeOutcome.Run(SyncSwipeKind.SAVE))
    }

    @Test
    fun aLeftSwipeHidesOnlyPastTheFirstStopAndOnlyWhenOn() {
        assertThat(swipe.outcomeAt(-30f)).isEqualTo(SyncSwipeOutcome.None)
        assertThat(swipe.outcomeAt(-70f)).isEqualTo(SyncSwipeOutcome.Hide)
        assertThat(swipe.copy(hideEnabled = false).outcomeAt(-200f)).isEqualTo(SyncSwipeOutcome.None)
        // Hiding never comes from a right swipe, and a left swipe never runs an action.
        assertThat(swipe.copy(actions = persistentListOf()).outcomeAt(200f)).isEqualTo(SyncSwipeOutcome.None)
    }

    @Test
    fun settingsMapByNameSkippingUnknownsAndDuplicatesAndOffMeansNoActions() {
        val fromSettings =
            SyncPostSwipe.fromSettings(
                enabled = true,
                actionNames = listOf("SAVE", "COPY_TEXT", "SAVE", "OPEN_MEDIA"),
                vibrate = true,
                hideEnabled = false,
                stageAt = stage,
            )
        assertThat(fromSettings.actions).containsExactly(SyncSwipeKind.SAVE, SyncSwipeKind.OPEN_MEDIA).inOrder()
        assertThat(fromSettings.vibrate).isTrue()
        assertThat(fromSettings.hideEnabled).isFalse()
        val off =
            SyncPostSwipe.fromSettings(
                false,
                listOf("SAVE"),
                vibrate = false,
                hideEnabled = true,
                stageAt = stage,
            )
        assertThat(off.actions).isEmpty()
        assertThat(off.outcomeAt(-70f)).isEqualTo(SyncSwipeOutcome.Hide)
    }

    @Test
    fun theLongPressMenuKeepsTheSettingsOrderAndOffersOnlyWhatTheFeedCanDo() {
        val fromSettings =
            SyncPostSwipe.fromSettings(
                enabled = false,
                actionNames = emptyList(),
                vibrate = false,
                hideEnabled = true,
                stageAt = stage,
                menuNames = listOf("SHARE", "COPY_TEXT", "WATCH", "SHARE", "OPEN_BOARD", "HIDE"),
            )
        assertThat(
            fromSettings.menu,
        ).containsExactly(SyncSwipeKind.SHARE, SyncSwipeKind.WATCH, SyncSwipeKind.HIDE).inOrder()
        // Before settings load, every action is offered.
        assertThat(SyncPostSwipe.HideOnly.menu).containsExactlyElementsIn(SyncSwipeKind.entries)
    }
}
