package com.orbin.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerPoolTest {
    /** A pool of one, already held by "holder" at [holder]. Returns what [request] got. */
    private fun takeover(
        holder: Importance,
        request: Importance,
    ): List<PoolChange<String>> {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("holder", holder)
        return pool.request("request", request)
    }

    private fun takes(
        holder: Importance,
        request: Importance,
    ) = takeover(holder, request) == listOf(PoolChange.Evicted("holder"), PoolChange.Granted("request"))

    @Test
    fun t10_silentTakeoverRatioIsTwoAndMultiplicative() {
        assertEquals(2f, PlaybackSpec.SILENT_TAKEOVER_RATIO)
        assertTrue(takes(holder = silent(0.20f), request = silent(0.40f)))
        assertFalse(takes(holder = silent(0.20f), request = silent(0.39f)))
        assertFalse(takes(holder = silent(0.50f), request = silent(0.51f)))
    }

    @Test
    fun t10_fullScreenSilentRequestTakesASliver() {
        assertTrue(takes(holder = silent(0.50f), request = silent(1f)))
        assertTrue(takes(holder = silent(0.05f), request = silent(1f)))
        assertFalse(takes(holder = silent(0.51f), request = silent(1f)))
    }

    @Test
    fun t10_holderAtZeroIsTakenByAnyVisibleRequest() {
        assertTrue(takes(holder = silent(0f), request = silent(0.01f)))
        assertFalse(takes(holder = silent(0f), request = silent(0f)))
    }

    @Test
    fun t10_audibleTakesAnySilentHolderAndSilentNeverTakesAudible() {
        assertTrue(takes(holder = silent(1f), request = Importance(audible = true, shownFraction = 0f)))
        assertFalse(takes(holder = Importance(audible = true, shownFraction = 0f), request = silent(1f)))
        assertFalse(takes(holder = FULLSCREEN, request = FULLSCREEN))
    }

    @Test
    fun t10_aRefusalChangesNoPlayer() {
        val pool = PlayerPool<String>(ceiling = 2)
        pool.request("a", silent(0.5f))
        pool.request("b", silent(0.6f))
        assertEquals(listOf<PoolChange<String>>(PoolChange.Refused("c")), pool.request("c", silent(0.9f)))
        assertTrue(pool.holds("a"))
        assertTrue(pool.holds("b"))
        assertFalse(pool.holds("c"))
        assertEquals(2, pool.holderCount)
    }

    @Test
    fun t10_thePlayerTakenIsTheLeastImportant() {
        val pool = PlayerPool<String>(ceiling = 2)
        pool.request("big", silent(0.3f))
        pool.request("small", silent(0.1f))
        assertEquals(listOf(PoolChange.Evicted("small"), PoolChange.Granted("new")), pool.request("new", silent(0.25f)))
    }

    @Test
    fun t10_aPlayerNobodyWantsIsTakenByAnyRequest() {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("held", FULLSCREEN)
        pool.unwant("held")
        assertTrue(pool.holds("held"), "kept for the handoff grace while nobody waits")
        assertEquals(listOf(PoolChange.Evicted("held"), PoolChange.Granted("new")), pool.request("new", silent(0f)))
    }

    @Test
    fun t10_aTieMayTakeAnyOfTheTiedLeastImportant() {
        val pool = PlayerPool<String>(ceiling = 2)
        pool.request("a", silent(0.1f))
        pool.request("b", silent(0.1f))
        val changes = pool.request("c", silent(0.2f))
        val evicted = (changes.first() as PoolChange.Evicted).key
        assertTrue(evicted == "a" || evicted == "b")
        assertEquals(PoolChange.Granted("c"), changes.last())
        assertEquals(2, pool.holderCount)
    }

    @Test
    fun t10_requestingAgainOnlyUpdatesImportance() {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("a", silent(0.1f))
        assertEquals(emptyList(), pool.request("a", silent(0.9f)))
        assertEquals(listOf<PoolChange<String>>(PoolChange.Refused("b")), pool.request("b", silent(1f)))
    }

    @Test
    fun t38_aRefusedRequestGetsTheNextReleasedPlayerWithoutAskingAgain() {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("a", FULLSCREEN)
        pool.request("b", silent(0.5f))
        assertTrue(pool.isWaiting("b"))
        assertEquals(listOf<PoolChange<String>>(PoolChange.Granted("b")), pool.release("a"))
        assertTrue(pool.holds("b"))
        assertFalse(pool.isWaiting("b"))
    }

    @Test
    fun t38_anUnwantedPlayerGoesToAWaiterAtOnce() {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("a", FULLSCREEN)
        pool.request("b", silent(0.5f))
        assertEquals(listOf(PoolChange.Evicted("a"), PoolChange.Granted("b")), pool.unwant("a"))
    }

    @Test
    fun t38_theMostImportantWaiterIsServedFirst() {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("holder", FULLSCREEN)
        pool.request("low", silent(0.2f))
        pool.request("high", silent(0.8f))
        assertEquals(listOf<PoolChange<String>>(PoolChange.Granted("high")), pool.release("holder"))
        assertTrue(pool.isWaiting("low"))
    }

    @Test
    fun aWaiterThatLeavesIsNotServed() {
        val pool = PlayerPool<String>(ceiling = 1)
        pool.request("a", FULLSCREEN)
        pool.request("b", silent(0.5f))
        pool.unwant("b")
        assertEquals(emptyList(), pool.release("a"))
        assertEquals(0, pool.holderCount)
    }

    @Test
    fun releasingAKeyThatHoldsNothingChangesNothing() {
        val pool = PlayerPool<String>(ceiling = 1)
        assertEquals(emptyList(), pool.release("nobody"))
        assertEquals(emptyList(), pool.unwant("nobody"))
    }

    @Test
    fun theCeilingIsAtMostFourAndTwoShips() {
        assertEquals(4, PlaybackSpec.MAX_PLAYERS)
        assertEquals(2, PlaybackSpec.PLAYERS)
        assertFailsWith<IllegalArgumentException> { PlayerPool<String>(ceiling = 5) }
        assertFailsWith<IllegalArgumentException> { PlayerPool<String>(ceiling = 0) }
        val pool = PlayerPool<Int>(ceiling = 4)
        repeat(20) { pool.request(it, silent(((it % 10) + 1) / 10f)) }
        assertTrue(pool.holderCount <= 4)
    }

    @Test
    fun importanceRejectsFractionsOutsideZeroToOne() {
        assertFailsWith<IllegalArgumentException> { silent(-0.1f) }
        assertFailsWith<IllegalArgumentException> { silent(1.1f) }
        assertFailsWith<IllegalArgumentException> { silent(Float.NaN) }
    }
}
