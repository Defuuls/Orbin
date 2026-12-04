package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaViewerPlayerPoolTest {
    @Test
    fun middleFileKeepsThreePlayersCurrentFirst() {
        val slots = MediaViewerPlayerPool.slots(current = 4, itemCount = 10)
        assertThat(slots.map { it.index }).containsExactly(4, 5, 3).inOrder()
        assertThat(slots.map { it.role })
            .containsExactly(
                MediaViewerSlotRole.CURRENT,
                MediaViewerSlotRole.NEXT,
                MediaViewerSlotRole.PREVIOUS,
            ).inOrder()
    }

    @Test
    fun firstAndLastFilesHaveNoMissingNeighbour() {
        assertThat(MediaViewerPlayerPool.slots(current = 0, itemCount = 5).map { it.index })
            .containsExactly(0, 1)
            .inOrder()
        assertThat(MediaViewerPlayerPool.slots(current = 4, itemCount = 5).map { it.index })
            .containsExactly(4, 3)
            .inOrder()
        assertThat(MediaViewerPlayerPool.slots(current = 0, itemCount = 1).map { it.index }).containsExactly(0)
    }

    @Test
    fun emptyOrOutOfRangeHasNoSlots() {
        assertThat(MediaViewerPlayerPool.slots(current = 0, itemCount = 0)).isEmpty()
        assertThat(MediaViewerPlayerPool.slots(current = 3, itemCount = 3)).isEmpty()
        assertThat(MediaViewerPlayerPool.slots(current = -1, itemCount = 3)).isEmpty()
    }

    @Test
    fun neverMoreThanThreePlayers() {
        for (count in 1..20) {
            for (current in 0 until count) {
                assertThat(MediaViewerPlayerPool.slots(current, count).size)
                    .isAtMost(MediaViewerPlayerPool.MAX_PLAYERS)
            }
        }
    }

    @Test
    fun onlyCurrentPlaysAndNeighboursPrepareOnceSettled() {
        val slots = MediaViewerPlayerPool.slots(current = 2, itemCount = 5)
        assertThat(slots.filter { it.plays }.map { it.index }).containsExactly(2)
        assertThat(slots.filter { it.prepares(settled = false) }.map { it.index }).containsExactly(2)
        assertThat(slots.filter { it.prepares(settled = true) }.map { it.index }).containsExactly(2, 3, 1)
    }

    @Test
    fun swipingForwardReusesThePlayerFromTwoFilesBack() {
        val change = mediaViewerPoolChange(held = listOf(2, 3, 4), current = 4, itemCount = 10)
        assertThat(change.keep).containsExactly(4, 3).inOrder()
        assertThat(change.acquire).containsExactly(5)
        assertThat(change.release).containsExactly(2)
        assertThat(change.reuse).containsExactly(2 to 5)
        assertThat(change.free).isEmpty()
        assertThat(change.size).isEqualTo(3)
    }

    @Test
    fun jumpingFarFreesEveryOldPlayer() {
        val change = mediaViewerPoolChange(held = listOf(0, 1, 2), current = 8, itemCount = 10)
        assertThat(change.keep).isEmpty()
        assertThat(change.acquire).containsExactly(8, 9, 7).inOrder()
        assertThat(change.reuse).containsExactly(0 to 8, 1 to 9, 2 to 7).inOrder()
        assertThat(change.free).isEmpty()
    }

    @Test
    fun movingToTheFirstFileFreesTheExtraPlayer() {
        val change = mediaViewerPoolChange(held = listOf(1, 2, 3), current = 0, itemCount = 10)
        assertThat(change.keep).containsExactly(1)
        assertThat(change.acquire).containsExactly(0)
        assertThat(change.release).containsExactly(2, 3).inOrder()
        assertThat(change.reuse).containsExactly(2 to 0)
        assertThat(change.free).containsExactly(3)
    }
}
