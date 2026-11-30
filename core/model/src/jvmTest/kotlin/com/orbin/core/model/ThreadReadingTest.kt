package com.orbin.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadReadingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun autoRefreshStartsFastBacksOffAndResetsOnNewPosts() {
        val auto = LiveRefreshInterval.AUTO
        assertEquals(8_000L, nextLiveRefreshDelayMs(auto, previousMs = null, foundNew = false))
        assertEquals(16_000L, nextLiveRefreshDelayMs(auto, previousMs = 8_000L, foundNew = false))
        assertEquals(60_000L, nextLiveRefreshDelayMs(auto, previousMs = 40_000L, foundNew = false))
        assertEquals(8_000L, nextLiveRefreshDelayMs(auto, previousMs = 60_000L, foundNew = true))
    }

    @Test
    fun fixedIntervalsNeverAdaptAndOffStops() {
        assertEquals(10_000L, nextLiveRefreshDelayMs(LiveRefreshInterval.SECONDS_10, null, false))
        assertEquals(10_000L, nextLiveRefreshDelayMs(LiveRefreshInterval.SECONDS_10, 10_000L, true))
        assertEquals(300_000L, nextLiveRefreshDelayMs(LiveRefreshInterval.MINUTES_5, 300_000L, false))
        assertNull(nextLiveRefreshDelayMs(LiveRefreshInterval.OFF, null, false))
    }

    @Test
    fun fixedIntervalsStayAtOrAboveTenSeconds() {
        LiveRefreshInterval.entries
            .filter { it.seconds > 0 }
            .forEach { assertTrue(it.name, it.seconds >= 10) }
    }

    @Test
    fun settingsRoundTripAndOldSnapshotsGetDefaults() {
        val custom =
            ThreadReadingSettings(
                newReplyBackground = false,
                volumeKeyNavigation = true,
                liveRefresh = LiveRefreshInterval.SECONDS_30,
            )
        assertEquals(custom, json.decodeFromString<ThreadReadingSettings>(json.encodeToString(custom)))
        assertEquals(ThreadReadingSettings.Default, json.decodeFromString<ThreadReadingSettings>("{}"))
    }

    @Test
    fun replySwipeActionsAllApplyToReplies() {
        SEQUENTIAL_REPLY_SWIPE_ACTIONS.forEach { assertTrue(it.name, it.appliesTo(SwipeTarget.REPLY)) }
        SwipeSettings.Default.replies.sequential.actions.forEach {
            assertTrue(it.name, it in SEQUENTIAL_REPLY_SWIPE_ACTIONS)
        }
    }
}
