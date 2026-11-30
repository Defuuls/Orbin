package com.orbin.feature.home

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.SEQUENTIAL_POST_SWIPE_ACTIONS
import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SurfaceSwipeSettings
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeSettings
import com.orbin.uisync.components.SyncSwipeKind
import com.orbin.uisync.components.selectedAt
import org.junit.Test

class SyncPostSwipeSettingsTest {
    @Test
    fun everyActionTheSettingsOfferIsOneTheFeedCarriesOut() {
        SEQUENTIAL_POST_SWIPE_ACTIONS.forEach { action ->
            assertThat(SyncSwipeKind.fromName(action.name)).isNotNull()
        }
        assertThat(
            SyncSwipeKind.entries.map {
                it.name
            },
        ).containsExactlyElementsIn(SEQUENTIAL_POST_SWIPE_ACTIONS.map { it.name })
    }

    @Test
    fun theSavedPostSwipeBecomesTheFeedSwipeWithTheSharedThresholds() {
        val settings =
            SwipeSettings.Default.copy(
                posts =
                    SurfaceSwipeSettings(
                        sequential =
                            SequentialSwipeSet(
                                true,
                                listOf(SwipeAction.SAVE, SwipeAction.SHARE),
                                vibrate = true,
                            ),
                    ),
                swipeToHidePosts = false,
            )
        val swipe = settings.toSyncPostSwipe()
        assertThat(swipe.actions).containsExactly(SyncSwipeKind.SAVE, SyncSwipeKind.SHARE).inOrder()
        assertThat(swipe.vibrate).isTrue()
        assertThat(swipe.hideEnabled).isFalse()
        // The menu leads with the swipe's own actions, then the rest the feed can do.
        assertThat(swipe.menu.take(2)).containsExactly(SyncSwipeKind.SAVE, SyncSwipeKind.SHARE).inOrder()
        assertThat(swipe.menu).containsExactlyElementsIn(SyncSwipeKind.entries)
        val thresholds = settings.thresholds
        assertThat(swipe.selectedAt(thresholds.short - 1f)).isNull()
        assertThat(swipe.selectedAt(thresholds.short + 1f)).isEqualTo(SyncSwipeKind.SAVE)
        assertThat(swipe.selectedAt(thresholds.short + thresholds.sequenceStep + 1f)).isEqualTo(SyncSwipeKind.SHARE)
    }

    @Test
    fun choosingPostsOnHomeScrollsToTopAndOtherTabsNavigate() {
        val calls = mutableListOf<String>()
        com.orbin.uisync.components.SyncDestination.entries.forEach { destination ->
            routeFeedTab(destination, { calls += "top" }, { calls += it.name })
        }
        assertThat(calls.count { it == "top" }).isEqualTo(1)
        assertThat(calls).doesNotContain("POSTS")
        assertThat(calls.size).isEqualTo(com.orbin.uisync.components.SyncDestination.entries.size)
    }

    @Test
    fun byDefaultOnlySwipeToHideIsOn() {
        val swipe = SwipeSettings.Default.toSyncPostSwipe()
        assertThat(swipe.actions).isEmpty()
        assertThat(swipe.hideEnabled).isTrue()
    }
}
