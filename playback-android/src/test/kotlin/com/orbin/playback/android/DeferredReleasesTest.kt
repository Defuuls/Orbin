package com.orbin.playback.android

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class DeferredReleasesTest {
    private val scheduler = FakeScheduler()
    private val releases = DeferredReleases(scheduler)
    private val torn = mutableListOf<Int>()

    private fun enqueue(id: Int) = releases.enqueue { torn += id }

    @Test
    fun theCapacityIsTwiceTheSpecCeilingOfFour() {
        assertThat(DeferredReleases.CAPACITY).isEqualTo(8)
    }

    /** The JVM half of T11. T11 itself is device only (frame timing), so this carries no t11_ marker. */
    @Test
    fun eightReleasesInOneFrameTearNothingDownInThatFrame() {
        (1..8).forEach(::enqueue)

        assertThat(torn).isEmpty()
        assertThat(releases.pendingCount).isEqualTo(8)
    }

    @Test
    fun eachTeardownRunsInItsOwnMessageInOrder() {
        (1..3).forEach(::enqueue)

        assertThat(scheduler.runOne()).isTrue()
        assertThat(torn).containsExactly(1)
        assertThat(scheduler.runOne()).isTrue()
        assertThat(torn).containsExactly(1, 2).inOrder()
        assertThat(scheduler.runOne()).isTrue()
        assertThat(torn).containsExactly(1, 2, 3).inOrder()
        assertThat(scheduler.runOne()).isFalse()
        assertThat(releases.pendingCount).isEqualTo(0)
    }

    @Test
    fun onlyOneMessageIsQueuedAtATime() {
        (1..5).forEach(::enqueue)
        assertThat(scheduler.pending).isEqualTo(1)
    }

    @Test
    fun overflowRunsTheOldestAtOnceAndStaysBounded() {
        (1..8).forEach(::enqueue)
        enqueue(9)

        assertThat(torn).containsExactly(1)
        assertThat(releases.pendingCount).isEqualTo(8)

        scheduler.runDue()
        assertThat(torn).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9).inOrder()
    }

    @Test
    fun aQueueEmptiedAndRefilledSchedulesAgain() {
        enqueue(1)
        scheduler.runDue()
        enqueue(2)
        scheduler.runDue()
        assertThat(torn).containsExactly(1, 2).inOrder()
    }

    @Test
    fun capacityMustBePositive() {
        assertThrows(IllegalArgumentException::class.java) { DeferredReleases(scheduler, capacity = 0) }
    }
}
