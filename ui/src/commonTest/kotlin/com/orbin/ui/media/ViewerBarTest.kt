package com.orbin.ui.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ViewerBarTest {
    @Test
    fun theNameStopsBeforeTheCountOnPhoneAndTabletWidths() {
        listOf(360f, 600f, 700f, 840f, 1024f).forEach { bar ->
            val count = 56f
            val place =
                viewerBarPlacement(
                    bar = bar,
                    countWidth = count,
                    closeWidth = 48f,
                    actionWidth = 144f,
                    columnMax = 560f,
                    closeGap = 8f,
                    countGap = 4f,
                )
            val countStart = (bar - count) / 2f
            val countEnd = countStart + count
            assertTrue(place.nameStart >= 48f + 8f - 0.01f, "name under close at $bar")
            assertTrue(place.nameEnd <= countStart - 4f + 0.01f, "name hits the count at $bar")
            assertTrue(place.actionsStart >= countEnd + 4f - 0.01f, "actions hit the count at $bar")
            assertTrue(place.nameStart <= place.nameEnd)
            assertTrue(place.actionsStart <= place.actionsEnd)
        }
    }

    @Test
    fun closeLeavesAGapAt600AndTheColumnStaysCenteredOnceItClears() {
        val phone =
            viewerBarPlacement(
                bar = 600f,
                countWidth = 48f,
                closeWidth = 48f,
                actionWidth = 144f,
                columnMax = 560f,
                closeGap = 8f,
                countGap = 4f,
            )
        assertEquals(56f, phone.nameStart)
        val tablet =
            viewerBarPlacement(
                bar = 840f,
                countWidth = 40f,
                closeWidth = 48f,
                actionWidth = 144f,
                columnMax = 560f,
                closeGap = 8f,
                countGap = 4f,
            )
        assertEquals(140f, tablet.nameStart)
    }
}
