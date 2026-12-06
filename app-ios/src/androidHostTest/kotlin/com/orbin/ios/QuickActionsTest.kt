package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickActionsTest {
    @Test
    fun eachQuickActionOpensItsTabAsAnAndroidShortcutDoes() {
        assertEquals(QuickActionTab.FEED, QuickActions.tabFor(QuickActions.FEED))
        assertEquals(QuickActionTab.DOWNLOADS, QuickActions.tabFor(QuickActions.DOWNLOADS))
        assertEquals(QuickActionTab.BOARDS, QuickActions.tabFor(QuickActions.BOARDS))
        assertEquals(QuickActionTab.WATCHED, QuickActions.tabFor(QuickActions.WATCHED))
    }

    @Test
    fun anotherAppsActionIsNotTakenAndLeavesNothingPending() {
        QuickActions.opened()

        assertFalse(QuickActions.perform("com.example.other"))
        assertNull(QuickActions.pending.value)

        assertTrue(QuickActions.perform(QuickActions.DOWNLOADS))
        assertEquals(QuickActionTab.DOWNLOADS, QuickActions.pending.value)
        QuickActions.opened()
        assertNull(QuickActions.pending.value)
    }
}
