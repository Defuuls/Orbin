package com.orbin.presentation.thread

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InlineElectionTest {
    @Test
    fun nothingVisibleElectsNobody() {
        assertNull(selectInlineVideo(listOf(candidate("a", 0.4f, 10f))))
    }

    @Test
    fun theMostVisibleVideoWinsAndTiesBreakTowardTheCenterThenTheId() {
        val tied =
            listOf(
                candidate("b", 0.8f, 4f),
                candidate("a", 0.8f, 4f),
                candidate("c", 1f, 40f),
            )
        assertEquals("c", selectInlineVideo(tied))
        val sameFraction = listOf(candidate("b", 0.9f, 8f), candidate("a", 0.9f, 3f))
        assertEquals("a", selectInlineVideo(sameFraction))
        val samePlace = listOf(candidate("b", 0.9f, 3f), candidate("a", 0.9f, 3f))
        assertEquals("a", selectInlineVideo(samePlace))
    }

    @Test
    fun aRequestedVideoWinsWhileAQuarterOfItIsVisible() {
        val tiles = listOf(candidate("full", 1f, 1f), candidate("asked", 0.25f, 80f))
        assertEquals("asked", selectInlineVideo(tiles, requestedId = "asked"))
        assertEquals("full", selectInlineVideo(tiles, requestedId = "gone"))
        val barely = listOf(candidate("asked", 0.24f, 1f), candidate("full", 1f, 2f))
        assertEquals("full", selectInlineVideo(barely, requestedId = "asked"))
    }

    @Test
    fun onlyAnHttpsVideoPlaysInlineAndACoveredSpoilerNeverDoes() {
        val video = media(ThreadMediaKind.Video, "https://example.test/a.webm", spoiler = false, revealed = false)
        assertTrue(video.playsInline())
        assertFalse(video.copy(url = "http://example.test/a.webm").playsInline())
        assertFalse(video.copy(kind = ThreadMediaKind.Still).playsInline())
        assertFalse(video.copy(spoiler = true, revealed = false).playsInline())
        assertTrue(video.copy(spoiler = true, revealed = true).playsInline())
    }

    private fun candidate(
        id: String,
        fraction: Float,
        distance: Float,
    ) = InlineCandidate(id, fraction, distance)

    private fun media(
        kind: ThreadMediaKind,
        url: String,
        spoiler: Boolean,
        revealed: Boolean,
    ) = ThreadMedia(
        viewerIndex = 0,
        width = 16,
        height = 9,
        kind = kind,
        spoiler = spoiler,
        revealed = revealed,
        description = "clip",
        url = url,
    )
}
