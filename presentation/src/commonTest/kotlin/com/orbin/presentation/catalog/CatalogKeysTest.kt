package com.orbin.presentation.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class CatalogKeysTest {
    private val rows = listOf(10L, 20L, 30L)

    @Test
    fun anEmptyCatalogDoesNotMove() {
        val keys = CatalogKeys(focusId = 10L, openId = 10L, focusToken = 2)
        assertSame(keys, keys.move(emptyList(), forward = true, openBeside = true))
    }

    @Test
    fun theFirstMoveLandsOnAnEndAndThenStopsThere() {
        val forward = CatalogKeys().move(rows, forward = true, openBeside = false)
        assertEquals(CatalogKeys(focusId = 10L, focusToken = 1), forward)
        assertSame(forward, forward.move(rows, forward = false, openBeside = false))

        val backward = CatalogKeys().move(rows, forward = false, openBeside = false)
        assertEquals(CatalogKeys(focusId = 30L, focusToken = 1), backward)
        val held = backward.move(rows, forward = true, openBeside = false)
        assertEquals(30L, held.focusId)
        assertEquals(1, held.focusToken)
        assertEquals(null, held.openId)
    }

    @Test
    fun openBesideFollowsTheRingAndANarrowWindowDoesNot() {
        val beside = CatalogKeys().move(rows, forward = true, openBeside = true)
        assertEquals(10L, beside.focusId)
        assertEquals(10L, beside.openId)
        val next = beside.move(rows, forward = true, openBeside = true)
        assertEquals(CatalogKeys(focusId = 20L, openId = 20L, focusToken = 2), next)

        val narrow = next.move(rows, forward = true, openBeside = false)
        assertEquals(30L, narrow.focusId)
        assertEquals(20L, narrow.openId)
        assertEquals(3, narrow.focusToken)
    }

    @Test
    fun holdingTheEndStillOpensTheDetailWithoutScrollingAgain() {
        val held = CatalogKeys(focusId = 30L, focusToken = 4)
        val opened = held.move(rows, forward = true, openBeside = true)
        assertEquals(CatalogKeys(focusId = 30L, openId = 30L, focusToken = 4), opened)
        assertSame(opened, opened.move(rows, forward = true, openBeside = true))
    }

    @Test
    fun closingTheDetailLeavesTheRing() {
        val open = CatalogKeys(focusId = 20L, openId = 20L, focusToken = 2)
        val closed = open.closeDetail()
        assertEquals(CatalogKeys(focusId = 20L, focusToken = 2), closed)
        assertSame(closed, closed.closeDetail())
    }

    @Test
    fun aTapOnASplitWindowOpensThatRow() {
        val split = CatalogKeys().focus(id = 20L, open = true)
        assertEquals(CatalogKeys(focusId = 20L, openId = 20L, focusToken = 1), split)
        val again = split.focus(id = 20L, open = true)
        assertEquals(1, again.focusToken)
        val narrow = CatalogKeys(openId = 10L).focus(id = 30L, open = false)
        assertEquals(30L, narrow.focusId)
        assertEquals(10L, narrow.openId)
    }
}
